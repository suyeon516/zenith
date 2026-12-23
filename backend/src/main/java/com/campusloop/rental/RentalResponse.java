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
        Owner owner,
        Borrower borrower,
        int quantity,
        LocalDate startDate,
        LocalDate endDate,
        long totalPrice,
        String message,
        LocalDateTime createdAt) {

    public record ItemSummary(Long id, String name, String imageUrl, SourceType sourceType, TradeType tradeType) {
    }

    /** nickname은 화면에 보여 줄 이름이다. 등록할 때 실명을 골랐으면 실명이 들어간다. */
    public record Owner(Long id, String nickname) {
    }

    /** 빌리는 사람은 도난을 막기 위해 항상 실명으로 알린다. 대여 정보는 물품 주인과 신청한 본인만 볼 수 있다. */
    public record Borrower(Long id, String realName) {
    }

    public static RentalResponse of(Rental rental, LocalDate today) {
        Item item = rental.getItem();
        User borrower = rental.getBorrower();
        return new RentalResponse(
                rental.getId(),
                rental.getStatus(),
                rental.isOverdue(today),
                new ItemSummary(item.getId(), item.getName(), item.getImageUrl(),
                        item.getSourceType(), item.getTradeType()),
                new Owner(item.getOwner().getId(), item.getOwnerName()),
                new Borrower(borrower.getId(), borrower.getBorrowerName()),
                rental.getQuantity(),
                rental.getStartDate(),
                rental.getEndDate(),
                rental.getTotalPrice(),
                rental.getMessage(),
                rental.getCreatedAt());
    }
}
