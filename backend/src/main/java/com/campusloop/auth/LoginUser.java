package com.campusloop.auth;

import com.campusloop.user.Role;

/** 토큰으로 확인한 로그인 사용자 */
public record LoginUser(Long id, Role role) {
}
