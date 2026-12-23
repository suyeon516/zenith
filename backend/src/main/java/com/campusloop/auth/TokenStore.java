package com.campusloop.auth;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/** 로그인 토큰을 서버 메모리에 보관한다. 서버를 재시작하면 모두 로그아웃된다. */
@Component
public class TokenStore {

    private final Map<String, LoginUser> tokens = new ConcurrentHashMap<>();

    public String issue(LoginUser user) {
        String token = UUID.randomUUID().toString();
        tokens.put(token, user);
        return token;
    }

    public Optional<LoginUser> find(String token) {
        return Optional.ofNullable(tokens.get(token));
    }

    public void remove(String token) {
        tokens.remove(token);
    }
}
