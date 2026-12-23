package com.campusloop.rental;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campusloop.auth.LoginUser;
import com.campusloop.common.BusinessException;
import com.campusloop.common.ErrorCode;
import com.campusloop.item.Item;
import com.campusloop.item.ItemRepository;
import com.campusloop.item.ItemStatus;
import com.campusloop.user.Role;
import com.campusloop.user.User;
import com.campusloop.user.UserRepository;

@Service
@Transactional(readOnly = true)
public class RentalService {

    private final RentalRepository rentalRepository;
    private final ItemRepository itemRepository;
    private final UserRepository userRepository;
    private final StockReader stockReader;
    private final Clock clock;

    public RentalService(RentalRepository rentalRepository, ItemRepository itemRepository,
                         UserRepository userRepository, StockReader stockReader, Clock clock) {
        this.rentalRepository = rentalRepository;
        this.itemRepository = itemRepository;
        this.userRepository = userRepository;
        this.stockReader = stockReader;
        this.clock = clock;
    }

    /** 대여 신청. 신청만으로는 수량이 줄지 않고, 승인될 때 줄어든다. */
    @Transactional
    public RentalResponse request(LoginUser login, RentalRequest request) {
        if (login.role() != Role.STUDENT) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "대여 신청은 학생 계정만 할 수 있습니다.");
        }
        User borrower = userRepository.findById(login.id())
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "다시 로그인해 주세요."));
        if (borrower.getBorrowerName() == null) {
            throw new BusinessException(ErrorCode.FORBIDDEN,
                    "실명이 확인되지 않아 대여를 신청할 수 없습니다. 학교 포털로 다시 로그인해 주세요.");
        }
        Item item = itemRepository.findByIdForUpdate(request.itemId())
                .filter(found -> !found.isDeleted())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "물품을 찾을 수 없습니다."));

        if (item.isOwnedBy(login.id())) {
            throw invalid("본인이 등록한 물품은 대여할 수 없습니다.");
        }
        if (!item.getTradeType().isRental()) {
            throw invalid("대여할 수 있는 물품이 아닙니다.");
        }
        checkItemAvailable(item);
        checkPeriod(item, request.startDate(), request.endDate());
        if (rentalRepository.existsByItemIdAndBorrowerIdAndStatus(item.getId(), login.id(), RentalStatus.PENDING)) {
            throw new BusinessException(ErrorCode.DUPLICATE_REQUEST, "이미 승인을 기다리는 신청이 있습니다.");
        }

        int quantity = request.quantity() == null ? 1 : request.quantity();
        checkStock(item, quantity);

        // 시작일과 종료일을 모두 포함한다. 같은 날이면 1일.
        long days = ChronoUnit.DAYS.between(request.startDate(), request.endDate()) + 1;
        long totalPrice = days * item.getPrice() * quantity;

        Rental rental = new Rental(item, borrower, quantity, request.startDate(), request.endDate(),
                totalPrice, request.message(), LocalDateTime.now(clock));
        return toResponse(rentalRepository.save(rental));
    }

    public List<RentalResponse> findMine(LoginUser login) {
        return rentalRepository.findByBorrowerIdOrderByIdDesc(login.id()).stream().map(this::toResponse).toList();
    }

    public List<RentalResponse> findReceived(LoginUser login) {
        return rentalRepository.findByItemOwnerIdOrderByIdDesc(login.id()).stream().map(this::toResponse).toList();
    }

    /** 승인: 이 시점에 수량이 확보된다. */
    @Transactional
    public RentalResponse approve(LoginUser login, Long rentalId) {
        Rental rental = findWithLock(rentalId);
        checkOwner(login, rental);
        rental.checkCanChangeTo(RentalStatus.RESERVED);     // 이미 처리된 신청이면 여기서 오류
        checkItemAvailable(rental.getItem());
        checkStock(rental.getItem(), rental.getQuantity());
        rental.changeStatus(RentalStatus.RESERVED);
        return toResponse(rental);
    }

    @Transactional
    public RentalResponse reject(LoginUser login, Long rentalId) {
        return changeByOwner(login, rentalId, RentalStatus.REJECTED);
    }

    /** 물품을 건네줌: 대여 시작 */
    @Transactional
    public RentalResponse start(LoginUser login, Long rentalId) {
        return changeByOwner(login, rentalId, RentalStatus.RENTED);
    }

    /** 물품을 돌려받음: 대여 완료, 수량 복구 */
    @Transactional
    public RentalResponse confirmReturn(LoginUser login, Long rentalId) {
        return changeByOwner(login, rentalId, RentalStatus.RETURNED);
    }

    /** 취소: 물품을 받기 전까지 신청자가 할 수 있다. 예약 확정 뒤에는 소유자도 할 수 있다. */
    @Transactional
    public RentalResponse cancel(LoginUser login, Long rentalId) {
        Rental rental = findWithLock(rentalId);
        boolean borrower = rental.getBorrower().getId().equals(login.id());
        boolean ownerOfReserved = rental.getItem().isOwnedBy(login.id()) && rental.getStatus() == RentalStatus.RESERVED;
        if (!borrower && !ownerOfReserved) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "이 신청을 취소할 권한이 없습니다.");
        }
        rental.changeStatus(RentalStatus.CANCELLED);
        return toResponse(rental);
    }

    private RentalResponse changeByOwner(LoginUser login, Long rentalId, RentalStatus next) {
        Rental rental = findWithLock(rentalId);
        checkOwner(login, rental);
        rental.changeStatus(next);
        return toResponse(rental);
    }

    /**
     * 반드시 물품을 먼저 잠근 다음 대여 정보를 읽는다.
     * 순서를 바꾸면 다른 요청이 이미 처리한 신청을 예전 상태로 보고 한 번 더 처리할 수 있다.
     */
    private Rental findWithLock(Long rentalId) {
        Long itemId = rentalRepository.findItemId(rentalId).orElseThrow(RentalService::rentalNotFound);
        itemRepository.findByIdForUpdate(itemId).orElseThrow(RentalService::rentalNotFound);
        return rentalRepository.findById(rentalId).orElseThrow(RentalService::rentalNotFound);
    }

    /** 학교 물품은 등록한 기관 담당자, 개인 물품은 등록한 학생이 소유자다. */
    private void checkOwner(LoginUser login, Rental rental) {
        if (!rental.getItem().isOwnedBy(login.id())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "물품을 등록한 사람만 처리할 수 있습니다.");
        }
    }

    private void checkItemAvailable(Item item) {
        if (item.getStatus() != ItemStatus.AVAILABLE) {
            throw new BusinessException(ErrorCode.INVALID_STATUS, "지금은 대여할 수 없는 물품입니다.");
        }
    }

    private void checkPeriod(Item item, LocalDate startDate, LocalDate endDate) {
        if (startDate.isAfter(endDate)) {
            throw invalid("종료일은 시작일과 같거나 늦어야 합니다.");
        }
        if (startDate.isBefore(LocalDate.now(clock))) {
            throw invalid("시작일은 오늘 이후여야 합니다.");
        }
        if (!item.isPeriodAllowed(startDate, endDate)) {
            throw invalid("등록자가 정한 대여 가능 기간을 벗어났습니다.");
        }
    }

    private void checkStock(Item item, int quantity) {
        int available = stockReader.read(item).available();
        if (available < quantity) {
            throw new BusinessException(ErrorCode.OUT_OF_STOCK, "대여 가능 수량이 부족합니다. (현재 " + available + "개)");
        }
    }

    private RentalResponse toResponse(Rental rental) {
        return RentalResponse.of(rental, LocalDate.now(clock));
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(ErrorCode.INVALID_REQUEST, message);
    }

    private static BusinessException rentalNotFound() {
        return new BusinessException(ErrorCode.NOT_FOUND, "대여 신청을 찾을 수 없습니다.");
    }
}
