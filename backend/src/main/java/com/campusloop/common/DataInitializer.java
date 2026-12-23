package com.campusloop.common;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.campusloop.item.Category;
import com.campusloop.item.Item;
import com.campusloop.item.ItemRepository;
import com.campusloop.item.SourceType;
import com.campusloop.item.TradeType;
import com.campusloop.rental.Rental;
import com.campusloop.rental.RentalRepository;
import com.campusloop.user.Role;
import com.campusloop.user.User;
import com.campusloop.user.UserRepository;

/** 서버가 처음 켜질 때 시연용 계정과 물품을 넣는다. 이미 데이터가 있으면 아무것도 하지 않는다. */
@Component
@ConditionalOnProperty(name = "app.seed", havingValue = "true")
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final ItemRepository itemRepository;
    private final RentalRepository rentalRepository;
    private final Clock clock;

    public DataInitializer(UserRepository userRepository, ItemRepository itemRepository,
                           RentalRepository rentalRepository, Clock clock) {
        this.userRepository = userRepository;
        this.itemRepository = itemRepository;
        this.rentalRepository = rentalRepository;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (userRepository.count() > 0) {
            return;
        }

        User minjun = userRepository.save(User.demoStudent("minjun@campusloop.test", "민준", "김민준"));
        User seoyeon = userRepository.save(User.demoStudent("seoyeon@campusloop.test", "서연", "이서연"));
        User jiho = userRepository.save(User.demoStudent("jiho@campusloop.test", "지호", "박지호"));
        User council = userRepository.save(new User("council@campusloop.test", "총학생회", Role.INSTITUTION));
        User computer = userRepository.save(new User("cs@campusloop.test", "컴퓨터공학과", Role.INSTITUTION));

        // 학교 공식 물품
        save(council, "장우산", "비 오는 날 빌려 가세요. 학생증을 확인합니다.",
                Category.LIVING, TradeType.FREE_RENT, 0, 10, "학생회관 1층");
        save(council, "접이식 테이블", "동아리 행사와 부스 운영용 테이블입니다.",
                Category.EVENT, TradeType.FREE_RENT, 0, 20, "학생회관 창고");
        Item calculator = save(council, "공학용 계산기", "시험 기간 대여용 공학용 계산기입니다.",
                Category.STATIONERY, TradeType.FREE_RENT, 0, 5, "학생회관 1층");
        save(computer, "대여용 노트북", "수업과 과제용 15인치 노트북입니다. 충전기 포함.",
                Category.ELECTRONICS, TradeType.FREE_RENT, 0, 2, "공학관 학과 사무실");
        save(computer, "빔프로젝터", "발표 연습과 스터디용. HDMI 케이블 포함.",
                Category.ELECTRONICS, TradeType.FREE_RENT, 0, 1, "공학관 학과 사무실");

        // 학생 개인 물품
        Item laptop = save(minjun, "13인치 노트북", "가벼운 노트북 하루 단위로 빌려드려요.",
                Category.ELECTRONICS, TradeType.PAID_RENT, 8000, 1, "중앙도서관 앞");
        save(minjun, "자료구조 교재", "필기 조금 있습니다.",
                Category.BOOK, TradeType.SALE, 12000, 1, "공학관 로비");
        save(seoyeon, "캠핑 의자 2개 세트", "축제나 MT 갈 때 쓰세요.",
                Category.SPORTS, TradeType.FREE_RENT, 0, 1, "기숙사 정문");
        save(seoyeon, "면접용 정장 재킷", "여성 M 사이즈입니다.",
                Category.CLOTHING, TradeType.PAID_RENT, 5000, 1, "학생회관");
        save(jiho, "책상 스탠드", "자취방 정리하면서 나눔합니다.",
                Category.LIVING, TradeType.FREE, 0, 1, "후문 편의점");
        save(jiho, "기계식 키보드", "갈축, 사용 기간 1년.",
                Category.ELECTRONICS, TradeType.SALE, 35000, 1, "중앙도서관 앞");

        // 승인 화면을 바로 확인할 수 있도록 대기 중인 신청을 하나씩 넣는다.
        saveRequest(calculator, jiho, "내일 시험이라 빌리고 싶습니다.");
        saveRequest(laptop, seoyeon, "도서관 앞에서 받을 수 있을까요?");
    }

    private Item save(User owner, String name, String description, Category category, TradeType tradeType,
                      int price, int totalQuantity, String location) {
        SourceType sourceType = owner.getRole() == Role.INSTITUTION ? SourceType.SCHOOL : SourceType.STUDENT;
        LocalDate from = null;
        LocalDate to = null;
        if (sourceType == SourceType.STUDENT && tradeType.isRental()) {
            from = LocalDate.now(clock);
            to = from.plusDays(30);
        }
        Item item = new Item(owner, sourceType, LocalDateTime.now(clock));
        item.updateDetails(name, description, category, tradeType, price, totalQuantity, from, to, null, location, false);
        return itemRepository.save(item);
    }

    private void saveRequest(Item item, User borrower, String message) {
        LocalDate start = LocalDate.now(clock).plusDays(1);
        LocalDate end = start.plusDays(1);
        rentalRepository.save(new Rental(item, borrower, 1, start, end, 2L * item.getPrice(),
                message, LocalDateTime.now(clock)));
    }
}
