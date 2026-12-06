package com.homeseek.service;

import com.homeseek.dto.ListingDtos.ListingView;
import com.homeseek.dto.UserResponse;
import com.homeseek.exception.ApiException;
import com.homeseek.model.Listing;
import com.homeseek.model.User;
import com.homeseek.repository.ListingRepository;
import com.homeseek.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Admin verification of listings (FR-045 to FR-048) and user activation (FR-048). */
@Service
public class AdminService {

    public record AdminUser(Long id, String fullName, String email, String phone, String role, boolean active) {}

    private final ListingRepository listings;
    private final UserRepository users;
    private final NotificationService notifications;

    public AdminService(ListingRepository listings, UserRepository users, NotificationService notifications) {
        this.listings = listings;
        this.users = users;
        this.notifications = notifications;
    }

    @Transactional(readOnly = true)
    public List<ListingView> listings(Listing.Status status) {
        return listings.findByStatusOrderByCreatedAtAsc(status == null ? Listing.Status.PENDING : status).stream()
                .map(ListingView::from).toList();
    }

    @Transactional
    public ListingView approve(Long adminId, Long id) {
        Listing l = pending(id);
        l.status = Listing.Status.APPROVED;
        l.rejectionReason = null;
        stamp(l, adminId);
        notifications.notify(l.owner, "LISTING_APPROVED", "Your listing \"" + l.title + "\" was approved and is now public.");
        return ListingView.from(l);
    }

    @Transactional
    public ListingView reject(Long adminId, Long id, String reason) {
        Listing l = pending(id);
        l.status = Listing.Status.REJECTED;
        l.rejectionReason = reason.trim();
        stamp(l, adminId);
        notifications.notify(l.owner, "LISTING_REJECTED", "Your listing \"" + l.title + "\" was rejected: " + l.rejectionReason);
        return ListingView.from(l);
    }

    @Transactional(readOnly = true)
    public List<AdminUser> users(String text) {
        return users.findTop100ByEmailContainingIgnoreCaseOrderByIdAsc(text == null ? "" : text.trim()).stream()
                .map(u -> new AdminUser(u.getId(), u.getFullName(), u.getEmail(), u.getPhone(), u.getRole().name(), u.isActive()))
                .toList();
    }

    /** Deactivated users are refused at login and their existing tokens stop working (JwtAuthenticationFilter checks active). */
    @Transactional
    public AdminUser setActive(Long adminId, Long userId, boolean active) {
        if (adminId.equals(userId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "You cannot deactivate your own account");
        }
        User u = users.findById(userId).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
        u.setActive(active);
        return new AdminUser(u.getId(), u.getFullName(), u.getEmail(), u.getPhone(), u.getRole().name(), u.isActive());
    }

    private Listing pending(Long id) {
        Listing l = listings.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Listing not found"));
        if (l.status != Listing.Status.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "This listing was already " + l.status.name().toLowerCase());
        }
        return l;
    }

    private void stamp(Listing l, Long adminId) {
        l.verifiedBy = users.getReferenceById(adminId);
        l.verifiedAt = LocalDateTime.now();
        l.updatedAt = l.verifiedAt;
    }
}
