package com.homeseek.controller;

import com.homeseek.dto.ListingDtos.ListingView;
import com.homeseek.dto.ListingDtos.RejectInput;
import com.homeseek.model.Listing;
import com.homeseek.security.AuthUser;
import com.homeseek.service.AdminService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Listing verification queue and user management. /api/admin/** is ADMIN-only in SecurityConfig. */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService admin;

    public AdminController(AdminService admin) {
        this.admin = admin;
    }

    @GetMapping("/listings")
    public List<ListingView> listings(@RequestParam(required = false) Listing.Status status) {
        return admin.listings(status).stream().limit(200).toList();    }

    @PatchMapping("/listings/{id}/approve")
    public ListingView approve(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return admin.approve(me.id(), id);
    }

    @PatchMapping("/listings/{id}/reject")
    public ListingView reject(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @Valid @RequestBody RejectInput in) {
        return admin.reject(me.id(), id, in.reason());
    }

    @GetMapping("/users")
    public List<AdminService.AdminUser> users(@RequestParam(required = false) String q) {
        return admin.users(q);
    }

    @PatchMapping("/users/{id}/active")
    public AdminService.AdminUser setActive(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
            @Valid @RequestBody ActiveInput body) {
        return admin.setActive(me.id(), id, body.active());
    }

    /** A missing "active" used to deactivate the account silently; now it is a 400. */
    public record ActiveInput(@jakarta.validation.constraints.NotNull(message = "active is required") Boolean active) {}
}
