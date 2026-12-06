package com.homeseek.repository;

import com.homeseek.model.Message;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface MessageRepository extends JpaRepository<Message, Long> {

    @Query("select m from Message m where m.listing.id = :listingId "
            + "and ((m.sender.id = :a and m.receiver.id = :b) or (m.sender.id = :b and m.receiver.id = :a)) "
            + "order by m.sentAt asc, m.id asc")
    List<Message> conversation(@Param("listingId") Long listingId, @Param("a") Long a, @Param("b") Long b);

    @Query("select m from Message m where m.sender.id = :userId or m.receiver.id = :userId order by m.sentAt desc, m.id desc")
    List<Message> involving(@Param("userId") Long userId);

    long countByReceiverIdAndReadFalse(Long receiverId);

    boolean existsByListingIdAndSenderIdAndReceiverId(Long listingId, Long senderId, Long receiverId);

    @Transactional
    @Modifying
    @Query("update Message m set m.read = true where m.listing.id = :listingId and m.receiver.id = :me "
            + "and m.sender.id = :other and m.read = false")
    int markRead(@Param("listingId") Long listingId, @Param("me") Long me, @Param("other") Long other);
}
