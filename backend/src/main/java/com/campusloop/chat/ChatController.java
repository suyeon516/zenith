package com.campusloop.chat;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.campusloop.auth.Login;
import com.campusloop.auth.LoginUser;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 대화방 주소는 물품 번호와 문의한 사람의 번호로 만든다. 문의하는 사람은 askerId에 자기 번호를 넣는다. */
@RestController
@RequestMapping("/api/chats")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    public record MessageRequest(
            @NotBlank(message = "메시지를 입력해 주세요.")
            @Size(max = 500, message = "메시지는 500자까지 보낼 수 있습니다.")
            String text) {
    }

    /** 내 채팅 목록 */
    @GetMapping
    public List<ChatRoomResponse> rooms(@Login LoginUser login) {
        return chatService.findRooms(login);
    }

    /** 대화 내용. 화면이 새 메시지 알림을 받을 때마다 부른다. 받은 메시지는 읽음이 된다. */
    @GetMapping("/{itemId}/{askerId}")
    public ChatResponse read(@Login LoginUser login, @PathVariable("itemId") Long itemId,
                             @PathVariable("askerId") Long askerId) {
        return chatService.read(login, itemId, askerId);
    }

    @PostMapping("/{itemId}/{askerId}")
    @ResponseStatus(HttpStatus.CREATED)
    public ChatResponse.Message send(@Login LoginUser login, @PathVariable("itemId") Long itemId,
                                     @PathVariable("askerId") Long askerId,
                                     @Valid @RequestBody MessageRequest request) {
        return chatService.send(login, itemId, askerId, request.text());
    }
}
