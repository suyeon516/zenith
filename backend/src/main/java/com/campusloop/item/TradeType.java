package com.campusloop.item;

public enum TradeType {

    SALE("중고 판매"),
    FREE("무료 나눔"),
    FREE_RENT("무료 대여"),
    PAID_RENT("유료 대여");

    private final String label;

    TradeType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** 대여 신청을 받을 수 있는 유형인가? */
    public boolean isRental() {
        return this == FREE_RENT || this == PAID_RENT;
    }

    /** 가격을 입력해야 하는 유형인가? */
    public boolean isPaid() {
        return this == SALE || this == PAID_RENT;
    }
}
