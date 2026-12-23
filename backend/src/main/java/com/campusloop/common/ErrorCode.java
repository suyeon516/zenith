package com.campusloop.common;

import org.springframework.http.HttpStatus;

/** 프론트엔드는 응답의 code 값으로 오류 종류를 구분한다. */
public enum ErrorCode {

    INVALID_REQUEST(HttpStatus.BAD_REQUEST),        // 입력값이 잘못됨
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED),          // 로그인이 필요함
    LOGIN_FAILED(HttpStatus.UNAUTHORIZED),          // 학번 또는 비밀번호가 틀림
    FORBIDDEN(HttpStatus.FORBIDDEN),                // 권한이 없음
    NOT_FOUND(HttpStatus.NOT_FOUND),                // 대상을 찾을 수 없음
    OUT_OF_STOCK(HttpStatus.CONFLICT),              // 대여 가능 수량 부족
    INVALID_STATUS(HttpStatus.CONFLICT),            // 지금 상태에서는 할 수 없는 작업
    DUPLICATE_REQUEST(HttpStatus.CONFLICT),         // 이미 대기 중인 신청이 있음
    PORTAL_ERROR(HttpStatus.BAD_GATEWAY),           // 학교 포털이 응답하지 않거나 응답 형식이 바뀜
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR);

    private final HttpStatus status;

    ErrorCode(HttpStatus status) {
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
