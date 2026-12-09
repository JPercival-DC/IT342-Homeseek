package com.homeseek.dto;

import com.homeseek.model.Amenity;
import com.homeseek.model.Listing;
import com.homeseek.model.ListingPhoto;
import com.homeseek.model.Room;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/** Request and response shapes of the listing module (owner CRUD, public search, admin review). */
public final class ListingDtos {

    private ListingDtos() {}

    public record RoomInput(
            @NotBlank @Size(max = 100) String roomName,
            @NotNull Room.Type roomType,
            @Min(1) @Max(50) int capacity,
            @Min(0) @Max(50) int slotsAvailable,
            @NotNull @DecimalMin("0.01") @DecimalMax("1000000") BigDecimal monthlyRate) {}

    /** Create and update use the same fields. On update, rooms are managed through the room endpoints instead. */
    public record ListingInput(
            @NotBlank @Size(max = 150) String title,
            @NotBlank @Size(max = 4000) String description,
            @NotBlank @Size(max = 255) String address,
            @NotBlank @Size(max = 100) String barangay,
            @Size(max = 2000) String houseRules,
            @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
            @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
            @Size(max = 50) Set<Long> amenityIds,
            @Valid @Size(max = 30) List<RoomInput> rooms) {}

    public record RoomStatusInput(Room.Availability availabilityStatus, @Min(0) @Max(50) Integer slotsAvailable) {}

    public record RejectInput(@NotBlank @Size(min = 10, max = 1000, message = "The reason must be at least 10 characters") String reason) {}

    public record AmenityView(Long id, String name) {
        public static AmenityView from(Amenity a) { return new AmenityView(a.id, a.name); }
    }

    public record RoomView(Long id, String roomName, Room.Type roomType, int capacity, int slotsAvailable,
            BigDecimal monthlyRate, Room.Availability availabilityStatus, boolean open, LocalDateTime statusUpdatedAt) {
        public static RoomView from(Room r) {
            return new RoomView(r.id, r.roomName, r.roomType, r.capacity, r.slotsAvailable, r.monthlyRate,
                    r.availabilityStatus, r.isOpen(), r.statusUpdatedAt);
        }
    }

    public record PhotoView(Long id, String url, boolean cover) {
        public static PhotoView from(ListingPhoto p) { return new PhotoView(p.id, p.imageUrl, p.cover); }
    }

    public record ListingView(Long id, String title, String description, String address, String barangay,
            BigDecimal latitude, BigDecimal longitude, String houseRules, Listing.Status status, String rejectionReason,
            BigDecimal lowestRate, boolean available, Long ownerId, String ownerName, String coverUrl,
            List<AmenityView> amenities, List<RoomView> rooms, List<PhotoView> photos, LocalDateTime createdAt) {

        public static ListingView from(Listing l) {
            List<PhotoView> photos = l.photos.stream().map(PhotoView::from).toList();
            String cover = photos.stream().filter(PhotoView::cover).findFirst()
                    .or(() -> photos.stream().findFirst()).map(PhotoView::url).orElse(null);
            return new ListingView(l.id, l.title, l.description, l.address, l.barangay, l.latitude, l.longitude,
                    l.houseRules, l.status, l.rejectionReason, l.lowestRate, l.isAvailable(), l.owner.getId(),
                    l.owner.getFullName(), cover,
                    l.amenities.stream().map(AmenityView::from).sorted(java.util.Comparator.comparing(AmenityView::name)).toList(),
                    l.rooms.stream().map(RoomView::from).toList(), photos, l.createdAt);
        }
    }
}
