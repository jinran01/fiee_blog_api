package com.fiee.blog.modules.system.service.impl;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.stp.StpUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fiee.blog.config.WsOriginConfigurator;
import com.fiee.blog.modules.system.entity.User;
import com.fiee.blog.modules.system.service.UserService;
import com.github.houbb.sensitive.word.core.SensitiveWordHelper;
import jakarta.annotation.PreDestroy;
import jakarta.websocket.OnClose;
import jakarta.websocket.OnError;
import jakarta.websocket.OnMessage;
import jakarta.websocket.OnOpen;
import jakarta.websocket.Session;
import jakarta.websocket.server.ServerEndpoint;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * 公共聊天室 WebSocket 服务端点（@ServerEndpoint + Sa-Token 鉴权）
 * 安全与并发要点：
 * 1. 握手阶段通过 WsOriginConfigurator 校验 Origin，防止 CSWSH 跨站劫持；
 * 2. @OnOpen 解析 Query 参数中的 token（兼容 Bearer 前缀）并绑定真实用户身份，未登录允许只读旁听；
 * 3. @OnMessage 每次发言实时二次校验 Sa-Token 有效性（含 active-timeout），登出/过期/被踢即时拦截返回 401；
 * 4. 彻底忽略前端传入的 username，强制使用服务端绑定的真实用户昵称/用户名；
 * 5. 使用有界线程池异步落库 + 按单个 Session 加锁广播并隔离异常。
 */
@Slf4j
@Component
@ServerEndpoint(value = "/api/v1/chat", configurator = WsOriginConfigurator.class)
public class ChatRoomServiceImpl {

    private static final int MAX_CONTENT_LENGTH = 500;
    private static final int MAX_USERNAME_LENGTH = 64;
    /** 单个 WebSocket 连接发言最小间隔（毫秒），防止绕过 HTTP 限流进行刷屏攻击 */
    private static final long MIN_MESSAGE_INTERVAL_MS = 1000L;
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATETIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final String PROP_TOKEN = "token";
    private static final String PROP_LOGIN_ID = "loginId";
    private static final String PROP_USERNAME = "username";
    private static final String PROP_LAST_MSG_TIME = "lastMsgTime";

    private static final CopyOnWriteArraySet<Session> SESSIONS = new CopyOnWriteArraySet<>();
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final ExecutorService WRITE_POOL = new ThreadPoolExecutor(
            2,
            4,
            60L,
            TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(500),
            r -> {
                Thread t = new Thread(r, "chat-db-writer");
                t.setDaemon(true);
                return t;
            },
            new ThreadPoolExecutor.CallerRunsPolicy()
    );

    // WebSocket 端点为多实例，通过静态字段持有 Spring 单例 Bean
    private static JdbcTemplate jdbcTemplate;
    private static UserService userService;

    @Autowired
    public void setDependencies(JdbcTemplate jdbcTemplate, UserService userService) {
        ChatRoomServiceImpl.jdbcTemplate = jdbcTemplate;
        ChatRoomServiceImpl.userService = userService;
    }

