package com.homeseek.service;

import com.homeseek.dto.BookingDtos.*;
import com.homeseek.exception.ApiException;
import com.homeseek.model.*;
import com.homeseek.repository.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Booking requests (FR-037 to FR-042). Approval locks the room row (SELECT ... FOR UPDATE) before it checks and takes
 * a slot, so two owners' clicks or a double click can never give away the same last slot (FR-040, NFR-028).
 */
@Service
public class BookingService {

    @PersistenceContext
    private EntityManager em;

    private final BookingRepository bookings;
    private final RoomRepository rooms;
    private final UserRepository users;
    private final NotificationService notifications;

    public BookingService(BookingRepository bookings, RoomRepository rooms, UserRepository users,
            NotificationService notifications) {
        this.bookings = bookings;
        this.rooms = rooms;
        this.users = users;
        this.notifications = notifications;
    }

    @Transactional
    public BookingView create(Long tenantId, BookingInput in) {
        Room room = rooms.findById(in.roomId()).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Room not found"));
        Listing listing = room.listing;
        if (listing.status != Listing.Status.APPROVED) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Room not found");
        }
        if (!room.isOpen()) {
            throw new ApiException(HttpStatus.CONFLICT, "This room is no longer available");
        }
        if (in.moveInDate().isBefore(LocalDate.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The move-in date cannot be in the past");
        }
        if (in.moveInDate().isAfter(LocalDate.now().plusMonths(12))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The move-in date must be within the next 12 months");
        }
        if (bookings.existsByTenantIdAndRoomIdAndStatus(tenantId, room.id, BookingRequest.Status.PENDING)) {
            throw new ApiException(HttpStatus.CONFLICT, "You already have a pending request for this room");
        }
        User tenant = users.getReferenceById(tenantId);
        BookingRequest b = new BookingRequest();
        b.tenant = tenant;
        b.room = room;
        b.moveInDate = in.moveInDate();
        b.message = in.message() == null || in.message().isBlank() ? null : in.message().trim();
        b.createdAt = LocalDateTime.now();
        bookings.save(b);
        notifications.notify(listing.owner, "BOOKING_REQUEST",
                tenant.getFullName() + " requested " + room.roomName + " at " + listing.title + " from " + b.moveInDate + ".");
        return BookingView.from(b, false);
    }

    @Transactional(readOnly = true)
    public List<BookingView> forTenant(Long tenantId) {
        return bookings.findByTenantIdOrderByCreatedAtDescIdDesc(tenantId).stream().map(b -> BookingView.from(b, false)).toList();
    }

    @Transactional(readOnly = true)
    public List<BookingView> forOwner(Long ownerId) {
        return bookings.findForOwner(ownerId).stream().map(b -> BookingView.from(b, true)).toList();
    }

    @Transactional
    public BookingView cancel(Long tenantId, Long id) {
        BookingRequest b = bookings.findById(id).filter(x -> x.tenant.getId().equals(tenantId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking request not found"));
        requirePending(b);
        b.status = BookingRequest.Status.CANCELLED;
        b.respondedAt = LocalDateTime.now();
        notifications.notify(b.room.listing.owner, "BOOKING_CANCELLED",
                b.tenant.getFullName() + " cancelled the request for " + b.room.roomName + " at " + b.room.listing.title + ".");
        return BookingView.from(b, false);
    }

    @Transactional
    public BookingView approve(Long ownerId, Long id) {
        BookingRequest b = ownedBooking(ownerId, id);
        // Lock first, then re-read: both rows were loaded before the lock, so they may be stale if a concurrent approval just committed.
        Room room = b.room;
        em.refresh(room, LockModeType.PESSIMISTIC_WRITE);
        em.refresh(b);
        requirePending(b);
        if (!room.isOpen()) {
            throw new ApiException(HttpStatus.CONFLICT, "This room has no free slot left, so the request cannot be approved");
        }
        room.slotsAvailable--;
        if (room.slotsAvailable == 0) {
            room.availabilityStatus = Room.Availability.RESERVED;          // FR-040
        }
        room.statusUpdatedAt = LocalDateTime.now();
        b.status = BookingRequest.Status.APPROVED;
        b.respondedAt = LocalDateTime.now();
        notifications.notify(b.tenant, "BOOKING_APPROVED",
                "Your request for " + room.roomName + " at " + room.listing.title + " was approved. Move-in: " + b.moveInDate + ".");
        return BookingView.from(b, true);
    }

    @Transactional
    public BookingView decline(Long ownerId, Long id) {
        BookingRequest b = ownedBooking(ownerId, id);
        requirePending(b);
        b.status = BookingRequest.Status.DECLINED;
        b.respondedAt = LocalDateTime.now();
        notifications.notify(b.tenant, "BOOKING_DECLINED",
                "Your request for " + b.room.roomName + " at " + b.room.listing.title + " was declined.");
        return BookingView.from(b, true);
    }

    private BookingRequest ownedBooking(Long ownerId, Long id) {
        return bookings.findById(id).filter(x -> x.room.listing.owner.getId().equals(ownerId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking request not found"));
    }

    private static void requirePending(BookingRequest b) {
        if (b.status != BookingRequest.Status.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "This request was already " + b.status.name().toLowerCase());
        }
    }
}
