package com.campusloop.chat;

import java.io.IOException;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.adapter.NativeWebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import com.campusloop.auth.LoginUser;
import com.campusloop.auth.TokenStore;

import jakarta.websocket.Session;

/**
 * 새 메시지가 왔다고 화면에 바로 알려 주는 웹소켓.
 * 알림에는 내용을 담지 않는다. 알림을 받은 화면이 채팅 API로 대화를 불러오므로 권한 확인은 ChatService 한 곳에서만 한다.
 */
@Component
public class ChatSocket extends TextWebSocketHandler {

    /** 메시지가 저장되면 ChatService가 알린다. */
    public record NewMessage(Long ownerId, Long askerId) {
    }

    private record Connection(Long userId, WebSocketSession session) {
    }

    private static final TextMessage OK = new TextMessage("ok");
    private static final TextMessage NEW = new TextMessage("new");
    /** 화면은 20초마다 토큰을 보낸다. 브라우저가 뒤에 있는 탭을 느리게 돌려도 끊기지 않게 넉넉히 둔다. */
    private static final long MAX_IDLE_MS = 180_000;

    private final TokenStore tokenStore;
    private final Map<String, Connection> connections = new ConcurrentHashMap<>();

    public ChatSocket(TokenStore tokenStore) {
        this.tokenStore = tokenStore;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        ((NativeWebSocketSession) session).getNativeSession(Session.class).setMaxIdleTimeout(MAX_IDLE_MS);
    }

    /**
     * 화면은 연결하자마자, 그 뒤로는 연결을 확인할 때마다 로그인 토큰을 보낸다.
     * 브라우저 웹소켓은 헤더를 넣을 수 없고, 주소에 넣으면 토큰이 서버 기록에 남기 때문이다.
     */
    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws IOException {
        Optional<LoginUser> user = tokenStore.find(message.getPayload());
        if (user.isEmpty()) {
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }
        // 여러 사람의 메시지가 동시에 와도 한 연결에는 차례대로 보내게 한다.
        Connection connection = connections.computeIfAbsent(session.getId(), id -> new Connection(
                user.get().id(), new ConcurrentWebSocketSessionDecorator(session, 5_000, 8 * 1024)));
        send(connection, OK);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        connections.remove(session.getId());
    }

    /** 저장이 확실히 끝난 뒤에 두 사람이 열어 둔 모든 화면에 알린다. */
    @TransactionalEventListener
    public void onNewMessage(NewMessage event) {
        connections.values().stream()
                .filter(connection -> connection.userId().equals(event.ownerId())
                        || connection.userId().equals(event.askerId()))
                .forEach(connection -> send(connection, NEW));
    }

    /** 끊긴 연결 때문에 메시지 보내기가 실패하면 안 되므로, 보내지 못한 연결은 버린다. 화면이 다시 연결한다. */
    private void send(Connection connection, TextMessage message) {
        try {
            connection.session().sendMessage(message);
        } catch (IOException | RuntimeException e) {
            connections.remove(connection.session().getId());
        }
    }
}
