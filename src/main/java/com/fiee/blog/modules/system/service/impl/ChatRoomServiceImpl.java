package com.fiee.blog.modules.system.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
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

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * 公共聊天室 WebSocket 服务端点
 * 加固要点：
 * 1. 使用有界线程池异步落库并在 @PreDestroy 优雅停机，防止无界队列 OOM 与线程泄漏；
 * 2. 广播时按单个 Session 加锁发送并隔离异常，避免并发写入 IllegalStateException 或单个死连接中断全员广播；
 * 3. 对文本弹幕执行长度校验与敏感词过滤。
 */
@Slf4j
@Component
@ServerEndpoint("/api/v1/chat")
public class ChatRoomServiceImpl {

    private static final int MAX_CONTENT_LENGTH = 500;
    private static final int MAX_USERNAME_LENGTH = 64;
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");

    // 线程安全的在线 Session 集合
    private static final CopyOnWriteArraySet<Session> SESSIONS = new CopyOnWriteArraySet<>();
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    // 有界异步落库线程池：核心 2、最大 4、队列 500，队列满时由调用线程执行降压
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

    // WebSocket 端点为多实例，通过静态字段持有 Spring 单例 JdbcTemplate
    private static JdbcTemplate jdbcTemplate;

    @Autowired
    public void setJdbcTemplate(JdbcTemplate jdbcTemplate) {
        ChatRoomServiceImpl.jdbcTemplate = jdbcTemplate;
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
        SESSIONS.add(session);
    }

    @OnClose
    public void onClose(Session session) {
        SESSIONS.remove(session);
    }

    @OnMessage
    public void onMessage(String messageJson, Session session) {
        try {
            // 1. 解析并校验前端上传的消息体
            InboundMessage incoming = OBJECT_MAPPER.readValue(messageJson, InboundMessage.class);
            if (incoming == null || incoming.getContent() == null || incoming.getContent().trim().isEmpty()) {
                return;
            }

            String username = (incoming.getUsername() == null || incoming.getUsername().trim().isEmpty())
                    ? "匿名访客"
                    : incoming.getUsername().trim();
            if (username.length() > MAX_USERNAME_LENGTH) {
                username = username.substring(0, MAX_USERNAME_LENGTH);
            }

            String content = incoming.getContent().trim();
            if (content.length() > MAX_CONTENT_LENGTH) {
                content = content.substring(0, MAX_CONTENT_LENGTH);
            }
            // 非语音文本消息执行敏感词脱敏过滤
            if (incoming.getIsAudio() == 0) {
                content = SensitiveWordHelper.replace(content);
            }

            // 2. 组装服务端广播消息（由服务端统一授时）
            OutboundMessage broadcastMsg = new OutboundMessage();
            broadcastMsg.setId(System.currentTimeMillis());
            broadcastMsg.setUsername(username);
            broadcastMsg.setContent(content);
            broadcastMsg.setIsAudio(incoming.getIsAudio());
            broadcastMsg.setDuration(incoming.getDuration());
            broadcastMsg.setTime(LocalTime.now().format(TIME_FORMATTER));

            // 3. 丢入有界线程池异步落库，不阻塞实时广播
            final String finalUsername = username;
            final String finalContent = content;
            final int finalIsAudio = incoming.getIsAudio();
            final int finalDuration = incoming.getDuration();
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

            // 4. 线程安全广播：按单 Session 加锁写入并隔离异常，防止一个坏连接拖垮全员广播
            String textPayload = OBJECT_MAPPER.writeValueAsString(broadcastMsg);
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
        } catch (Exception e) {
            log.error("🚨 聊天室消息处理异常", e);
        }
    }

    @OnError
    public void onError(Session session, Throwable error) {
        if (session != null && !session.isOpen()) {
            SESSIONS.remove(session);
        }
        log.error("❌ WebSocket 传输异常", error);
    }

    @Data
    public static class InboundMessage {
        private String username;
        private String content;
        private int isAudio;
        private int duration;
    }

    @Data
    public static class OutboundMessage {
        private Long id;
        private String username;
        private String content;
        private int isAudio;
        private int duration;
        private String time;
    }
}
