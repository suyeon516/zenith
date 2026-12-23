package com.campusloop.chat;

import java.time.LocalDateTime;

import com.campusloop.item.Item;
import com.campusloop.user.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * 채팅 메시지 하나. 대화방은 따로 저장하지 않는다.
 * 물품(item)과 문의한 사람(asker)이 같은 메시지를 모으면 대화방 하나가 된다.
 */
@Entity
@Table(name = "chat_messages", indexes = @Index(name = "idx_chat_room", columnList = "item_id, asker_id"))
public class ChatMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "item_id")
    private Item item;

    /** 물품 주인에게 문의한 사람. 물품 주인이 보낸 답장에도 같은 값이 들어간다. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "asker_id")
    private User asker;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sender_id")
    private User sender;

    @Column(nullable = false, length = 500)
    private String content;

    /** 상대방이 읽었는가 */
    @Column(nullable = false)
    private boolean readByPartner;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    protected ChatMessage() {
    }

    public ChatMessage(Item item, User asker, User sender, String content, LocalDateTime createdAt) {
        this.item = item;
        this.asker = asker;
        this.sender = sender;
        this.content = content;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public Item getItem() {
        return item;
    }

    public User getAsker() {
        return asker;
    }

    public User getSender() {
        return sender;
    }

    public String getContent() {
        return content;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
