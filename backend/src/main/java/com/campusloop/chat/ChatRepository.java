package com.campusloop.chat;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChatRepository extends JpaRepository<ChatMessage, Long> {

    /** countUnread 결과 한 줄: 어느 대화방에, 읽지 않은 메시지가 몇 개인지 */
    interface UnreadRow {
        Long getItemId();

        Long getAskerId();

        Long getTotal();
    }

    List<ChatMessage> findByItemIdAndAskerIdOrderById(Long itemId, Long askerId);

    boolean existsByItemIdAndAskerId(Long itemId, Long askerId);

    /** 내가 참여한 대화방마다 마지막 메시지 하나씩. 최근에 대화한 방이 먼저 나온다. */
    @Query("""
            select m from ChatMessage m
            join fetch m.item i join fetch i.owner join fetch m.asker
            where m.id in (
                select max(last.id) from ChatMessage last
                where last.item.deleted = false and (last.asker.id = :userId or last.item.owner.id = :userId)
                group by last.item.id, last.asker.id)
            order by m.id desc
            """)
    List<ChatMessage> findLastMessages(@Param("userId") Long userId);

    @Query("""
            select m.item.id as itemId, m.asker.id as askerId, count(m) as total
            from ChatMessage m
            where (m.asker.id = :userId or m.item.owner.id = :userId)
                and m.sender.id <> :userId and m.readByPartner = false
            group by m.item.id, m.asker.id
            """)
    List<UnreadRow> countUnread(@Param("userId") Long userId);

    /** 상대방이 보낸 메시지를 읽음으로 바꾼다. */
    @Modifying
    @Query("""
            update ChatMessage m set m.readByPartner = true
            where m.item.id = :itemId and m.asker.id = :askerId
                and m.sender.id <> :readerId and m.readByPartner = false
            """)
    void markRead(@Param("itemId") Long itemId, @Param("askerId") Long askerId, @Param("readerId") Long readerId);
}
