package com.homeseek.service;

import com.homeseek.dto.ListingDtos.ListingView;
import com.homeseek.exception.ApiException;
import com.homeseek.model.Favorite;
import com.homeseek.model.Listing;
import com.homeseek.repository.FavoriteRepository;
import com.homeseek.repository.ListingRepository;
import com.homeseek.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Saved listings (FR-043, FR-044). Adding twice is harmless; a saved listing that is no longer approved is still returned (with its status) so the page can show it as unavailable. */
@Service
public class FavoriteService {

    private final FavoriteRepository favorites;
    private final ListingRepository listings;
    private final UserRepository users;

    public FavoriteService(FavoriteRepository favorites, ListingRepository listings, UserRepository users) {
        this.favorites = favorites;
        this.listings = listings;
        this.users = users;
    }

    @Transactional
    public void add(Long tenantId, Long listingId) {
        Listing l = listings.findById(listingId).filter(x -> x.status == Listing.Status.APPROVED)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Listing not found"));
        if (favorites.findByTenantIdAndListingId(tenantId, listingId).isEmpty()) {
            Favorite f = new Favorite();
            f.tenant = users.getReferenceById(tenantId);
            f.listing = l;
            f.createdAt = LocalDateTime.now();
            favorites.save(f);
        }
    }

    @Transactional
    public void remove(Long tenantId, Long listingId) {
        favorites.findByTenantIdAndListingId(tenantId, listingId).ifPresent(favorites::delete);
    }

    @Transactional(readOnly = true)
    public List<ListingView> list(Long tenantId) {
        return favorites.findByTenantIdOrderByCreatedAtDesc(tenantId).stream().map(f -> f.listing)
                .map(ListingView::from).toList();
    }
}
