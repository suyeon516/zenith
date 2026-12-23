package com.campusloop.item;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campusloop.auth.LoginUser;
import com.campusloop.common.BusinessException;
import com.campusloop.common.ErrorCode;
import com.campusloop.rental.Rental;
import com.campusloop.rental.RentalRepository;
import com.campusloop.rental.RentalStatus;
import com.campusloop.rental.Stock;
import com.campusloop.rental.StockReader;
import com.campusloop.user.Role;
import com.campusloop.user.User;
import com.campusloop.user.UserRepository;

@Service
@Transactional(readOnly = true)
public class ItemService {

    private final ItemRepository itemRepository;
    private final RentalRepository rentalRepository;
    private final UserRepository userRepository;
    private final StockReader stockReader;
    private final Clock clock;

    public ItemService(ItemRepository itemRepository, RentalRepository rentalRepository,
                       UserRepository userRepository, StockReader stockReader, Clock clock) {
        this.itemRepository = itemRepository;
        this.rentalRepository = rentalRepository;
        this.userRepository = userRepository;
        this.stockReader = stockReader;
        this.clock = clock;
    }

    /** 학교 물품과 학생 물품을 함께 검색한다. */
    public List<ItemResponse> search(ItemSearch search, boolean rentableOnly, ItemSort sort) {
        return toResponses(itemRepository.findAll(search.toSpecification(), sort.getSort())).stream()
                .filter(item -> !rentableOnly || item.rentable())
                .toList();
    }

    public List<ItemResponse> findMine(LoginUser login) {
        return toResponses(itemRepository.findByOwnerIdAndDeletedFalseOrderByIdDesc(login.id()));
    }

    public ItemResponse findOne(Long itemId) {
        Item item = itemRepository.findByIdAndDeletedFalse(itemId).orElseThrow(ItemService::itemNotFound);
        return toResponse(item);
    }

    @Transactional
    public ItemResponse create(LoginUser login, ItemRequest request) {
        User owner = userRepository.findById(login.id())
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "다시 로그인해 주세요."));
        // 물품 구분은 요청값이 아니라 로그인한 사람의 역할로 정한다.
        SourceType sourceType = owner.getRole() == Role.INSTITUTION ? SourceType.SCHOOL : SourceType.STUDENT;

        Item item = new Item(owner, sourceType, LocalDateTime.now(clock));
        applyDetails(item, request, 0);
        return toResponse(itemRepository.save(item));
    }

    @Transactional
    public ItemResponse update(LoginUser login, Long itemId, ItemRequest request) {
        Item item = findMyItemForUpdate(login, itemId);
        Stock stock = stockReader.read(item);

        if (request.tradeType() != item.getTradeType() && stock.inUse() > 0) {
            throw new BusinessException(ErrorCode.INVALID_STATUS, "예약 또는 대여 중인 물품은 거래 유형을 바꿀 수 없습니다.");
        }
        applyDetails(item, request, stock.inUse());
        if (!item.getTradeType().isRental()) {
            rejectPendingRentals(itemId);
        }
        return toResponse(item);
    }

    @Transactional
    public ItemResponse changeStatus(LoginUser login, Long itemId, ItemStatus status) {
        Item item = findMyItemForUpdate(login, itemId);
        if (status == ItemStatus.CLOSED) {
            checkNotInUse(item, "예약 또는 대여 중인 물품은 거래 완료로 바꿀 수 없습니다.");
            rejectPendingRentals(itemId);
        }
        item.changeStatus(status);
        return toResponse(item);
    }

    @Transactional
    public void delete(LoginUser login, Long itemId) {
        Item item = findMyItemForUpdate(login, itemId);
        checkNotInUse(item, "예약 또는 대여 중인 물품은 삭제할 수 없습니다.");
        rejectPendingRentals(itemId);
        item.delete();
    }

    /** 거래 유형과 역할에 맞는 값인지 모두 검사한 다음 물품에 반영한다. inUse는 예약·대여 중인 수량이다. */
    private void applyDetails(Item item, ItemRequest request, int inUse) {
        TradeType tradeType = request.tradeType();
        boolean school = item.getSourceType() == SourceType.SCHOOL;

        if (school && !tradeType.isRental()) {
            throw invalid("학교 공식 물품은 무료 대여 또는 유료 대여로만 등록할 수 있습니다.");
        }

        // 무료 유형이면 화면에 남아 있던 가격이 넘어와도 0원으로 저장한다.
        int price = 0;
        if (tradeType.isPaid()) {
            if (request.price() == null || request.price() == 0) {
                throw invalid(tradeType.getLabel() + " 물품은 가격을 입력해 주세요.");
            }
            price = request.price();
        }

        int totalQuantity = request.totalQuantity() == null ? 1 : request.totalQuantity();
        if (!school && totalQuantity != 1) {
            throw invalid("학생 개인 물품은 1개씩 등록해 주세요.");
        }
        if (totalQuantity < inUse) {
            throw new BusinessException(ErrorCode.INVALID_STATUS,
                    "예약·대여 중인 수량(" + inUse + "개)보다 적게 줄일 수 없습니다.");
        }

        LocalDate from = tradeType.isRental() ? request.availableFrom() : null;
        LocalDate to = tradeType.isRental() ? request.availableTo() : null;
        if (from != null && to != null && from.isAfter(to)) {
            throw invalid("대여 가능 기간의 시작일이 종료일보다 늦습니다.");
        }

        boolean showRealName = Boolean.TRUE.equals(request.showRealName());
        if (showRealName && item.getOwner().getRealName() == null) {
            throw invalid("학교 포털에서 확인된 실명이 없어 닉네임으로만 등록할 수 있습니다.");
        }

        item.updateDetails(request.name().trim(), request.description(), request.category(), tradeType,
                price, totalQuantity, from, to, request.imageUrl(), request.location(), showRealName);
    }

    private Item findMyItemForUpdate(LoginUser login, Long itemId) {
        Item item = itemRepository.findByIdForUpdate(itemId)
                .filter(found -> !found.isDeleted())
                .orElseThrow(ItemService::itemNotFound);
        if (!item.isOwnedBy(login.id())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "본인이 등록한 물품만 관리할 수 있습니다.");
        }
        return item;
    }

    private void checkNotInUse(Item item, String message) {
        if (stockReader.read(item).inUse() > 0) {
            throw new BusinessException(ErrorCode.INVALID_STATUS, message);
        }
    }

    private void rejectPendingRentals(Long itemId) {
        for (Rental rental : rentalRepository.findByItemIdAndStatus(itemId, RentalStatus.PENDING)) {
            rental.changeStatus(RentalStatus.REJECTED);
        }
    }

    private ItemResponse toResponse(Item item) {
        return ItemResponse.of(item, stockReader.read(item), LocalDate.now(clock));
    }

    private List<ItemResponse> toResponses(List<Item> items) {
        Map<Long, Stock> stocks = stockReader.readAll(items);
        LocalDate today = LocalDate.now(clock);
        return items.stream().map(item -> ItemResponse.of(item, stocks.get(item.getId()), today)).toList();
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(ErrorCode.INVALID_REQUEST, message);
    }

    private static BusinessException itemNotFound() {
        return new BusinessException(ErrorCode.NOT_FOUND, "물품을 찾을 수 없습니다.");
    }
}
