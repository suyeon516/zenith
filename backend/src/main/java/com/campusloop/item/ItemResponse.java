package com.campusloop.item;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.campusloop.rental.Stock;

/** 목록과 상세 화면이 같은 응답을 쓴다. */
public record ItemResponse(
        Long id,
        SourceType sourceType,
        Owner owner,
        String name,
        String description,
        Category category,
        TradeType tradeType,
        int price,
        String imageUrl,
        String location,
        LocalDate availableFrom,
        LocalDate availableTo,
        ItemStatus status,
        int totalQuantity,
        int reservedQuantity,
        int rentedQuantity,
        int availableQuantity,
        boolean rentable,
        LocalDateTime createdAt) {

    /** nickname은 화면에 보여 줄 이름이다. 등록할 때 실명을 골랐으면 실명이 들어간다. */
    public record Owner(Long id, String nickname) {
    }

    public static ItemResponse of(Item item, Stock stock, LocalDate today) {
        boolean notExpired = item.getAvailableTo() == null || !item.getAvailableTo().isBefore(today);
        boolean rentable = item.getTradeType().isRental()
                && item.getStatus() == ItemStatus.AVAILABLE
                && notExpired
                && stock.available() > 0;

        return new ItemResponse(
                item.getId(),
                item.getSourceType(),
                new Owner(item.getOwner().getId(), item.getOwnerName()),
                item.getName(),
                item.getDescription(),
                item.getCategory(),
                item.getTradeType(),
                item.getPrice(),
                item.getImageUrl(),
                item.getLocation(),
                item.getAvailableFrom(),
                item.getAvailableTo(),
                item.getStatus(),
                stock.total(),
                stock.reserved(),
                stock.rented(),
                stock.available(),
                rentable,
                item.getCreatedAt());
    }
}
