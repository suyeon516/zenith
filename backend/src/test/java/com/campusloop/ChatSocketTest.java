package com.campusloop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/** 실제 서버를 띄워 웹소켓 알림을 확인한다. 시연 데이터의 계정 1 민준, 2 서연, 3 지호를 쓴다. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.seed=true",
        "spring.datasource.url=jdbc:h2:mem:socket-test;DB_CLOSE_DELAY=-1"
})
class ChatSocketTest {

    @LocalServerPort
    int port;
    @Autowired
    ObjectMapper objectMapper;

    final HttpClient http = HttpClient.newHttpClient();

    /** 받은 알림을 차례로 모은다. 연결이 닫히면 "closed 번호"가 들어온다. */
    static class Screen implements WebSocket.Listener {

        final BlockingQueue<String> received = new LinkedBlockingQueue<>();
        WebSocket socket;

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            received.add(data.toString());
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            received.add("closed " + statusCode);
            return null;
        }

        String next() throws InterruptedException {
            return received.poll(5, TimeUnit.SECONDS);
        }
    }

    @Test
    @DisplayName("채팅 알림: 메시지를 보내면 대화하는 두 사람의 모든 화면에만 바로 알린다")
    void notifiesBothSides() throws Exception {
        String owner = login(1);
        String asker = login(2);
        String other = login(3);
        long itemId = post("/api/items", owner,
                "{\"name\":\"책\",\"category\":\"BOOK\",\"tradeType\":\"SALE\",\"price\":1000}").get("id").asLong();

        Screen ownerScreen = open(owner);
        Screen ownerSecondScreen = open(owner);
        Screen askerScreen = open(asker);
        Screen otherScreen = open(other);

        post("/api/chats/" + itemId + "/2", asker, "{\"text\":\"안녕하세요\"}");
        assertThat(ownerScreen.next()).isEqualTo("new");
        assertThat(ownerSecondScreen.next()).isEqualTo("new");
        assertThat(askerScreen.next()).isEqualTo("new");

        // 한 화면을 닫아도 나머지 화면에는 계속 알린다.
        ownerSecondScreen.socket.sendClose(WebSocket.NORMAL_CLOSURE, "").join();
        assertThat(ownerSecondScreen.next()).isEqualTo("closed 1000");
        post("/api/chats/" + itemId + "/2", owner, "{\"text\":\"네\"}");
        assertThat(ownerScreen.next()).isEqualTo("new");
        assertThat(askerScreen.next()).isEqualTo("new");

        // 다른 사람은 두 번 모두 아무 알림도 받지 않는다.
        otherScreen.socket.sendText(other, true).join();
        assertThat(otherScreen.next()).isEqualTo("ok");
        assertThat(otherScreen.received).isEmpty();
    }

    @Test
    @DisplayName("채팅 알림: 로그인하지 않았거나 로그아웃했으면 연결을 끊는다")
    void requiresLogin() throws Exception {
        assertThat(connect("없는 토큰", null).next()).isEqualTo("closed 1008");

        String token = login(1);
        Screen screen = open(token);
        post("/api/auth/logout", token, "");
        screen.socket.sendText(token, true).join();
        assertThat(screen.next()).isEqualTo("closed 1008");
    }

    @Test
    @DisplayName("채팅 알림: 허용한 주소의 화면에서만 연결할 수 있다")
    void checksOrigin() throws Exception {
        assertThat(connect(login(1), "http://localhost:5173").next()).isEqualTo("ok");
        assertThatThrownBy(() -> connect(login(1), "https://evil.example")).hasMessageContaining("403");
    }

    private Screen open(String token) throws Exception {
        Screen screen = connect(token, null);
        assertThat(screen.next()).isEqualTo("ok");
        return screen;
    }

    private Screen connect(String token, String origin) throws Exception {
        Screen screen = new Screen();
        WebSocket.Builder builder = http.newWebSocketBuilder();
        if (origin != null) {
            builder.header("Origin", origin);
        }
        try {
            screen.socket = builder.buildAsync(URI.create("ws://localhost:" + port + "/ws/chat"), screen).join();
        } catch (CompletionException e) {
            WebSocketHandshakeException refused = (WebSocketHandshakeException) e.getCause();
            throw new IllegalStateException("연결 거절: " + refused.getResponse().statusCode());
        }
        screen.socket.sendText(token, true).join();
        return screen;
    }

    private String login(long userId) throws Exception {
        return post("/api/auth/demo-login", null, "{\"userId\":" + userId + "}").get("token").asText();
    }

    private JsonNode post(String path, String token, String json) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isBetween(200, 299);
        return objectMapper.readTree(response.body());
    }
}
