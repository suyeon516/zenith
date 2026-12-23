package com.campusloop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.campusloop.user.Role;
import com.campusloop.user.User;
import com.campusloop.user.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/** 포털 로그인 테스트. 실제 학교 서버 대신, 같은 형식으로 응답하는 가짜 서버를 띄워 확인한다. */
@SpringBootTest(properties = {
        "app.seed=false",
        "spring.datasource.url=jdbc:h2:mem:portal-test;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class PortalLoginTest {

    /** 특수문자와 한글이 섞여도 그대로 전달되는지 함께 확인한다. */
    static final String PASSWORD = "p&w+ =%1비번";
    static final String LOGGED_OUT = "{\"_SUBMIT_ERROR_\":{\"ERRMSG\":\"자동로그아웃 처리 되었습니다.\",\"ERRTYPE\":\"LOGOUT\"}}";

    static final HttpServer PORTAL = startFakePortal();
    static volatile int portalStatus;       // 200이 아니면 포털 장애를 흉내 낸다
    static volatile String userInfoBody;    // null이 아니면 학번 조회가 이 내용을 돌려준다

    @Autowired
    MockMvc mockMvc;
    @Autowired
    ObjectMapper objectMapper;
    @Autowired
    UserRepository userRepository;
    @Autowired
    Clock clock;

    record Result(int status, JsonNode body) {
    }

    @DynamicPropertySource
    static void portalAddress(DynamicPropertyRegistry registry) {
        String url = "http://127.0.0.1:" + PORTAL.getAddress().getPort();
        registry.add("app.portal-url", () -> url);
        registry.add("app.sjpt-url", () -> url);
    }

    @AfterAll
    static void stopPortal() {
        PORTAL.stop(0);
    }

    @BeforeEach
    void setUp() {
        portalStatus = 200;
        userInfoBody = null;
    }

    @Test
    @DisplayName("포털 로그인에 성공하면 학생 계정이 생기고, 다시 로그인하면 같은 계정을 쓴다 (TC-001)")
    void success() throws Exception {
        Result first = portalLogin("23010001", PASSWORD);
        assertThat(first.status()).as("응답: %s", first.body()).isEqualTo(200);
        assertThat(first.body().get("user").get("role").asText()).isEqualTo("STUDENT");
        assertThat(first.body().toString()).doesNotContain("23010001");

        Result me = call("GET", "/api/auth/me", first.body().get("token").asText(), null);
        assertThat(me.body()).isEqualTo(first.body().get("user"));

        Result second = portalLogin(" 23010001 ", PASSWORD);
        assertThat(second.body().get("user")).isEqualTo(first.body().get("user"));
    }

    @Test
    @DisplayName("포털의 실명을 저장하되 닉네임으로 시작한다. 실명을 확인하지 못한 학생은 빌릴 수 없다")
    void realName() throws Exception {
        JsonNode user = portalLogin("23010005", PASSWORD).body().get("user");
        assertThat(user.get("realName").asText()).isEqualTo("홍길동");
        assertThat(user.get("nickname").asText()).startsWith("학생");

        User owner = userRepository.save(new User("owner@campusloop.test", "주인", Role.STUDENT));
        String ownerToken = call("POST", "/api/auth/demo-login", null, Map.of("userId", owner.getId()))
                .body().get("token").asText();
        long itemId = call("POST", "/api/items", ownerToken,
                Map.of("name", "의자", "category", "LIVING", "tradeType", "FREE_RENT")).body().get("id").asLong();
        String today = LocalDate.now(clock).toString();
        Map<String, Object> rental = Map.of("itemId", itemId, "startDate", today, "endDate", today);

        userInfoBody = "{\"dm_UserInfo\":{\"INTG_USR_NO\":\"23010006\",\"RUNNING_SEJONG\":\"x\"}}";
        Result unnamed = portalLogin("23010006", PASSWORD);
        assertThat(unnamed.status()).isEqualTo(200);
        assertThat(unnamed.body().get("user").get("realName").isNull()).isTrue();
        assertError(call("POST", "/api/rentals", unnamed.body().get("token").asText(), rental), 403, "FORBIDDEN");

        // 다음 로그인에서 이름이 확인되면 같은 계정에 채워지고 빌릴 수 있다.
        userInfoBody = null;
        Result named = portalLogin("23010006", PASSWORD);
        assertThat(named.body().get("user").get("id")).isEqualTo(unnamed.body().get("user").get("id"));
        Result rented = call("POST", "/api/rentals", named.body().get("token").asText(), rental);
        assertThat(rented.status()).as("응답: %s", rented.body()).isEqualTo(201);
        assertThat(rented.body().get("borrower").get("realName").asText()).isEqualTo("홍길동");
    }

    @Test
    @DisplayName("비밀번호가 틀리면 401이고 계정이 생기지 않는다")
    void wrongPassword() throws Exception {
        assertError(portalLogin("23010002", "wrong"), 401, "LOGIN_FAILED");
        assertThat(userRepository.findByStudentNo("23010002")).isEmpty();
        assertError(portalLogin("", PASSWORD), 400, "INVALID_REQUEST");
        assertError(portalLogin("23010002", " "), 400, "INVALID_REQUEST");
    }

    @Test
    @DisplayName("포털에 장애가 나거나 응답 형식이 바뀌면 비밀번호 오류가 아니라 502로 알린다")
    void portalError() throws Exception {
        portalStatus = 503;
        assertError(portalLogin("23010003", PASSWORD), 502, "PORTAL_ERROR");

        portalStatus = 200;
        for (String body : List.of("<html>점검 중</html>", "", "{}")) {
            userInfoBody = body;
            assertError(portalLogin("23010003", PASSWORD), 502, "PORTAL_ERROR");
        }
    }

    @Test
    @DisplayName("비밀번호가 필요 없는 데모 로그인으로는 포털 학생의 계정에 들어갈 수 없다")
    void demoLoginCannotOpenPortalAccount() throws Exception {
        User demo = userRepository.save(new User("demo@campusloop.test", "데모", Role.STUDENT));
        long portalUserId = portalLogin("23010004", PASSWORD).body().get("user").get("id").asLong();

        List<Long> listed = new ArrayList<>();
        call("GET", "/api/auth/demo-users", null, null).body().forEach(user -> listed.add(user.get("id").asLong()));
        assertThat(listed).contains(demo.getId()).doesNotContain(portalUserId);

        assertError(call("POST", "/api/auth/demo-login", null, Map.of("userId", portalUserId)), 403, "FORBIDDEN");
        assertThat(call("POST", "/api/auth/demo-login", null, Map.of("userId", demo.getId())).status()).isEqualTo(200);
    }

    @Test
    @DisplayName("동시에 로그인해도 서로 섞이지 않고, 같은 학생의 계정은 하나만 생긴다")
    void concurrentLogin() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        List<Future<Result>> results = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            String studentNo = "2401000" + i % 4;   // 학생 4명이 4번씩
            results.add(pool.submit(() -> portalLogin(studentNo, PASSWORD)));
        }
        for (int i = 0; i < 16; i++) {
            Result result = results.get(i).get();
            assertThat(result.status()).as("응답: %s", result.body()).isEqualTo(200);
            long expected = userRepository.findByStudentNo("2401000" + i % 4).orElseThrow().getId();
            assertThat(result.body().get("user").get("id").asLong()).isEqualTo(expected);
        }
        pool.shutdown();
    }

    // ---- 가짜 포털: 로그인 → ssotoken 쿠키 → JSESSIONID 쿠키 → 학번 ----

    private static HttpServer startFakePortal() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.setExecutor(Executors.newCachedThreadPool(task -> {
                Thread thread = new Thread(task);
                thread.setDaemon(true);
                return thread;
            }));
            server.createContext("/jsp/login/login_action.jsp", exchange -> {
                String form = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                if (PASSWORD.equals(formValue(form, "password")) && "Y".equals(formValue(form, "mainLogin"))) {
                    exchange.getResponseHeaders().add("Set-Cookie",
                            "ssotoken=" + formValue(form, "id") + "; Path=/; Max-Age=3600");
                }
                respond(exchange, "<html></html>");
            });
            server.createContext("/main/view/Login/doSsoLogin.do", exchange -> {
                String studentNo = cookie(exchange, "ssotoken");
                if (studentNo != null) {
                    exchange.getResponseHeaders().add("Set-Cookie", "JSESSIONID=" + studentNo + "; Path=/; HttpOnly");
                }
                respond(exchange, "<html></html>");
            });
            server.createContext("/main/sys/UserInfo/initUserInfo.do", exchange -> {
                String studentNo = cookie(exchange, "JSESSIONID");
                String body = studentNo == null ? LOGGED_OUT
                        : "{\"dm_UserInfo\":{\"INTG_USR_NO\":\"" + studentNo + "\",\"INTG_USR_NM\":\"홍길동\",\"RUNNING_SEJONG\":\"x\"}}";
                respond(exchange, userInfoBody == null ? body : userInfoBody);
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void respond(HttpExchange exchange, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(portalStatus, bytes.length == 0 ? -1 : bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private static String formValue(String form, String name) {
        for (String pair : form.split("&")) {
            if (pair.startsWith(name + "=")) {
                return URLDecoder.decode(pair.substring(name.length() + 1), StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    /** 이름=값 형태의 쿠키만 알아듣는다. */
    private static String cookie(HttpExchange exchange, String name) {
        for (String header : exchange.getRequestHeaders().getOrDefault("Cookie", List.of())) {
            for (String pair : header.split(";")) {
                if (pair.trim().startsWith(name + "=") && !pair.contains("\"")) {
                    return pair.trim().substring(name.length() + 1);
                }
            }
        }
        return null;
    }

    // ---- 아래는 테스트를 짧게 쓰기 위한 도우미 메서드 ----

    private Result portalLogin(String studentNo, String password) throws Exception {
        return call("POST", "/api/auth/portal-login", null, Map.of("studentNo", studentNo, "password", password));
    }

    private void assertError(Result result, int status, String code) {
        assertThat(result.status()).as("응답: %s", result.body()).isEqualTo(status);
        assertThat(result.body().get("code").asText()).isEqualTo(code);
        assertThat(result.body().get("message").asText()).isNotBlank();
    }

    private Result call(String method, String url, String token, Object body) throws Exception {
        MockHttpServletRequestBuilder builder = request(HttpMethod.valueOf(method), url);
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
        }
        MockHttpServletResponse response = mockMvc.perform(builder).andReturn().getResponse();
        return new Result(response.getStatus(), objectMapper.readTree(response.getContentAsString(StandardCharsets.UTF_8)));
    }
}
