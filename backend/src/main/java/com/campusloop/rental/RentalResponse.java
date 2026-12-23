package com.campusloop.rental;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.campusloop.item.Item;
import com.campusloop.item.SourceType;
import com.campusloop.item.TradeType;
import com.campusloop.user.User;

public record RentalResponse(
        Long id,
        RentalStatus status,
        boolean overdue,
        ItemSummary item,
        Person owner,
        Person borrower,
        int quantity,
        LocalDate startDate,
        LocalDate endDate,
        long totalPrice,
        String message,
        LocalDateTime createdAt) {

    public record ItemSummary(Long id, String name, String imageUrl, SourceType sourceType, TradeType tradeType) {
    }

    public record Person(Long id, String nickname) {
        static Person from(User user) {
            return new Person(user.getId(), user.getNickname());
        }
    }

    public static RentalResponse of(Rental rental, LocalDate today) {
        Item item = rental.getItem();
        return new RentalResponse(
                rental.getId(),
                rental.getStatus(),
                rental.isOverdue(today),
                new ItemSummary(item.getId(), item.getName(), item.getImageUrl(),
                        item.getSourceType(), item.getTradeType()),
                Person.from(item.getOwner()),
                Person.from(rental.getBorrower()),
                rental.getQuantity(),
                rental.getStartDate(),
                rental.getEndDate(),
                rental.getTotalPrice(),
                rental.getMessage(),
                rental.getCreatedAt());
    }
}
