package com.campusloop.auth;

import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.campusloop.common.BusinessException;
import com.campusloop.common.ErrorCode;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 세종대학교 포털에 대신 로그인해 보고, 성공하면 학번과 이름을 돌려준다.
 * 흐름 참고: https://github.com/chemistryx/sjpt-rest-client-poc
 *
 *   1. 포털 로그인 → 2. 학사정보시스템 연동(SSO) → 3. 로그인한 사람의 학번과 이름 조회
 *
 * 비밀번호는 포털에 전달만 하고 저장하거나 로그로 남기지 않는다.
 */
@Component
public class PortalClient {

    private static final Logger log = LoggerFactory.getLogger(PortalClient.class);

    /** 이름이 들어 있을 만한 항목. 공개된 문서가 없어 학번 항목(INTG_USR_NO)의 이름 규칙을 보고 정했다. */
    private static final List<String> NAME_FIELDS = List.of("INTG_USR_NM", "STUDENT_NM", "USR_NM", "USER_NM", "KOR_NM");

    /** 3번 요청에 붙이는 실행 정보. 아직 누구인지 모르는 단계라 값이 모두 비어 있다. */
    private static final String EMPTY_CONTEXT = Base64.getEncoder().encodeToString(
            encode("{\"_runIntgUsrNo\":\"\",\"_runPgLoginDt\":\"\",\"_runningSejong\":\"\"}")
                    .getBytes(StandardCharsets.UTF_8));

    private final String portalUrl;
    private final String sjptUrl;
    private final ObjectMapper objectMapper;

    public PortalClient(@Value("${app.portal-url}") String portalUrl,
                        @Value("${app.sjpt-url}") String sjptUrl,
                        ObjectMapper objectMapper) {
        this.portalUrl = portalUrl;
        this.sjptUrl = sjptUrl;
        this.objectMapper = objectMapper;
    }

    /** 포털이 확인해 준 학생. 이름을 찾지 못하면 name은 null이다. */
    public record Student(String studentNo, String name) {
    }

    public Student login(String studentNo, String password) {
        // 쿠키에 로그인 상태가 담기므로 요청마다 새로 만든다. 함께 쓰면 다른 사람으로 로그인될 수 있다.
        HttpClient http = HttpClient.newBuilder()
                .cookieHandler(new PortalCookies())
                .version(HttpClient.Version.HTTP_1_1)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(5))
                .build();

        send(http, HttpRequest.newBuilder(URI.create(portalUrl + "/jsp/login/login_action.jsp"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Referer", portalUrl + "/jsp/login/loginSSL.jsp")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "mainLogin=Y&id=" + encode(studentNo) + "&password=" + encode(password))));

        send(http, HttpRequest.newBuilder(URI.create(sjptUrl + "/main/view/Login/doSsoLogin.do"))
                .header("Referer", portalUrl + "/")
                .GET());

        String userInfo = send(http, HttpRequest.newBuilder(
                        URI.create(sjptUrl + "/main/sys/UserInfo/initUserInfo.do?addParam=" + EMPTY_CONTEXT))
                .header("Accept", "application/json")
                .header("Content-Type", "application/json; charset=\"UTF-8\"")
                .header("Origin", sjptUrl)
                .header("Referer", sjptUrl)
                .header("submissionid", "mf___subMainUserInfoInit")
                .POST(HttpRequest.BodyPublishers.noBody()));
        return readStudent(userInfo);
    }

    /** 로그인에 실패해도 1, 2번은 정상(200)으로 응답한다. 3번 응답의 내용으로만 성공 여부를 알 수 있다. */
    private Student readStudent(String userInfo) {
        JsonNode root;
        try {
            root = objectMapper.readTree(userInfo);
        } catch (JsonProcessingException e) {
            throw portalError();
        }
        JsonNode user = root.path("dm_UserInfo");
        String studentNo = user.path("INTG_USR_NO").asText("").trim();
        if (!studentNo.isEmpty()) {
            return new Student(studentNo, readName(user));
        }
        if (root.path("_SUBMIT_ERROR_").path("ERRTYPE").asText().equals("LOGOUT")) {
            throw new BusinessException(ErrorCode.LOGIN_FAILED, "학번 또는 비밀번호를 확인해 주세요.");
        }
        throw portalError();
    }

    private String readName(JsonNode user) {
        for (String field : NAME_FIELDS) {
            String name = user.path(field).asText("").trim();
            if (!name.isEmpty()) {
                return name;
            }
        }
        // 개인정보가 남지 않도록 값은 빼고 항목 이름만 기록한다. 이 중에서 이름 항목을 찾아 NAME_FIELDS에 넣으면 된다.
        List<String> fields = new ArrayList<>();
        user.fieldNames().forEachRemaining(fields::add);
        log.warn("포털 응답에서 이름을 찾지 못했습니다. 받은 항목: {}", fields);
        return null;
    }

    private String send(HttpClient http, HttpRequest.Builder request) {
        try {
            HttpResponse<String> response = http.send(request.timeout(Duration.ofSeconds(10)).build(),
                    HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 400) {
                throw portalError();
            }
            return response.body();
        } catch (IOException e) {
            throw portalError();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw portalError();
        }
    }

    private static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }

    private static BusinessException portalError() {
        return new BusinessException(ErrorCode.PORTAL_ERROR, "학교 포털에 연결하지 못했습니다. 잠시 후 다시 시도해 주세요.");
    }

    /**
     * 자바의 CookieManager는 유효 기간(Max-Age)이 있는 쿠키를 $Version="1"; 이름="값" 형태로 바꿔 보낸다.
     * 이 형태를 알아듣지 못하는 서버가 많아서, 브라우저처럼 이름=값 형태로 보내게 한다.
     */
    private static class PortalCookies extends CookieManager {

        PortalCookies() {
            super(null, CookiePolicy.ACCEPT_ALL);
        }

        @Override
        public void put(URI uri, Map<String, List<String>> responseHeaders) throws IOException {
            super.put(uri, responseHeaders);
            getCookieStore().getCookies().forEach(cookie -> cookie.setVersion(0));
        }
    }
}
