package com.campusloop.common;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

import com.campusloop.chat.ChatSocket;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final ChatSocket chatSocket;
    private final String[] corsOrigins;

    public WebSocketConfig(ChatSocket chatSocket, @Value("${app.cors-origins}") String[] corsOrigins) {
        this.chatSocket = chatSocket;
        this.corsOrigins = corsOrigins;
    }

    /** API와 같은 주소의 화면에서만 연결할 수 있다. */
    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(chatSocket, "/ws/chat").setAllowedOriginPatterns(corsOrigins);
    }
}
