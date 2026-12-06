package com.homeseek.dto;

import com.homeseek.model.BookingRequest;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public final class BookingDtos {

    private BookingDtos() {}

    public record BookingInput(@NotNull Long roomId, @NotNull LocalDate moveInDate, @Size(max = 500) String message) {}

    /** Tenant contact fields are only filled for the listing's owner (booking requests, FR-039). */
    public record BookingView(Long id, BookingRequest.Status status, LocalDate moveInDate, String message,
            LocalDateTime createdAt, LocalDateTime respondedAt, Long roomId, String roomName, BigDecimal monthlyRate,
            Long listingId, String listingTitle, Long tenantId, String tenantName, String tenantEmail, String tenantPhone) {

        public static BookingView from(BookingRequest b, boolean forOwner) {
            var room = b.room;
            var user = b.tenant;
            return new BookingView(b.id, b.status, b.moveInDate, b.message, b.createdAt, b.respondedAt, room.id,
                    room.roomName, room.monthlyRate, room.listing.id, room.listing.title, user.getId(), user.getFullName(),
                    forOwner ? user.getEmail() : null, forOwner ? user.getPhone() : null);
        }
    }
}
