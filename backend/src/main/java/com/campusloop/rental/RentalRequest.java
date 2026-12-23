package com.campusloop.rental;

import java.time.LocalDate;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 대여 신청 요청. quantity를 보내지 않으면 1개로 처리한다. */
public record RentalRequest(
        @NotNull(message = "물품을 선택해 주세요.")
        Long itemId,

        @NotNull(message = "대여 시작일을 입력해 주세요.")
        LocalDate startDate,

        @NotNull(message = "대여 종료일을 입력해 주세요.")
        LocalDate endDate,

        @Min(value = 1, message = "수량은 1개 이상이어야 합니다.")
        Integer quantity,

        @Size(max = 200, message = "메시지는 200자 이하로 입력해 주세요.")
        String message) {
}
