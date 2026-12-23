package com.campusloop.chat;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campusloop.auth.LoginUser;
import com.campusloop.common.BusinessException;
import com.campusloop.common.ErrorCode;
import com.campusloop.item.Item;
import com.campusloop.item.ItemRepository;
import com.campusloop.rental.RentalRepository;
import com.campusloop.user.User;
import com.campusloop.user.UserRepository;

@Service
@Transactional(readOnly = true)
public class ChatService {

    private final ChatRepository chatRepository;
    private final ItemRepository itemRepository;
    private final RentalRepository rentalRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public ChatService(ChatRepository chatRepository, ItemRepository itemRepository,
                       RentalRepository rentalRepository, UserRepository userRepository,
                       ApplicationEventPublisher events, Clock clock) {
        this.chatRepository = chatRepository;
        this.itemRepository = itemRepository;
        this.rentalRepository = rentalRepository;
        this.userRepository = userRepository;
        this.events = events;
        this.clock = clock;
    }

    /** 대화방: 어떤 물품에 대해 누가 문의했는가 */
    private record Room(Item item, User asker) {
    }

    private record RoomId(Long itemId, Long askerId) {
    }

    public List<ChatRoomResponse> findRooms(LoginUser login) {
        Map<RoomId, Long> unread = new HashMap<>();
        chatRepository.countUnread(login.id())
                .forEach(row -> unread.put(new RoomId(row.getItemId(), row.getAskerId()), row.getTotal()));

        return chatRepository.findLastMessages(login.id()).stream().map(last -> {
            Item item = last.getItem();
            User asker = last.getAsker();
            return new ChatRoomResponse(
                    new ChatRoomResponse.ItemSummary(item.getId(), item.getName(), item.getImageUrl(), item.getCategory()),
                    asker.getId(),
                    partnerName(login, new Room(item, asker)),
                    last.getContent(),
                    last.getCreatedAt(),
                    unread.getOrDefault(new RoomId(item.getId(), asker.getId()), 0L));
        }).toList();
    }

    @Transactional
    public ChatResponse read(LoginUser login, Long itemId, Long askerId) {
        Room room = findMyRoom(login, itemId, askerId);
        String partnerName = partnerName(login, room);
        chatRepository.markRead(itemId, askerId, login.id());
        return new ChatResponse(partnerName, chatRepository.findByItemIdAndAskerIdOrderById(itemId, askerId).stream()
                .map(message -> ChatResponse.Message.of(message, login.id()))
                .toList());
    }

    @Transactional
    public ChatResponse.Message send(LoginUser login, Long itemId, Long askerId, String text) {
        Room room = findMyRoom(login, itemId, askerId);
        User sender = askerId.equals(login.id()) ? room.asker() : room.item().getOwner();
        ChatMessage message = chatRepository.save(
                new ChatMessage(room.item(), room.asker(), sender, text.trim(), LocalDateTime.now(clock)));
        events.publishEvent(new ChatSocket.NewMessage(room.item().getOwner().getId(), askerId));
        return ChatResponse.Message.of(message, login.id());
    }

    /** 물품 주인과 문의한 사람, 두 명만 대화를 보고 쓸 수 있다. */
    private Room findMyRoom(LoginUser login, Long itemId, Long askerId) {
        Item item = itemRepository.findByIdAndDeletedFalse(itemId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "물품을 찾을 수 없습니다."));
        boolean owner = item.isOwnedBy(login.id());
        if (!owner && !askerId.equals(login.id())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "대화에 참여한 사람만 볼 수 있습니다.");
        }
        if (item.isOwnedBy(askerId)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "본인이 등록한 물품에는 문의할 수 없습니다.");
        }
        // 물품 주인이 아무에게나 먼저 말을 걸 수는 없다.
        if (owner && !chatRepository.existsByItemIdAndAskerId(itemId, askerId)
                && !rentalRepository.existsByItemIdAndBorrowerId(itemId, askerId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "문의하거나 대여를 신청한 사람과만 대화할 수 있습니다.");
        }
        User asker = userRepository.findById(askerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "다시 로그인해 주세요."));
        return new Room(item, asker);
    }

    /** 물품 주인은 등록할 때 고른 이름으로, 문의한 사람은 닉네임으로 보인다. 대여를 신청하면 물품 주인에게 실명으로 보인다. */
    private String partnerName(LoginUser login, Room room) {
        User asker = room.asker();
        if (asker.getId().equals(login.id())) {
            return room.item().getOwnerName();
        }
        boolean borrower = asker.getBorrowerName() != null
                && rentalRepository.existsByItemIdAndBorrowerId(room.item().getId(), asker.getId());
        return borrower ? asker.getBorrowerName() : asker.getNickname();
    }
}
