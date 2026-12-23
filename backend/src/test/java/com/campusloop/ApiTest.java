package com.campusloop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.campusloop.user.Role;
import com.campusloop.user.User;
import com.campusloop.user.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/** 실제 API를 호출해 확인하는 테스트. 괄호 안의 TC 번호는 요구사항 명세서 10장의 테스트 ID다. */
@SpringBootTest(properties = {
        "app.seed=false",
        "spring.datasource.url=jdbc:h2:mem:api-test;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class ApiTest {

    @Autowired
    MockMvc mockMvc;
    @Autowired
    ObjectMapper objectMapper;
    @Autowired
    UserRepository userRepository;
    @Autowired
    Clock clock;

    String owner;       // 물품을 등록한 학생의 토큰
    String borrower;    // 빌리려는 학생의 토큰
    String borrower2;
    String school;      // 기관 담당자의 토큰
    LocalDate today;

    record Result(int status, JsonNode body) {
    }

    @BeforeEach
    void setUp() throws Exception {
        owner = login("등록학생", Role.STUDENT);
        borrower = login("신청학생", Role.STUDENT);
        borrower2 = login("신청학생2", Role.STUDENT);
        school = login("총학생회", Role.INSTITUTION);
        today = LocalDate.now(clock);
    }

    @Test
    @DisplayName("시연 시나리오: 사진 업로드 → 등록 → 통합 검색 → 상세 → 신청 → 승인 (TC-005)")
    void demoScenario() throws Exception {
        MockMultipartFile photo = new MockMultipartFile("file", "내 사진.jpg", "image/jpeg", new byte[] {1, 2, 3});
        MockHttpServletResponse uploaded = mockMvc.perform(multipart("/api/images").file(photo)
                .header("Authorization", "Bearer " + owner)).andReturn().getResponse();
        assertThat(uploaded.getStatus()).isEqualTo(201);
        String imageUrl = objectMapper.readTree(uploaded.getContentAsString()).get("imageUrl").asText();
        assertThat(mockMvc.perform(request(HttpMethod.GET, imageUrl)).andReturn().getResponse().getStatus()).isEqualTo(200);

        String keyword = "카메라" + UUID.randomUUID();
        Map<String, Object> mine = item(keyword + " 미러리스", "PAID_RENT", 10000, null);
        mine.put("imageUrl", imageUrl);
        long itemId = id(call("POST", "/api/items", owner, mine));
        call("POST", "/api/items", school, item(keyword + " 삼각대", "FREE_RENT", null, 3));

        Result found = call("GET", "/api/items?keyword=" + keyword + "&category=ELECTRONICS", null, null);
        assertThat(found.body()).hasSize(2);
        assertThat(found.body().findValuesAsText("sourceType")).containsExactlyInAnyOrder("SCHOOL", "STUDENT");

        Result detail = call("GET", "/api/items/" + itemId, null, null);
        assertThat(detail.body().get("imageUrl").asText()).isEqualTo(imageUrl);
        assertThat(detail.body().get("rentable").asBoolean()).isTrue();

        long rentalId = id(rent(borrower, itemId, 1, 0, 0));
        assertThat(call("GET", "/api/rentals/received", owner, null).body().get(0).get("id").asLong()).isEqualTo(rentalId);

        Result approved = call("PATCH", "/api/rentals/" + rentalId + "/approve", owner, null);
        assertThat(approved.body().get("status").asText()).isEqualTo("RESERVED");
        assertThat(call("GET", "/api/rentals/me", borrower, null).body().get(0).get("status").asText()).isEqualTo("RESERVED");
    }

    @Test
    @DisplayName("수량: 신청만으로는 줄지 않고 승인하면 줄며, 반납하면 복구된다 (TC-002, 003, 004, 011)")
    void stock() throws Exception {
        long itemId = id(call("POST", "/api/items", school, item("계산기", "FREE_RENT", null, 5)));
        assertThat(call("GET", "/api/items/" + itemId, null, null).body().get("totalQuantity").asInt()).isEqualTo(5);

        long first = id(rent(borrower, itemId, 2, 0, 1));
        long second = id(rent(borrower2, itemId, 4, 0, 1));
        assertThat(available(itemId)).isEqualTo(5);

        call("PATCH", "/api/rentals/" + first + "/approve", school, null);
        assertThat(available(itemId)).isEqualTo(3);

        assertError(call("PATCH", "/api/rentals/" + second + "/approve", school, null), 409, "OUT_OF_STOCK");
        assertThat(available(itemId)).isEqualTo(3);

        call("PATCH", "/api/rentals/" + first + "/start", school, null);
        JsonNode renting = call("GET", "/api/items/" + itemId, null, null).body();
        assertThat(renting.get("rentedQuantity").asInt()).isEqualTo(2);
        assertThat(renting.get("reservedQuantity").asInt()).isZero();
        assertThat(renting.get("availableQuantity").asInt()).isEqualTo(3);

        Result returned = call("PATCH", "/api/rentals/" + first + "/return", school, null);
        assertThat(returned.body().get("status").asText()).isEqualTo("RETURNED");
        assertThat(available(itemId)).isEqualTo(5);
    }

    @Test
    @DisplayName("재고 1개에 승인 두 건이 동시에 들어와도 하나만 성공한다 (TC-004)")
    void concurrentApproval() throws Exception {
        long itemId = id(call("POST", "/api/items", school, item("빔프로젝터", "FREE_RENT", null, 1)));
        long first = id(rent(borrower, itemId, 1, 0, 0));
        long second = id(rent(borrower2, itemId, 1, 0, 0));

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(1);
        Future<Result> a = pool.submit(() -> {
            ready.await();
            return call("PATCH", "/api/rentals/" + first + "/approve", school, null);
        });
        Future<Result> b = pool.submit(() -> {
            ready.await();
            return call("PATCH", "/api/rentals/" + second + "/approve", school, null);
        });
        ready.countDown();

        assertThat(new int[] {a.get().status(), b.get().status()}).containsExactlyInAnyOrder(200, 409);
        assertThat(available(itemId)).isZero();
        pool.shutdown();
    }

    @Test
    @DisplayName("대여료 = 1일 대여료 × 일수(시작일·종료일 포함) × 수량 (TC-006, 007, 008)")
    void price() throws Exception {
        long paid = id(call("POST", "/api/items", owner, item("정장", "PAID_RENT", 5000, null)));
        assertThat(rent(borrower, paid, 1, 0, 2).body().get("totalPrice").asLong()).isEqualTo(15000);

        Result free = call("POST", "/api/items", owner, item("의자", "FREE_RENT", 9999, null));
        assertThat(free.body().get("price").asInt()).isZero();
        assertThat(rent(borrower, id(free), 1, 0, 2).body().get("totalPrice").asLong()).isZero();
    }

    @Test
    @DisplayName("권한이 없으면 등록·수정·승인할 수 없다 (TC-012)")
    void permission() throws Exception {
        assertError(call("POST", "/api/items", null, item("우산", "FREE_RENT", null, 1)), 401, "UNAUTHORIZED");
        assertError(call("GET", "/api/rentals/me", "wrong-token", null), 401, "UNAUTHORIZED");

        long itemId = id(call("POST", "/api/items", school, item("우산", "FREE_RENT", null, 3)));
        assertError(call("PUT", "/api/items/" + itemId, owner, item("우산", "FREE_RENT", null, 1)), 403, "FORBIDDEN");
        assertError(call("DELETE", "/api/items/" + itemId, owner, null), 403, "FORBIDDEN");

        long rentalId = id(rent(borrower, itemId, 1, 0, 0));
        assertError(call("PATCH", "/api/rentals/" + rentalId + "/approve", borrower, null), 403, "FORBIDDEN");
        assertError(call("PATCH", "/api/rentals/" + rentalId + "/cancel", borrower2, null), 403, "FORBIDDEN");

        long studentItem = id(call("POST", "/api/items", owner, item("의자", "FREE_RENT", null, null)));
        assertError(rent(school, studentItem, 1, 0, 0), 403, "FORBIDDEN");
    }

    @Test
    @DisplayName("잘못된 신청은 거절한다: 기간, 중복, 본인 물품, 판매 물품")
    void invalidRequest() throws Exception {
        Map<String, Object> body = item("자전거", "FREE_RENT", null, null);
        body.put("availableFrom", today.toString());
        body.put("availableTo", today.plusDays(3).toString());
        long itemId = id(call("POST", "/api/items", owner, body));

        assertError(rent(borrower, itemId, 1, 2, 1), 400, "INVALID_REQUEST");
        assertError(rent(borrower, itemId, 1, -1, 1), 400, "INVALID_REQUEST");
        assertError(rent(borrower, itemId, 1, 0, 4), 400, "INVALID_REQUEST");
        assertError(rent(owner, itemId, 1, 0, 1), 400, "INVALID_REQUEST");
        assertError(rent(borrower, itemId, 2, 0, 1), 409, "OUT_OF_STOCK");

        assertThat(rent(borrower, itemId, 1, 0, 3).status()).isEqualTo(201);
        assertError(rent(borrower, itemId, 1, 0, 1), 409, "DUPLICATE_REQUEST");

        long sale = id(call("POST", "/api/items", owner, item("책", "SALE", 1000, null)));
        assertError(rent(borrower, sale, 1, 0, 0), 400, "INVALID_REQUEST");
    }

    @Test
    @DisplayName("상태는 정해진 순서로만 바뀐다: 거절·취소된 신청은 다시 승인할 수 없다")
    void statusFlow() throws Exception {
        long itemId = id(call("POST", "/api/items", owner, item("텐트", "FREE_RENT", null, null)));

        long rejected = id(rent(borrower, itemId, 1, 0, 0));
        assertThat(call("PATCH", "/api/rentals/" + rejected + "/reject", owner, null).status()).isEqualTo(200);
        assertError(call("PATCH", "/api/rentals/" + rejected + "/approve", owner, null), 409, "INVALID_STATUS");

        long cancelled = id(rent(borrower, itemId, 1, 0, 0));
        call("PATCH", "/api/rentals/" + cancelled + "/approve", owner, null);
        assertError(call("PATCH", "/api/rentals/" + cancelled + "/approve", owner, null), 409, "INVALID_STATUS");
        assertThat(available(itemId)).isZero();
        assertThat(call("PATCH", "/api/rentals/" + cancelled + "/cancel", borrower, null).status()).isEqualTo(200);
        assertThat(available(itemId)).isEqualTo(1);

        long renting = id(rent(borrower, itemId, 1, 0, 0));
        call("PATCH", "/api/rentals/" + renting + "/approve", owner, null);
        call("PATCH", "/api/rentals/" + renting + "/start", owner, null);
        assertError(call("PATCH", "/api/rentals/" + renting + "/cancel", borrower, null), 409, "INVALID_STATUS");
        assertError(call("DELETE", "/api/items/" + itemId, owner, null), 409, "INVALID_STATUS");
    }

    @Test
    @DisplayName("물품 수정·상태 변경·삭제가 검색과 대기 중인 신청에 반영된다")
    void itemManagement() throws Exception {
        String name = "키보드" + UUID.randomUUID();
        long itemId = id(call("POST", "/api/items", school, item(name, "FREE_RENT", null, 5)));
        long approved = id(rent(borrower, itemId, 3, 0, 0));
        call("PATCH", "/api/rentals/" + approved + "/approve", school, null);

        assertError(call("PUT", "/api/items/" + itemId, school, item(name, "FREE_RENT", null, 2)), 409, "INVALID_STATUS");
        assertThat(available(itemId)).isEqualTo(2);
        assertThat(call("PUT", "/api/items/" + itemId, school, item(name, "FREE_RENT", null, 8)).status()).isEqualTo(200);
        assertThat(available(itemId)).isEqualTo(5);

        call("PATCH", "/api/items/" + itemId + "/status", school, Map.of("status", "PAUSED"));
        assertThat(call("GET", "/api/items?keyword=" + name, null, null).body()).isEmpty();
        assertThat(call("GET", "/api/items/me", school, null).body()).hasSize(1);

        call("PATCH", "/api/items/" + itemId + "/status", school, Map.of("status", "AVAILABLE"));
        call("PATCH", "/api/rentals/" + approved + "/cancel", borrower, null);
        id(rent(borrower2, itemId, 1, 0, 0));
        assertThat(call("DELETE", "/api/items/" + itemId, school, null).status()).isEqualTo(204);
        assertThat(call("GET", "/api/items/" + itemId, null, null).status()).isEqualTo(404);
        assertThat(call("GET", "/api/rentals/me", borrower2, null).body().get(0).get("status").asText()).isEqualTo("REJECTED");
    }

    @Test
    @DisplayName("물품마다 닉네임과 실명 중에 고를 수 있고, 빌릴 때는 물품 주인에게 항상 실명이 보인다")
    void realName() throws Exception {
        String nickname = "루피" + UUID.randomUUID().toString().substring(0, 8);
        User student = userRepository.save(
                User.demoStudent(UUID.randomUUID() + "@campusloop.test", nickname, "김실명"));
        String token = login(student);
        long mine = id(call("POST", "/api/items", token, item("텐트", "FREE_RENT", null, null)));
        assertThat(ownerName(mine)).isEqualTo(nickname);

        // 닉네임을 쓰는 중이어도 빌릴 때는 실명만 전달된다.
        long others = id(call("POST", "/api/items", owner, item("의자", "FREE_RENT", null, null)));
        id(rent(token, others, 1, 0, 0));
        JsonNode received = call("GET", "/api/rentals/received", owner, null).body().get(0);
        assertThat(received.get("borrower").get("realName").asText()).isEqualTo("김실명");
        assertThat(received.toString()).doesNotContain(nickname);

        // 빌리는 사람에게 물품 주인의 실명은 전달되지 않는다.
        id(rent(borrower, mine, 1, 0, 0));
        JsonNode sent = call("GET", "/api/rentals/me", borrower, null).body().get(0);
        assertThat(sent.get("owner").get("nickname").asText()).isEqualTo(nickname);
        assertThat(sent.toString()).doesNotContain("김실명");

        // 실명을 고른 물품만 실명으로 보이고, 채팅과 대여 화면에도 같은 이름이 나온다.
        Map<String, Object> body = item("천막", "FREE_RENT", null, null);
        body.put("showRealName", true);
        long named = id(call("POST", "/api/items", token, body));
        assertThat(ownerName(named)).isEqualTo("김실명");
        assertThat(id(rent(borrower, named, 1, 0, 0))).isPositive();
        assertThat(call("GET", "/api/rentals/me", borrower, null).body().get(0).get("owner").get("nickname").asText())
                .isEqualTo("김실명");
        assertThat(call("GET", "/api/chats/" + named + "/" + userId(borrower), borrower, null)
                .body().get("partnerName").asText()).isEqualTo("김실명");

        // 닉네임을 바꾸면 닉네임으로 올린 물품에만 반영된다.
        Result updated = profile(token, " " + nickname + "2 ");
        assertThat(updated.status()).isEqualTo(200);
        assertThat(updated.body().get("nickname").asText()).isEqualTo(nickname + "2");
        assertThat(call("GET", "/api/auth/me", token, null).body()).isEqualTo(updated.body());
        assertThat(ownerName(mine)).isEqualTo(nickname + "2");
        assertThat(ownerName(named)).isEqualTo("김실명");
        assertThat(call("GET", "/api/auth/demo-users", null, null).body().toString()).doesNotContain("김실명");
    }

    @Test
    @DisplayName("프로필: 빈 닉네임, 이미 있는 닉네임, 확인되지 않은 실명, 기관 이름 변경은 막는다")
    void invalidProfile() throws Exception {
        assertError(profile(owner, " "), 400, "INVALID_REQUEST");
        assertError(profile(owner, "가".repeat(21)), 400, "INVALID_REQUEST");
        assertError(profile(owner, "총학생회"), 400, "INVALID_REQUEST");
        assertError(profile(school, "다른 기관"), 403, "FORBIDDEN");
        assertError(profile(null, "이름"), 401, "UNAUTHORIZED");

        Map<String, Object> unnamed = item("의자", "FREE_RENT", null, null);
        unnamed.put("showRealName", true);
        assertError(call("POST", "/api/items", owner, unnamed), 400, "INVALID_REQUEST");
    }

    @Test
    @DisplayName("채팅: 물품 주인과 문의한 사람이 주고받고, 읽지 않은 수와 마지막 메시지가 목록에 나온다")
    void chat() throws Exception {
        long itemId = id(call("POST", "/api/items", owner, item("책", "SALE", 1000, null)));
        long asker = userId(borrower);
        String room = "/api/chats/" + itemId + "/" + asker;

        assertThat(call("GET", room, borrower, null).body().get("messages")).isEmpty();
        assertThat(call("GET", "/api/chats", borrower, null).body()).isEmpty();

        assertThat(say(room, borrower, " 아직 있나요? ").body().get("text").asText()).isEqualTo("아직 있나요?");
        say(room, borrower, "오늘 볼 수 있을까요?");
        JsonNode received = call("GET", "/api/chats", owner, null).body().get(0);
        assertThat(received.get("askerId").asLong()).isEqualTo(asker);
        assertThat(received.get("item").get("id").asLong()).isEqualTo(itemId);
        assertThat(received.get("partnerName").asText()).isEqualTo("신청학생");
        assertThat(received.get("lastMessage").asText()).isEqualTo("오늘 볼 수 있을까요?");
        assertThat(received.get("unread").asInt()).isEqualTo(2);
        // 내가 보낸 메시지는 내 목록에서 읽지 않은 수에 넣지 않는다.
        assertThat(call("GET", "/api/chats", borrower, null).body().get(0).get("unread").asInt()).isZero();

        assertThat(call("GET", room, owner, null).body().get("messages")).hasSize(2);
        assertThat(call("GET", "/api/chats", owner, null).body().get(0).get("unread").asInt()).isZero();
        say(room, owner, "네, 있어요.");
        assertThat(call("GET", "/api/chats", borrower, null).body().get(0).get("unread").asInt()).isEqualTo(1);

        JsonNode chat = call("GET", room, borrower, null).body();
        assertThat(chat.get("partnerName").asText()).isEqualTo("등록학생");
        assertThat(chat.get("messages").findValuesAsText("mine")).containsExactly("true", "true", "false");

        // 다른 사람이 문의하면 대화방이 따로 생기고, 최근 대화가 먼저 나온다.
        say("/api/chats/" + itemId + "/" + userId(borrower2), borrower2, "저도 관심 있어요.");
        JsonNode rooms = call("GET", "/api/chats", owner, null).body();
        assertThat(rooms.findValuesAsText("partnerName")).containsExactly("신청학생2", "신청학생");
        assertThat(call("GET", room, borrower, null).body().get("messages")).hasSize(3);

        call("DELETE", "/api/items/" + itemId, owner, null);
        assertThat(call("GET", "/api/chats", owner, null).body()).isEmpty();
        assertError(call("GET", room, borrower, null), 404, "NOT_FOUND");
    }

    @Test
    @DisplayName("채팅: 대화에 참여한 두 사람만 보고 쓸 수 있고, 물품 주인이 아무에게나 말을 걸 수 없다")
    void chatPermission() throws Exception {
        long itemId = id(call("POST", "/api/items", owner, item("책", "SALE", 1000, null)));
        String room = "/api/chats/" + itemId + "/" + userId(borrower);

        assertError(call("GET", room, null, null), 401, "UNAUTHORIZED");
        assertError(call("GET", room, owner, null), 403, "FORBIDDEN");
        assertError(say(room, owner, "사실래요?"), 403, "FORBIDDEN");
        assertThat(say(room, borrower, "안녕하세요").status()).isEqualTo(201);

        assertError(call("GET", room, borrower2, null), 403, "FORBIDDEN");
        assertError(say(room, borrower2, "끼어들기"), 403, "FORBIDDEN");
        assertThat(call("GET", "/api/chats", borrower2, null).body()).isEmpty();

        assertError(say("/api/chats/" + itemId + "/" + userId(owner), owner, "혼잣말"), 400, "INVALID_REQUEST");
        assertError(say(room, borrower, "  "), 400, "INVALID_REQUEST");
        assertError(say(room, borrower, "가".repeat(501)), 400, "INVALID_REQUEST");
        assertError(say("/api/chats/999999/" + userId(borrower), borrower, "안녕하세요"), 404, "NOT_FOUND");
    }

    @Test
    @DisplayName("채팅: 대여를 신청하면 물품 주인에게 실명으로 보이고, 물품 주인이 먼저 말을 걸 수 있다")
    void chatWithBorrower() throws Exception {
        String nickname = "루피" + UUID.randomUUID().toString().substring(0, 8);
        String token = login(userRepository.save(
                User.demoStudent(UUID.randomUUID() + "@campusloop.test", nickname, "김실명")));
        long itemId = id(call("POST", "/api/items", owner, item("의자", "FREE_RENT", null, null)));
        String room = "/api/chats/" + itemId + "/" + userId(token);

        say(room, token, "빌릴 수 있을까요?");
        assertThat(call("GET", room, owner, null).body().get("partnerName").asText()).isEqualTo(nickname);

        id(rent(token, itemId, 1, 0, 0));
        assertThat(call("GET", room, owner, null).body().get("partnerName").asText()).isEqualTo("김실명");
        assertThat(call("GET", "/api/chats", owner, null).body().get(0).get("partnerName").asText()).isEqualTo("김실명");

        id(rent(borrower, itemId, 1, 0, 0));
        assertThat(say("/api/chats/" + itemId + "/" + userId(borrower), owner, "어디서 만날까요?").status()).isEqualTo(201);
    }

    @Test
    @DisplayName("입력값이 잘못되면 400과 안내 메시지를 돌려준다")
    void validation() throws Exception {
        assertError(call("POST", "/api/items", owner, item(" ", "SALE", 1000, null)), 400, "INVALID_REQUEST");
        assertError(call("POST", "/api/items", owner, item("책", "SALE", null, null)), 400, "INVALID_REQUEST");
        assertError(call("POST", "/api/items", owner, item("책", "없는유형", 1000, null)), 400, "INVALID_REQUEST");
        assertError(call("POST", "/api/items", owner, item("의자", "FREE_RENT", null, 2)), 400, "INVALID_REQUEST");
        assertError(call("POST", "/api/items", school, item("책", "SALE", 1000, 1)), 400, "INVALID_REQUEST");
        assertError(call("GET", "/api/items?category=NOPE", null, null), 400, "INVALID_REQUEST");
        assertError(call("GET", "/api/items/999999", null, null), 404, "NOT_FOUND");
        assertError(call("GET", "/api/nothing", null, null), 404, "NOT_FOUND");
    }

    // ---- 아래는 테스트를 짧게 쓰기 위한 도우미 메서드 ----

    private String login(String nickname, Role role) throws Exception {
        return login(userRepository.save(new User(UUID.randomUUID() + "@campusloop.test", nickname, role)));
    }

    private String login(User user) throws Exception {
        Result result = call("POST", "/api/auth/demo-login", null, Map.of("userId", user.getId()));
        assertThat(result.status()).isEqualTo(200);
        return result.body().get("token").asText();
    }

    private Map<String, Object> item(String name, String tradeType, Integer price, Integer totalQuantity) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("category", "ELECTRONICS");
        body.put("tradeType", tradeType);
        body.put("price", price);
        body.put("totalQuantity", totalQuantity);
        return body;
    }

    /** startAfter, endAfter: 오늘부터 며칠 뒤인지 */
    private Result rent(String token, long itemId, int quantity, int startAfter, int endAfter) throws Exception {
        return call("POST", "/api/rentals", token, Map.of(
                "itemId", itemId,
                "quantity", quantity,
                "startDate", today.plusDays(startAfter).toString(),
                "endDate", today.plusDays(endAfter).toString()));
    }

    private Result profile(String token, String nickname) throws Exception {
        return call("PUT", "/api/users/me", token, Map.of("nickname", nickname));
    }

    private Result say(String room, String token, String text) throws Exception {
        return call("POST", room, token, Map.of("text", text));
    }

    private long userId(String token) throws Exception {
        return call("GET", "/api/auth/me", token, null).body().get("id").asLong();
    }

    private String ownerName(long itemId) throws Exception {
        return call("GET", "/api/items/" + itemId, null, null).body().get("owner").get("nickname").asText();
    }

    private int available(long itemId) throws Exception {
        return call("GET", "/api/items/" + itemId, null, null).body().get("availableQuantity").asInt();
    }

    private long id(Result result) {
        assertThat(result.status()).as("응답: %s", result.body()).isEqualTo(201);
        return result.body().get("id").asLong();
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
