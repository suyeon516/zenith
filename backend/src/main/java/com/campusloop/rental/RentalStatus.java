package com.campusloop.rental;

/**
 * 대여 상태 흐름
 *
 *   PENDING ─승인→ RESERVED ─물품 전달→ RENTED ─반납 확인→ RETURNED
 *      ├─거절→ REJECTED     │
 *      └─취소→ CANCELLED ←──┘ 취소
 */
public enum RentalStatus {

    PENDING("승인 대기"),
    RESERVED("예약 확정"),
    RENTED("대여 중"),
    RETURNED("대여 완료"),
    REJECTED("거절"),
    CANCELLED("취소");

    private final String label;

    RentalStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public boolean canChangeTo(RentalStatus next) {
        return switch (this) {
            case PENDING -> next == RESERVED || next == REJECTED || next == CANCELLED;
            case RESERVED -> next == RENTED || next == CANCELLED;
            case RENTED -> next == RETURNED;
            case RETURNED, REJECTED, CANCELLED -> false;
        };
    }
}
