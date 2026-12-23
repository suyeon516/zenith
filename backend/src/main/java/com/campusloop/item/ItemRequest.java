package com.campusloop.item;

import java.time.LocalDate;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 물품 등록·수정 요청 */
public record ItemRequest(
        @NotBlank(message = "물품명을 입력해 주세요.")
        @Size(max = 100, message = "물품명은 100자 이하로 입력해 주세요.")
        String name,

        @Size(max = 2000, message = "설명은 2000자 이하로 입력해 주세요.")
        String description,

        @NotNull(message = "카테고리를 선택해 주세요.")
        Category category,

        @NotNull(message = "거래 유형을 선택해 주세요.")
        TradeType tradeType,

        @Min(value = 0, message = "가격은 0원 이상이어야 합니다.")
        @Max(value = 100_000_000, message = "가격이 너무 큽니다.")
        Integer price,

        @Min(value = 1, message = "수량은 1개 이상이어야 합니다.")
        @Max(value = 10_000, message = "수량이 너무 큽니다.")
        Integer totalQuantity,

        LocalDate availableFrom,

        LocalDate availableTo,

        @Size(max = 500, message = "사진 주소가 너무 깁니다.")
        String imageUrl,

        @Size(max = 100, message = "장소는 100자 이하로 입력해 주세요.")
        String location,

        /** true면 등록자를 닉네임 대신 실명으로 보여 준다. 비우면 닉네임 */
        Boolean showRealName) {
}
