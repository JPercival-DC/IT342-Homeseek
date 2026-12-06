package com.homeseek.service;

import com.homeseek.dto.MessageDtos.*;
import com.homeseek.exception.ApiException;
import com.homeseek.model.*;
import com.homeseek.repository.*;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tenant-owner messaging about one listing (FR-033 to FR-036). A conversation is (listing, tenant, owner).
 * Only a tenant can start it, and only with that listing's owner; the owner can answer tenants who wrote first.
 * ponytail: messages are fetched by reload (the page polls); upgrade path is WebSocket/SSE push if live chat is needed.
 */
@Service
public class MessageService {

    private final MessageRepository messages;
    private final ListingRepository listings;
    private final UserRepository users;
    private final NotificationService notifications;

    public MessageService(MessageRepository messages, ListingRepository listings, UserRepository users,
            NotificationService notifications) {
        this.messages = messages;
        this.listings = listings;
        this.users = users;
        this.notifications = notifications;
    }

    @Transactional
    public MessageView send(AuthUserLite me, MessageInput in) {
        Listing listing = listings.findById(in.listingId()).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Listing not found"));
        User sender = users.getReferenceById(me.id());
        User receiver;
        if (me.role() == Role.TENANT) {
            if (listing.status != Listing.Status.APPROVED) {
                throw new ApiException(HttpStatus.NOT_FOUND, "Listing not found");
            }
            if (!listing.owner.isActive()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "This owner can no longer receive messages");
            }
            receiver = listing.owner;
        } else if (me.role() == Role.OWNER && listing.owner.getId().equals(me.id())) {
            if (in.receiverId() == null || !messages.existsByListingIdAndSenderIdAndReceiverId(listing.id, in.receiverId(), me.id())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "You can only reply to tenants who messaged you about this listing");
            }
            receiver = users.getReferenceById(in.receiverId());
        } else {
            throw new ApiException(HttpStatus.FORBIDDEN, "You cannot message about this listing");
        }
        Message m = new Message();
        m.sender = sender;
        m.receiver = receiver;
        m.listing = listing;
        m.content = in.content().trim();
        m.sentAt = LocalDateTime.now();
        messages.save(m);
        notifications.notify(receiver, "NEW_MESSAGE", "New message about " + listing.title + ".");
        return MessageView.from(m);
    }

    /** Opens a thread and marks what the caller received as read (FR-036). */
    @Transactional
    public List<MessageView> thread(Long meId, Long listingId, Long otherId) {
        messages.markRead(listingId, meId, otherId);
        return messages.conversation(listingId, meId, otherId).stream().map(MessageView::from).toList();
    }

    @Transactional(readOnly = true)
    public List<ConversationView> conversations(Long meId) {
        Map<String, ConversationView> out = new LinkedHashMap<>();   // newest first, so the first hit per thread is its last message
        for (Message m : messages.involving(meId)) {
            User other = m.sender.getId().equals(meId) ? m.receiver : m.sender;
            String key = m.listing.id + ":" + other.getId();
            boolean unread = m.receiver.getId().equals(meId) && !m.read;
            ConversationView cur = out.get(key);
            out.put(key, cur == null
                    ? new ConversationView(m.listing.id, m.listing.title, other.getId(), other.getFullName(), m.content,
                            m.sentAt, unread ? 1 : 0)
                    : new ConversationView(cur.listingId(), cur.listingTitle(), cur.otherId(), cur.otherName(),
                            cur.lastMessage(), cur.lastAt(), cur.unread() + (unread ? 1 : 0)));
        }
        return List.copyOf(out.values());
    }

    @Transactional(readOnly = true)
    public long unread(Long meId) {
        return messages.countByReceiverIdAndReadFalse(meId);
    }

    /** Just the caller fields this service needs, so it does not depend on the security package. */
    public record AuthUserLite(Long id, Role role) {}
}
