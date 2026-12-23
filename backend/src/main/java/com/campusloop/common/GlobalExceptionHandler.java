package com.campusloop.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** 모든 오류를 { "code": "...", "message": "..." } 한 가지 형태로 통일한다. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    public record ErrorBody(String code, String message) {
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorBody> handleBusiness(BusinessException e) {
        return body(e.getErrorCode().getStatus(), e.getErrorCode(), e.getMessage());
    }

    /** @Valid 검사 실패: 첫 번째 오류 메시지만 보여 준다. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorBody> handleValidation(MethodArgumentNotValidException e) {
        FieldError error = e.getBindingResult().getFieldError();
        String message = error == null ? "입력값을 확인해 주세요." : error.getDefaultMessage();
        return body(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REQUEST, message);
    }

    /** JSON 형식 오류, 없는 카테고리 코드, 잘못된 날짜 형식 등 */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorBody> handleUnreadable(HttpMessageNotReadableException e) {
        return body(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REQUEST,
                "요청 본문을 읽을 수 없습니다. JSON 형식, 코드 값, 날짜(yyyy-MM-dd)를 확인해 주세요.");
    }

    /** ?category=없는값 처럼 주소의 값이 잘못된 경우 */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorBody> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return body(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REQUEST, e.getName() + " 값이 올바르지 않습니다.");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorBody> handleOthers(Exception e) {
        // 없는 주소(404), 허용되지 않은 메서드(405), 사진 용량 초과(413) 등 스프링이 상태 코드를 정해 둔 예외
        if (e instanceof ErrorResponse response) {
            HttpStatusCode status = response.getStatusCode();
            ErrorCode code = status.value() == 404 ? ErrorCode.NOT_FOUND : ErrorCode.INVALID_REQUEST;
            String message = status.value() == 413 ? "사진은 10MB 이하만 올릴 수 있습니다." : "잘못된 요청입니다. 주소와 메서드를 확인해 주세요.";
            return body(status, code, message);
        }
        log.error("처리하지 못한 오류", e);
        return body(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR, "서버 오류가 발생했습니다.");
    }

    private ResponseEntity<ErrorBody> body(HttpStatusCode status, ErrorCode code, String message) {
        return ResponseEntity.status(status).body(new ErrorBody(code.name(), message));
    }
}
