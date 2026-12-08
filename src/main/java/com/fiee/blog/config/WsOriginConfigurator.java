package com.fiee.blog.config;

import jakarta.websocket.HandshakeResponse;
import jakarta.websocket.server.HandshakeRequest;
import jakarta.websocket.server.ServerEndpointConfig;

import java.util.Set;

/**
 * WebSocket 握手 Origin 校验配置器（防 CSWSH 跨站 WebSocket 劫持）
 */
public class WsOriginConfigurator extends ServerEndpointConfig.Configurator {

    private static final Set<String> ALLOWED_ORIGINS = Set.of(
            "https://www.aifiee.cn",
            "https://aifiee.cn",
            "http://localhost:3000",
            "http://127.0.0.1:3000",
            "http://localhost:5173",
            "http://127.0.0.1:5173"
    );

    @Override
    public boolean checkOrigin(String originHeaderValue) {
        if (originHeaderValue == null || originHeaderValue.isBlank()) {
            return false;
        }
        return ALLOWED_ORIGINS.contains(originHeaderValue.trim());
    }

    @Override
    public void modifyHandshake(ServerEndpointConfig sec, HandshakeRequest request, HandshakeResponse response) {
        super.modifyHandshake(sec, request, response);
    }
}
