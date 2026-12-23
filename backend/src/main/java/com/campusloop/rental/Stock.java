package com.campusloop.rental;

/** 물품 하나의 수량 현황 */
public record Stock(int total, int reserved, int rented) {

    /** 대여 가능 수량 = 전체 수량 - 대여 중 수량 - 예약 확정 수량 */
    public int available() {
        return total - rented - reserved;
    }

    /** 예약 확정 + 대여 중 수량 */
    public int inUse() {
        return reserved + rented;
    }
}
