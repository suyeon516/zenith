package com.campusloop.rental;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.campusloop.common.BusinessException;
import com.campusloop.common.ErrorCode;
import com.campusloop.item.Item;
import com.campusloop.user.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "rentals")
public class Rental {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "item_id")
    private Item item;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "borrower_id")
    private User borrower;

    @Column(nullable = false)
    private int quantity;

    @Column(nullable = false)
    private LocalDate startDate;

    @Column(nullable = false)
    private LocalDate endDate;

    /** 신청 시점의 대여료 합계(원). 나중에 물품 가격이 바뀌어도 그대로 유지된다. */
    @Column(nullable = false)
    private long totalPrice;

    /** 신청자가 남기는 말 (수령 장소·시간 등) */
    @Column(length = 200)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RentalStatus status = RentalStatus.PENDING;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    protected Rental() {
    }

    public Rental(Item item, User borrower, int quantity, LocalDate startDate, LocalDate endDate,
                  long totalPrice, String message, LocalDateTime createdAt) {
        this.item = item;
        this.borrower = borrower;
        this.quantity = quantity;
        this.startDate = startDate;
        this.endDate = endDate;
        this.totalPrice = totalPrice;
        this.message = message;
        this.createdAt = createdAt;
    }

    /** 허용된 순서로만 상태가 바뀐다. 예: 거절된 신청은 다시 승인할 수 없다. */
    public void changeStatus(RentalStatus next) {
        checkCanChangeTo(next);
        this.status = next;
    }

    public void checkCanChangeTo(RentalStatus next) {
        if (!status.canChangeTo(next)) {
            throw new BusinessException(ErrorCode.INVALID_STATUS,
                    "'" + status.getLabel() + "' 상태에서는 '" + next.getLabel() + "'(으)로 바꿀 수 없습니다.");
        }
    }

    /** 반납 예정일이 지났는데 아직 대여 중인가? */
    public boolean isOverdue(LocalDate today) {
        return status == RentalStatus.RENTED && endDate.isBefore(today);
    }

    public Long getId() {
        return id;
    }

    public Item getItem() {
        return item;
    }

    public User getBorrower() {
        return borrower;
    }

    public int getQuantity() {
        return quantity;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public long getTotalPrice() {
        return totalPrice;
    }

    public String getMessage() {
        return message;
    }

    public RentalStatus getStatus() {
        return status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
