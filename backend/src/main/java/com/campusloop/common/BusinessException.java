package com.campusloop.common;

/** 업무 규칙을 어겼을 때 던지는 예외. GlobalExceptionHandler가 JSON 응답으로 바꿔 준다. */
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
