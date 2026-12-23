package com.campusloop.item;

/** AI 이미지 인식 결과의 category도 이 코드 중 하나여야 한다. */
public enum Category {

    ELECTRONICS("전자기기"),
    BOOK("도서·교재"),
    STATIONERY("문구·학용품"),
    CLOTHING("의류·잡화"),
    SPORTS("스포츠·레저"),
    LIVING("생활용품"),
    EVENT("행사용품"),
    ETC("기타");

    private final String label;

    Category(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
