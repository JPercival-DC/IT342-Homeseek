package com.homeseek.service;

import com.homeseek.dto.DashboardResponse;
import com.homeseek.exception.ApiException;
import com.homeseek.model.Role;
import com.homeseek.model.User;
import com.homeseek.model.BookingRequest;
import com.homeseek.model.Listing;
import com.homeseek.repository.BookingRepository;
import com.homeseek.repository.FavoriteRepository;
import com.homeseek.repository.ListingRepository;
import com.homeseek.repository.UserRepository;
import com.homeseek.security.AuthUser;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Builds the role dashboards. The module lists mirror the SRS features each role will get in later increments;
 * the summary numbers are live counts per role.
 */
@Service
public class DashboardService {

    private static final Map<Role, List<String>> MODULES = Map.of(
            Role.TENANT, List.of("Search and Filter Listings", "Saved Favorites", "Messages", "Booking Requests", "Notifications"),
            Role.OWNER, List.of("My Listings", "Rooms and Availability", "Messages", "Booking Requests", "Notifications"),
            Role.ADMIN, List.of("Verification Queue", "User Management"));

    private final UserRepository users;
    private final ListingRepository listings;
    private final BookingRepository bookings;
    private final FavoriteRepository favorites;

    public DashboardService(UserRepository users, ListingRepository listings, BookingRepository bookings,
            FavoriteRepository favorites) {
        this.users = users;
        this.listings = listings;
        this.bookings = bookings;
        this.favorites = favorites;
    }

    @Transactional(readOnly = true)
    public DashboardResponse forCaller(AuthUser caller) {
        User user = users.findById(caller.id())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Authentication required"));
        Map<String, Long> stats = new LinkedHashMap<>();
        if (user.getRole() == Role.OWNER) {
            stats.put("myListings", listings.countByOwnerId(user.getId()));
            stats.put("approvedListings", listings.countByOwnerIdAndStatus(user.getId(), Listing.Status.APPROVED));
            stats.put("pendingListings", listings.countByOwnerIdAndStatus(user.getId(), Listing.Status.PENDING));
            stats.put("pendingBookings", bookings.countForOwner(user.getId(), BookingRequest.Status.PENDING));
        } else if (user.getRole() == Role.TENANT) {
            stats.put("favorites", favorites.countByTenantId(user.getId()));
            stats.put("pendingBookings", bookings.countByTenantIdAndStatus(user.getId(), BookingRequest.Status.PENDING));
            stats.put("approvedBookings", bookings.countByTenantIdAndStatus(user.getId(), BookingRequest.Status.APPROVED));
        } else {
            stats.put("totalUsers", users.count());
            stats.put("tenants", users.countByRole(Role.TENANT));
            stats.put("owners", users.countByRole(Role.OWNER));
            stats.put("admins", users.countByRole(Role.ADMIN));
            stats.put("activeUsers", users.countByActive(true));
            stats.put("pendingListings", listings.countByStatus(Listing.Status.PENDING));
            stats.put("approvedListings", listings.countByStatus(Listing.Status.APPROVED));
        }
        return new DashboardResponse(user.getRole(), "Welcome, " + user.getFullName(), MODULES.get(user.getRole()), stats);
    }
}
