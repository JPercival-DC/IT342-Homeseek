package com.homeseek.controller;

import com.homeseek.dto.ListingDtos.ListingView;
import com.homeseek.dto.MessageDtos.*;
import com.homeseek.dto.NotificationDtos.NotificationView;
import com.homeseek.model.Role;
import com.homeseek.security.AuthUser;
import com.homeseek.service.FavoriteService;
import com.homeseek.service.MessageService;
import com.homeseek.service.NotificationService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Favorites (tenant only), messages (tenant and owner; the service refuses anything else) and notifications (all roles). */
@RestController
public class EngagementController {

    private final FavoriteService favorites;
    private final MessageService messages;
    private final NotificationService notifications;

    public EngagementController(FavoriteService favorites, MessageService messages, NotificationService notifications) {
        this.favorites = favorites;
        this.messages = messages;
        this.notifications = notifications;
    }

    @GetMapping("/api/tenant/favorites")
    public List<ListingView> favorites(@AuthenticationPrincipal AuthUser me) {
        return favorites.list(me.id());
    }

    @PutMapping("/api/tenant/favorites/{listingId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void addFavorite(@AuthenticationPrincipal AuthUser me, @PathVariable Long listingId) {
        favorites.add(me.id(), listingId);
    }

    @DeleteMapping("/api/tenant/favorites/{listingId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeFavorite(@AuthenticationPrincipal AuthUser me, @PathVariable Long listingId) {
        favorites.remove(me.id(), listingId);
    }

    @PostMapping("/api/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public MessageView send(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody MessageInput in) {
        return messages.send(new MessageService.AuthUserLite(me.id(), me.role()), in);
    }

    @GetMapping("/api/messages")
    public List<ConversationView> conversations(@AuthenticationPrincipal AuthUser me) {
        return messages.conversations(me.id());
    }

    @GetMapping("/api/messages/{listingId}/{otherId}")
    public List<MessageView> thread(@AuthenticationPrincipal AuthUser me, @PathVariable Long listingId, @PathVariable Long otherId) {
        return messages.thread(me.id(), listingId, otherId);
    }

    @GetMapping("/api/notifications")
    public List<NotificationView> notifications(@AuthenticationPrincipal AuthUser me) {
        return notifications.list(me.id());
    }

    @GetMapping("/api/notifications/unread-count")
    public Map<String, Long> unread(@AuthenticationPrincipal AuthUser me) {
        return Map.of("notifications", notifications.unread(me.id()), "messages", messages.unread(me.id()));
    }

    @PatchMapping("/api/notifications/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        notifications.markRead(me.id(), id);
    }

    @PatchMapping("/api/notifications/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void readAll(@AuthenticationPrincipal AuthUser me) {
        notifications.markAllRead(me.id());
    }
}
