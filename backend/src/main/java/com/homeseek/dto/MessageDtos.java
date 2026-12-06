package com.homeseek.dto;

import com.homeseek.model.Message;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

public final class MessageDtos {

    private MessageDtos() {}

    /** receiverId is only needed when the owner replies; a tenant always writes to the listing's owner. */
    public record MessageInput(@NotNull Long listingId, Long receiverId, @NotBlank @Size(max = 1000) String content) {}

    public record MessageView(Long id, Long senderId, String senderName, String content, boolean read, LocalDateTime sentAt) {
        public static MessageView from(Message m) {
            return new MessageView(m.id, m.sender.getId(), m.sender.getFullName(), m.content, m.read, m.sentAt);
        }
    }

    public record ConversationView(Long listingId, String listingTitle, Long otherId, String otherName, String lastMessage,
            LocalDateTime lastAt, long unread) {}
}
