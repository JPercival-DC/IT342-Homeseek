package com.homeseek.controller;

import com.homeseek.dto.BookingDtos.*;
import com.homeseek.security.AuthUser;
import com.homeseek.service.BookingService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Tenants request and cancel; owners approve or decline. Role split comes from the /api/tenant and /api/owner prefixes. */
@RestController
public class BookingController {

    private final BookingService service;

    public BookingController(BookingService service) {
        this.service = service;
    }

    @PostMapping("/api/tenant/bookings")
    @ResponseStatus(HttpStatus.CREATED)
    public BookingView create(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody BookingInput in) {
        return service.create(me.id(), in);
    }

    @GetMapping("/api/tenant/bookings")
    public List<BookingView> mine(@AuthenticationPrincipal AuthUser me) {
        return service.forTenant(me.id()).stream().limit(200).toList();
    }

    @PatchMapping("/api/tenant/bookings/{id}/cancel")
    public BookingView cancel(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return service.cancel(me.id(), id);
    }

    @GetMapping("/api/owner/bookings")
    public List<BookingView> forOwner(@AuthenticationPrincipal AuthUser me) {
        return service.forOwner(me.id()).stream().limit(200).toList();
    }

    @PatchMapping("/api/owner/bookings/{id}/approve")
    public BookingView approve(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return service.approve(me.id(), id);
    }

    @PatchMapping("/api/owner/bookings/{id}/decline")
    public BookingView decline(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return service.decline(me.id(), id);
    }
}
