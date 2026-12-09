package com.homeseek.service;

import com.homeseek.dto.ListingDtos.*;
import com.homeseek.exception.ApiException;
import com.homeseek.model.*;
import com.homeseek.repository.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Listings for all three roles. Owners create and manage their own (FR-011 to FR-018, FR-028), the public
 * searches approved ones (FR-019 to FR-024, FR-029, FR-030) and admins approve or reject (FR-045 to FR-048, in AdminService).
 * Every owner method loads the listing through {@link #owned}, so one ownership check covers all of them.
 * ponytail: the list pages build the view per listing (a few extra queries each, page size capped at 50);
 * upgrade path is a fetch-join or a dedicated summary query if the catalogue grows large.
 */
@Service
public class ListingService {

    public static final int MAX_PHOTOS = 10;

    @PersistenceContext
    private EntityManager em;

    private final ListingRepository listings;
    private final RoomRepository rooms;
    private final AmenityRepository amenities;
    private final UserRepository users;
    private final PhotoStorage storage;
    private final FavoriteRepository favorites;
    private final NotificationService notifications;
    private final GeocodingService geocoder;

    public ListingService(ListingRepository listings, RoomRepository rooms, AmenityRepository amenities, UserRepository users,
            PhotoStorage storage, GeocodingService geocoder, FavoriteRepository favorites, NotificationService notifications) {
        this.listings = listings;
        this.rooms = rooms;
        this.amenities = amenities;
        this.users = users;
        this.storage = storage;
        this.geocoder = geocoder;
        this.favorites = favorites;
        this.notifications = notifications;
    }

    // ---------- owner ----------

    @Transactional
    public ListingView create(Long ownerId, ListingInput in) {
        if (in.rooms() == null || in.rooms().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Add at least one room");
        }
        Listing l = new Listing();
        l.owner = users.getReferenceById(ownerId);
        l.createdAt = LocalDateTime.now();
        apply(l, in);
        for (RoomInput r : in.rooms()) {
            l.rooms.add(newRoom(l, r));
        }
        l.refreshLowestRate();
        return view(listings.save(l));
    }

    @Transactional
    public ListingView update(Long ownerId, Long id, ListingInput in) {
        Listing l = owned(ownerId, id);
        boolean addressChanged = !l.address.equals(in.address()) || !l.barangay.equals(in.barangay());
        apply(l, in);
        if (addressChanged && in.latitude() == null && l.latitude != null) {   // if there were no coordinates, apply() already geocoded the new address
            l.latitude = null;
            l.longitude = null;
            locate(l);
        }
        if (l.status == Listing.Status.REJECTED) {          // an edited rejected listing goes back for review
            l.status = Listing.Status.PENDING;
            l.rejectionReason = null;
        }
        return view(l);
    }

    @Transactional(readOnly = true)
    public List<ListingView> mine(Long ownerId) {
        return listings.findByOwnerIdOrderByCreatedAtDesc(ownerId).stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public ListingView mineOne(Long ownerId, Long id) {
        return view(owned(ownerId, id));
    }

    /** Archives instead of deleting so booking history keeps its references (FR-015). */
    @Transactional
    public void archive(Long ownerId, Long id) {
        Listing l = owned(ownerId, id);
        l.status = Listing.Status.ARCHIVED;
        l.updatedAt = LocalDateTime.now();
    }

    @Transactional
    public ListingView addRoom(Long ownerId, Long id, RoomInput in) {
        Listing l = owned(ownerId, id);
        l.rooms.add(newRoom(l, in));
        l.refreshLowestRate();
        touch(l);
        return view(l);
    }

    @Transactional
    public ListingView updateRoom(Long ownerId, Long id, Long roomId, RoomInput in) {
        Listing l = owned(ownerId, id);
        Room r = room(l, roomId);
        em.refresh(r, LockModeType.PESSIMISTIC_WRITE);    // an owner edit must not overwrite a slot an approval just took
        boolean wasAvailable = l.isAvailable();
        checkRoom(in);
        r.roomName = in.roomName().trim();
        r.roomType = in.roomType();
        r.capacity = in.capacity();
        r.slotsAvailable = in.slotsAvailable();
        r.monthlyRate = in.monthlyRate();
        r.availabilityStatus = r.slotsAvailable == 0 ? Room.Availability.OCCUPIED
                : r.availabilityStatus == Room.Availability.OCCUPIED ? Room.Availability.AVAILABLE : r.availabilityStatus;
        r.statusUpdatedAt = LocalDateTime.now();
        l.refreshLowestRate();
        touch(l);
        alertIfReopened(l, wasAvailable);
        return view(l);
    }

    /** Owner sets availability and slot count (FR-028, FR-031). The row is locked so it cannot race an approval. */
    @Transactional
    public ListingView setRoomStatus(Long ownerId, Long id, Long roomId, RoomStatusInput in) {
        Listing l = owned(ownerId, id);
        Room r = room(l, roomId);
        em.refresh(r, LockModeType.PESSIMISTIC_WRITE);    // the entity is already loaded, so lock AND re-read it
        boolean wasAvailable = l.isAvailable();
        if (in.slotsAvailable() != null) {
            if (in.slotsAvailable() > r.capacity) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Slots available cannot exceed the room capacity");
            }
            r.slotsAvailable = in.slotsAvailable();
        }
        if (in.availabilityStatus() != null) {
            r.availabilityStatus = in.availabilityStatus();
        }
        if (r.slotsAvailable == 0 && r.availabilityStatus == Room.Availability.AVAILABLE) {
            r.availabilityStatus = Room.Availability.OCCUPIED;
        }
        r.statusUpdatedAt = LocalDateTime.now();
        touch(l);
        alertIfReopened(l, wasAvailable);
        return view(l);
    }

    /** FR-031: tell every tenant who saved the listing when it goes from Full to Available. */
    private void alertIfReopened(Listing l, boolean wasAvailable) {
        if (!wasAvailable && l.isAvailable() && l.status == Listing.Status.APPROVED) {
            favorites.findByListingId(l.id).forEach(f -> notifications.notify(f.tenant, "AVAILABILITY",
                    "Good news: \"" + l.title + "\" has a room available again."));
        }
    }

    @Transactional
    public ListingView deleteRoom(Long ownerId, Long id, Long roomId) {
        Listing l = owned(ownerId, id);
        Room r = room(l, roomId);
        if (l.rooms.size() == 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "A listing needs at least one room");
        }
        l.rooms.remove(r);
        l.refreshLowestRate();
        try {
            listings.flush();
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT, "This room has booking requests, so it cannot be deleted. Mark it occupied instead.");
        }
        return view(l);
    }

    @Transactional
    public ListingView addPhotos(Long ownerId, Long id, List<MultipartFile> files) {
        Listing l = owned(ownerId, id);
        if (files == null || files.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose at least one photo");
        }
        if (l.photos.size() + files.size() > MAX_PHOTOS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "A listing can have at most " + MAX_PHOTOS + " photos");
        }
        List<String> saved = new ArrayList<>();
        try {
            for (MultipartFile f : files) {
                PhotoStorage.Stored s = storage.store(f);
                saved.add(s.publicId());
                ListingPhoto p = new ListingPhoto();
                p.listing = l;
                p.publicId = s.publicId();
                p.imageUrl = s.url();
                p.uploadedAt = LocalDateTime.now();
                p.cover = l.photos.isEmpty();
                l.photos.add(p);
            }
        } catch (RuntimeException e) {                       // roll back the files of this request too
            saved.forEach(storage::delete);
            throw e;
        }
        touch(l);
        return view(l);
    }

    @Transactional
    public ListingView setCover(Long ownerId, Long id, Long photoId) {
        Listing l = owned(ownerId, id);
        ListingPhoto target = l.photos.stream().filter(p -> p.id.equals(photoId)).findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Photo not found"));
        l.photos.forEach(p -> p.cover = p == target);
        return view(l);
    }

    @Transactional
    public ListingView deletePhoto(Long ownerId, Long id, Long photoId) {
        Listing l = owned(ownerId, id);
        ListingPhoto target = l.photos.stream().filter(p -> p.id.equals(photoId)).findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Photo not found"));
        l.photos.remove(target);
        if (target.cover && !l.photos.isEmpty()) {
            l.photos.get(0).cover = true;
        }
        String file = target.publicId;
        // delete the file only after the DB commit, so a rollback never leaves a listing pointing at a missing image
        org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                new org.springframework.transaction.support.TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        storage.delete(file);
                    }
                });
        return view(l);
    }

    // ---------- public ----------

    public List<AmenityView> amenityList() {
        return amenities.findAllByOrderByNameAsc().stream().map(AmenityView::from).toList();
    }

    public record SearchParams(String q, String barangay, BigDecimal minPrice, BigDecimal maxPrice, Room.Type roomType,
            List<Long> amenityIds, Boolean availableOnly, String sort, int page, int size) {}

    /** Approved listings only. Filters combine with AND (FR-019 to FR-023, FR-030); amenity filters require every chosen amenity. */
    @Transactional(readOnly = true)
    public Page<ListingView> search(SearchParams p) {
        Specification<Listing> spec = (root, query, cb) -> {
            List<Predicate> and = new ArrayList<>();
            and.add(cb.equal(root.get("status"), Listing.Status.APPROVED));
            and.add(cb.isTrue(root.get("owner").get("active")));        // FR-021, FR-048
            if (p.q() != null && !p.q().isBlank()) {
                // wildcards and the escape character are stripped so the text is matched literally
                String like = "%" + p.q().trim().toLowerCase().replaceAll("[%_\\\\]", "") + "%";
                and.add(cb.or(cb.like(cb.lower(root.get("title")), like), cb.like(cb.lower(root.get("address")), like),
                        cb.like(cb.lower(root.get("barangay")), like)));
            }
            if (p.barangay() != null && !p.barangay().isBlank()) {
                and.add(cb.equal(cb.lower(root.get("barangay")), p.barangay().trim().toLowerCase()));
            }
            if (p.minPrice() != null || p.maxPrice() != null || p.roomType() != null || Boolean.TRUE.equals(p.availableOnly())) {
                var sub = query.subquery(Long.class);
                var r = sub.from(Room.class);
                List<Predicate> rp = new ArrayList<>();
                rp.add(cb.equal(r.get("listing"), root));
                if (p.minPrice() != null) rp.add(cb.ge(r.<BigDecimal>get("monthlyRate"), p.minPrice()));
                if (p.maxPrice() != null) rp.add(cb.le(r.<BigDecimal>get("monthlyRate"), p.maxPrice()));
                if (p.roomType() != null) rp.add(cb.equal(r.get("roomType"), p.roomType()));
                if (Boolean.TRUE.equals(p.availableOnly())) {
                    rp.add(cb.equal(r.get("availabilityStatus"), Room.Availability.AVAILABLE));
                    rp.add(cb.greaterThan(r.<Integer>get("slotsAvailable"), 0));
                }
                sub.select(r.get("id")).where(rp.toArray(new Predicate[0]));
                and.add(cb.exists(sub));
            }
            if (p.amenityIds() != null) {
                for (Long amenityId : new HashSet<>(p.amenityIds())) {
                    var sub = query.subquery(Long.class);
                    var a = sub.from(Listing.class);
                    var j = a.join("amenities");
                    sub.select(a.get("id")).where(cb.equal(a.get("id"), root.get("id")), cb.equal(j.get("id"), amenityId));
                    and.add(cb.exists(sub));
                }
            }
            return cb.and(and.toArray(new Predicate[0]));
        };
        Sort sort = switch (p.sort() == null ? "" : p.sort()) {
            case "price_asc" -> Sort.by(Sort.Order.asc("lowestRate"), Sort.Order.desc("id"));
            case "price_desc" -> Sort.by(Sort.Order.desc("lowestRate"), Sort.Order.desc("id"));
            default -> Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
        };
        return listings.findAll(spec, PageRequest.of(Math.max(p.page(), 0), Math.min(Math.max(p.size(), 1), 50), sort))
                .map(this::view);
    }

    /** Public detail: approved listings only; anything else looks like it does not exist (FR-021, FR-024, NFR-030). */
    @Transactional(readOnly = true)
    public ListingView publicOne(Long id) {
        return listings.findById(id).filter(l -> l.status == Listing.Status.APPROVED && l.owner.isActive()).map(this::view)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Listing not found"));
    }

    // ---------- shared ----------

    public Listing owned(Long ownerId, Long id) {
        Listing l = listings.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Listing not found"));
        if (!l.owner.getId().equals(ownerId)) {          // 404, not 403, so ids of other owners' listings are not revealed
            throw new ApiException(HttpStatus.NOT_FOUND, "Listing not found");
        }
        return l;
    }

    public ListingView view(Listing l) {
        return ListingView.from(l);
    }

    private void apply(Listing l, ListingInput in) {
        l.title = in.title().trim();
        l.description = in.description().trim();
        l.address = in.address().trim();
        l.barangay = in.barangay().trim();
        l.houseRules = in.houseRules() == null || in.houseRules().isBlank() ? null : in.houseRules().trim();
        l.updatedAt = LocalDateTime.now();
        if (in.amenityIds() != null) {
            List<Amenity> found = amenities.findAllById(in.amenityIds());
            if (found.size() != new HashSet<>(in.amenityIds()).size()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Unknown amenity selected");
            }
            l.amenities.clear();
            l.amenities.addAll(found);
        }
        if (in.latitude() != null && in.longitude() != null) {      // owner-chosen pin wins over the geocoder (FR-017)
            l.latitude = in.latitude();
            l.longitude = in.longitude();
        } else if (l.latitude == null) {
            locate(l);
        }
    }

    private void locate(Listing l) {
        Optional<GeocodingService.Point> pt = geocoder.locate(l.address, l.barangay);
        pt.ifPresent(x -> {
            l.latitude = x.latitude();
            l.longitude = x.longitude();
        });
    }

    private Room newRoom(Listing l, RoomInput in) {
        checkRoom(in);
        Room r = new Room();
        r.listing = l;
        r.roomName = in.roomName().trim();
        r.roomType = in.roomType();
        r.capacity = in.capacity();
        r.slotsAvailable = in.slotsAvailable();
        r.monthlyRate = in.monthlyRate();
        r.availabilityStatus = in.slotsAvailable() == 0 ? Room.Availability.OCCUPIED : Room.Availability.AVAILABLE;
        r.statusUpdatedAt = LocalDateTime.now();
        return r;
    }

    private static void checkRoom(RoomInput in) {
        if (in.slotsAvailable() > in.capacity()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Slots available cannot exceed the room capacity");
        }
    }

    private static Room room(Listing l, Long roomId) {
        return l.rooms.stream().filter(r -> r.id.equals(roomId)).findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Room not found"));
    }

    private static void touch(Listing l) {
        l.updatedAt = LocalDateTime.now();
    }
}
