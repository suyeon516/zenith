package com.campusloop.item;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.hibernate.annotations.ColumnDefault;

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

/** 학교 공식 물품과 학생 개인 물품을 한 테이블에 저장한다. sourceType으로 구분한다. */
@Entity
@Table(name = "items")
public class Item {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id")
    private User owner;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SourceType sourceType;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 2000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Category category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TradeType tradeType;

    /** 판매가 또는 1일 대여료(원). 무료 유형은 0 */
    @Column(nullable = false)
    private int price;

    /** 전체 보유 수량. 학생 개인 물품은 항상 1 */
    @Column(nullable = false)
    private int totalQuantity;

    /** 대여 가능 기간. 비어 있으면 제한 없음 */
    private LocalDate availableFrom;

    private LocalDate availableTo;

    @Column(length = 500)
    private String imageUrl;

    /** 보관 장소 또는 거래 희망 장소 */
    @Column(length = 100)
    private String location;

    /** true면 등록자를 닉네임 대신 실명으로 보여 준다. 물품마다 등록할 때 고른다. */
    @Column(nullable = false)
    @ColumnDefault("false") // 이미 물품이 들어 있는 DB에도 이 칸을 추가할 수 있게 한다
    private boolean showRealName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ItemStatus status = ItemStatus.AVAILABLE;

    /** 대여 이력을 남기기 위해 실제로 지우지 않고 표시만 한다. */
    @Column(nullable = false)
    private boolean deleted = false;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    protected Item() {
    }

    public Item(User owner, SourceType sourceType, LocalDateTime createdAt) {
        this.owner = owner;
        this.sourceType = sourceType;
        this.createdAt = createdAt;
    }

    /** 등록과 수정에서 함께 쓴다. 값 검사는 ItemService에서 끝낸 뒤 호출한다. */
    public void updateDetails(String name, String description, Category category, TradeType tradeType,
                              int price, int totalQuantity, LocalDate availableFrom, LocalDate availableTo,
                              String imageUrl, String location, boolean showRealName) {
        this.name = name;
        this.description = description;
        this.category = category;
        this.tradeType = tradeType;
        this.price = price;
        this.totalQuantity = totalQuantity;
        this.availableFrom = availableFrom;
        this.availableTo = availableTo;
        this.imageUrl = imageUrl;
        this.location = location;
        this.showRealName = showRealName;
    }

    public void changeStatus(ItemStatus status) {
        this.status = status;
    }

    public void delete() {
        this.deleted = true;
    }

    public boolean isOwnedBy(Long userId) {
        return owner.getId().equals(userId);
    }

    /** 다른 사람에게 보이는 등록자 이름 */
    public String getOwnerName() {
        return showRealName ? owner.getRealName() : owner.getNickname();
    }

    /** 신청 기간이 등록자가 정한 대여 가능 기간 안에 있는가? */
    public boolean isPeriodAllowed(LocalDate startDate, LocalDate endDate) {
        boolean afterFrom = availableFrom == null || !startDate.isBefore(availableFrom);
        boolean beforeTo = availableTo == null || !endDate.isAfter(availableTo);
        return afterFrom && beforeTo;
    }

    public Long getId() {
        return id;
    }

    public User getOwner() {
        return owner;
    }

    public SourceType getSourceType() {
        return sourceType;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public Category getCategory() {
        return category;
    }

    public TradeType getTradeType() {
        return tradeType;
    }

    public int getPrice() {
        return price;
    }

    public int getTotalQuantity() {
        return totalQuantity;
    }

    public LocalDate getAvailableFrom() {
        return availableFrom;
    }

    public LocalDate getAvailableTo() {
        return availableTo;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public String getLocation() {
        return location;
    }

    public ItemStatus getStatus() {
        return status;
    }

    public boolean isDeleted() {
        return deleted;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
