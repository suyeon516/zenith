package com.campusloop.chat;

import java.time.LocalDateTime;

import com.campusloop.item.Category;

/** 채팅 목록의 한 줄. item.id와 askerId로 대화방을 구분한다. */
public record ChatRoomResponse(
        ItemSummary item,
        Long askerId,
        String partnerName,
        String lastMessage,
        LocalDateTime lastMessageAt,
        long unread) {

    public record ItemSummary(Long id, String name, String imageUrl, Category category) {
    }
}
