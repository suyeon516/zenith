package com.campusloop.item;

/**
 * 등록자가 직접 바꾸는 게시 상태.
 * "예약 중", "대여 중"은 대여 기록으로 계산할 수 있으므로 여기에 저장하지 않는다.
 */
public enum ItemStatus {

    AVAILABLE("거래 가능"),
    PAUSED("일시 중지"),       // 수리 중, 분실 등
    CLOSED("거래 완료");

    private final String label;

    ItemStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
