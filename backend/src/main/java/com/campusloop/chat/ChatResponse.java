package com.campusloop.chat;

import java.time.LocalDateTime;
import java.util.List;

/** 대화방 하나의 내용 */
public record ChatResponse(String partnerName, List<Message> messages) {

    public record Message(Long id, boolean mine, String text, LocalDateTime createdAt) {

        static Message of(ChatMessage message, Long readerId) {
            return new Message(message.getId(), message.getSender().getId().equals(readerId),
                    message.getContent(), message.getCreatedAt());
        }
    }
}
