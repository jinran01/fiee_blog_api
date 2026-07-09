package com.fiee.blog.modules.system.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.websocket.*;
import jakarta.websocket.server.ServerEndpoint;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Slf4j
@Component
@ServerEndpoint("/api/v1/chat") // 前端长连接握手物理线槽
public class ChatRoomServiceImpl {

    // 线程安全的 Session 密闭连接池，用来保存全网在线的活跃访客信道
    private static final CopyOnWriteArraySet<Session> SESSIONS = new CopyOnWriteArraySet<>();
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    // 🌟 核心破局点：声明一个专属于聊天室的异步线程池，防止落库阻塞 WebSocket 广播
    private static final ExecutorService WRITE_POOL = Executors.newFixedThreadPool(2);

    // 🌟 核心注入：由于 WebSocket 是多实例的，Spring 默认无法直接注入单例 Bean，需要通过静态变量曲线复水
    private static JdbcTemplate jdbcTemplate;
    @Autowired
    public void setJdbcTemplate(JdbcTemplate jdbcTemplate) {
        ChatRoomServiceImpl.jdbcTemplate = jdbcTemplate;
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
            // 1. 接收前端打包上传的原始数据
            InboundMessage incoming = OBJECT_MAPPER.readValue(messageJson, InboundMessage.class);

            // 2. 在后端锁定时钟，注入服务器时间
            OutboundMessage broadcastMsg = new OutboundMessage();
            broadcastMsg.setId(System.currentTimeMillis());
            broadcastMsg.setUsername(incoming.getUsername());
            broadcastMsg.setContent(incoming.getContent());
            broadcastMsg.setIsAudio(incoming.getIsAudio());
            broadcastMsg.setDuration(incoming.getDuration());
            broadcastMsg.setTime(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")));

            // 3. 🎯 核心升级：丢入异步线程池后台落库，MySQL 冲刷与网络广播并行，性能拉满！
            if (jdbcTemplate != null) {
                WRITE_POOL.execute(() -> {
                    try {
                        String sql = "INSERT INTO tb_chat_message (username, content,is_audio,duration) VALUES (?, ?, ?, ?)";
                        jdbcTemplate.update(sql, incoming.getUsername(), incoming.getContent(),incoming.getIsAudio(),incoming.getDuration());
                    } catch (Exception e) {
                        log.error("🚨 聊天历史物理落库失败", e);
                    }
                });
            }

            // 4. 全量原子广播，让所有人实时收到弹幕
            String textPayload = OBJECT_MAPPER.writeValueAsString(broadcastMsg);
            for (Session activeSession : SESSIONS) {
                if (activeSession.isOpen()) {
                    activeSession.getBasicRemote().sendText(textPayload);
                }
            }
        } catch (Exception e) {
            log.error("🚨 矩阵广播解算异常", e);
        }
    }

    @OnError
    public void onError(Session session, Throwable error) {
        log.error("❌ 传输线圈发生物理紊乱", error);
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