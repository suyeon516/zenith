package com.campusloop.user;

/** 본인에게만 보내는 정보. 실명이 들어 있으므로 다른 사람에게 보내지 않는다. */
public record UserResponse(Long id, String email, String nickname, Role role, String realName) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getNickname(), user.getRole(),
                user.getRealName());
    }
}