    @PreDestroy
    public void shutdownWritePool() {
        WRITE_POOL.shutdown();
        try {
            if (!WRITE_POOL.awaitTermination(10, TimeUnit.SECONDS)) {
                WRITE_POOL.shutdownNow();
            }
        } catch (InterruptedException e) {
            WRITE_POOL.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    @OnOpen
    public void onOpen(Session session) {
        String token = extractToken(session);
        if (StringUtils.hasText(token)) {
            Object loginId = validateTokenAndGetLoginId(token);
            if (loginId != null) {
                session.getUserProperties().put(PROP_TOKEN, token);
                session.getUserProperties().put(PROP_LOGIN_ID, loginId);
                String realUsername = resolveRealUsername(loginId);
                if (StringUtils.hasText(realUsername)) {
                    session.getUserProperties().put(PROP_USERNAME, realUsername);
                }
            }
        }
        SESSIONS.add(session);
        log.info("WS 建立连接: sessionId={}, loginId={}", session.getId(), session.getUserProperties().get(PROP_LOGIN_ID));
    }

    @OnClose
    public void onClose(Session session) {
        SESSIONS.remove(session);
        log.info("WS 断开连接: sessionId={}", session.getId());
    }

    @OnMessage
    public void onMessage(String messageJson, Session session) {
        // 1. 实时二次校验 Sa-Token（防止建连后已登出、被踢下线或 active-timeout 过期）
        String token = (String) session.getUserProperties().get(PROP_TOKEN);
        Object loginId = StringUtils.hasText(token) ? validateTokenAndGetLoginId(token) : null;
        if (loginId == null) {
            sendError(session, 401, "未登录或登录状态已失效，请重新登录后发言");
            return;
        }

        // 1.1 发言频率限制（单连接每秒最多 1 条，防 WebSocket 刷屏打满落库队列）
        long nowMs = System.currentTimeMillis();
        synchronized (session) {
            Long lastMsgTime = (Long) session.getUserProperties().get(PROP_LAST_MSG_TIME);
            if (lastMsgTime != null && (nowMs - lastMsgTime) < MIN_MESSAGE_INTERVAL_MS) {
                sendError(session, 429, "发言过于频繁，请稍后再试");
                return;
            }
            session.getUserProperties().put(PROP_LAST_MSG_TIME, nowMs);
        }

        // 1.2 活跃续期：聊天室正常发言时自动刷新 Sa-Token active-timeout，避免连续聊天满 30 分钟突然掉线
        try {
            StpUtil.stpLogic.updateLastActiveToNow(token);
        } catch (Exception ignored) {
        }

        try {
            // 2. 解析并校验消息内容（彻底忽略前端传入的 username）
            JsonNode node = OBJECT_MAPPER.readTree(messageJson);
            String content = node.path("content").asText("").trim();
            int isAudio = node.path("isAudio").asInt(0);
            int duration = Math.max(0, node.path("duration").asInt(0));

            if (!StringUtils.hasText(content) || content.length() > MAX_CONTENT_LENGTH) {
                sendError(session, 400, "消息内容不能为空且不能超过 " + MAX_CONTENT_LENGTH + " 字");
                return;
            }
            if (isAudio == 1 && !content.matches("^https?://.+")) {
                sendError(session, 400, "非法的语音消息地址");
                return;
            }
            if (isAudio == 0) {
                content = SensitiveWordHelper.replace(content);
            }

            // 3. 强制使用服务端绑定的真实用户身份（防伪造他人用户名）
            String realUsername = (String) session.getUserProperties().get(PROP_USERNAME);
            if (!StringUtils.hasText(realUsername)) {
                realUsername = resolveRealUsername(loginId);
                if (StringUtils.hasText(realUsername)) {
                    session.getUserProperties().put(PROP_USERNAME, realUsername);
                } else {
                    realUsername = "user#" + loginId;
                }
            }
            if (realUsername.length() > MAX_USERNAME_LENGTH) {
                realUsername = realUsername.substring(0, MAX_USERNAME_LENGTH);
            }

            // 4. 组装服务端广播消息（兼容 time 与 createTime 字段）
            LocalDateTime now = LocalDateTime.now();
            OutboundMessage broadcastMsg = new OutboundMessage();
            broadcastMsg.setId(System.currentTimeMillis());
            broadcastMsg.setUsername(realUsername);
            broadcastMsg.setContent(content);
            broadcastMsg.setIsAudio(isAudio);
            broadcastMsg.setDuration(duration);
            broadcastMsg.setTime(now.format(TIME_FORMATTER));
            broadcastMsg.setCreateTime(now.format(DATETIME_FORMATTER));

            // 5. 丢入有界线程池异步落库，不阻塞实时广播
            final String finalUsername = realUsername;
            final String finalContent = content;
            final int finalIsAudio = isAudio;
            final int finalDuration = duration;
            if (jdbcTemplate != null) {
                WRITE_POOL.execute(() -> {
                    try {
                        String sql = "INSERT INTO tb_chat_message (username, content, is_audio, duration) VALUES (?, ?, ?, ?)";
                        jdbcTemplate.update(sql, finalUsername, finalContent, finalIsAudio, finalDuration);
                    } catch (Exception e) {
                        log.error("🚨 聊天历史异步落库失败", e);
                    }
                });
            }

            // 6. 线程安全广播：按单 Session 加锁写入并隔离异常
            String textPayload = OBJECT_MAPPER.writeValueAsString(broadcastMsg);
            broadcast(textPayload);
        } catch (Exception e) {
            log.warn("WS 消息解析或处理失败: sessionId={}, err={}", session.getId(), e.getMessage());
            sendError(session, 400, "消息格式不正确");
        }
    }

    @OnError
    public void onError(Session session, Throwable error) {
        if (session != null) {
            SESSIONS.remove(session);
        }
        log.warn("❌ WebSocket 传输异常: sessionId={}, err={}",
                session != null ? session.getId() : "null",
                error != null ? error.getMessage() : "unknown");
    }

    private String extractToken(Session session) {
        Map<String, List<String>> params = session.getRequestParameterMap();
        if (params == null) {
            return null;
        }
        List<String> tokens = params.get("token");
        if (tokens == null || tokens.isEmpty()) {
            return null;
        }
        String raw = tokens.get(0);
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        return raw.trim().replaceFirst("(?i)^Bearer\\s+", "");
    }

    /**
     * 校验 Sa-Token 是否有效、未被踢下线/顶下线（过滤 ABNORMAL_LIST 如 "-4"/"-5"）且未因 active-timeout 冻结
     */
    private Object validateTokenAndGetLoginId(String token) {
        try {
            Object loginId = StpUtil.getLoginIdByToken(token);
            if (loginId == null || NotLoginException.ABNORMAL_LIST.contains(String.valueOf(loginId))) {
                return null;
            }
            long activeTimeout = StpUtil.stpLogic.getTokenActiveTimeoutByToken(token);
            if (activeTimeout == -2) {
                return null;
            }
            return loginId;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 根据 loginId 查询真实昵称（无昵称则兜底使用用户名）
     */
    private String resolveRealUsername(Object loginId) {
        if (loginId == null || userService == null) {
            return null;
        }
        try {
            Long uid = Long.parseLong(String.valueOf(loginId));
            User user = userService.getById(uid);
            if (user == null) {
                return null;
            }
            if (StringUtils.hasText(user.getNickname())) {
                return user.getNickname().trim();
            }
            return StringUtils.hasText(user.getUsername()) ? user.getUsername().trim() : null;
        } catch (Exception e) {
            log.warn("WS 查询真实用户信息失败: loginId={}", loginId, e);
            return null;
        }
    }

    private void broadcast(String textPayload) {
        for (Session activeSession : SESSIONS) {
            try {
                synchronized (activeSession) {
                    if (activeSession.isOpen()) {
                        activeSession.getBasicRemote().sendText(textPayload);
                    } else {
                        SESSIONS.remove(activeSession);
                    }
                }
            } catch (Exception sendErr) {
                log.warn("⚠️ 聊天室向单个连接推送失败，已忽略该连接: {}", activeSession.getId(), sendErr);
                if (!activeSession.isOpen()) {
                    SESSIONS.remove(activeSession);
                }
            }
        }
    }

    private void sendError(Session session, int code, String message) {
        if (session == null || !session.isOpen()) {
            return;
        }
        try {
            Map<String, Object> errBody = new LinkedHashMap<>();
            errBody.put("type", "error");
            errBody.put("code", code);
            errBody.put("message", message);
            String payload = OBJECT_MAPPER.writeValueAsString(errBody);
            synchronized (session) {
                if (session.isOpen()) {
                    session.getBasicRemote().sendText(payload);
                }
            }
        } catch (Exception ignored) {
        }
    }

    @Data
    public static class OutboundMessage {
        private Long id;
        private String username;
        private String content;
        private int isAudio;
        private int duration;
        private String time;
        private String createTime;
    }
}
