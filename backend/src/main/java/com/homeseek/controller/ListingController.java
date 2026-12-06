package com.homeseek.controller;

import com.homeseek.dto.ListingDtos.*;
import com.homeseek.exception.ApiException;
import com.homeseek.model.Room;
import com.homeseek.security.AuthUser;
import com.homeseek.service.ListingService;
import com.homeseek.service.PhotoStorage;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.util.List;
import org.springframework.core.io.FileSystemResource;
import org.springframework.data.domain.Page;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** Public listing endpoints (no login) and the owner's own listing management (OWNER role only, see SecurityConfig). */
@RestController
public class ListingController {

    private final ListingService service;
    private final PhotoStorage storage;

    public ListingController(ListingService service, PhotoStorage storage) {
        this.service = service;
        this.storage = storage;
    }

    // ----- public -----

    @GetMapping("/api/listings")
    public Page<ListingView> search(@RequestParam(required = false) String q, @RequestParam(required = false) String barangay,
            @RequestParam(required = false) BigDecimal minPrice, @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) Room.Type roomType, @RequestParam(required = false) List<Long> amenities,
            @RequestParam(required = false) Boolean availableOnly, @RequestParam(required = false) String sort,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "12") int size) {
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The minimum price cannot be higher than the maximum");
        }
        return service.search(new ListingService.SearchParams(q, barangay, minPrice, maxPrice, roomType, amenities,
                availableOnly, sort, page, size));
    }

    @GetMapping("/api/listings/{id}")
    public ListingView one(@PathVariable Long id) {
        return service.publicOne(id);
    }

    @GetMapping("/api/amenities")
    public List<AmenityView> amenities() {
        return service.amenityList();
    }

    @GetMapping("/api/photos/{name}")
    public ResponseEntity<FileSystemResource> photo(@PathVariable String name) throws java.io.IOException {
        var path = storage.path(name).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Photo not found"));
        MediaType type = name.endsWith(".png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok().contentType(type).cacheControl(CacheControl.maxAge(java.time.Duration.ofDays(30)).cachePublic())
                .contentLength(Files.size(path)).body(new FileSystemResource(path));
    }

    // ----- owner -----

    @GetMapping("/api/owner/listings")
    public List<ListingView> mine(@AuthenticationPrincipal AuthUser me) {
        return service.mine(me.id());
    }

    @GetMapping("/api/owner/listings/{id}")
    public ListingView mineOne(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return service.mineOne(me.id(), id);
    }

    @PostMapping("/api/owner/listings")
    @ResponseStatus(HttpStatus.CREATED)
    public ListingView create(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody ListingInput in) {
        return service.create(me.id(), in);
    }

    @PutMapping("/api/owner/listings/{id}")
    public ListingView update(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @Valid @RequestBody ListingInput in) {
        return service.update(me.id(), id, in);
    }

    @DeleteMapping("/api/owner/listings/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void archive(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        service.archive(me.id(), id);
    }

    @PostMapping("/api/owner/listings/{id}/rooms")
    @ResponseStatus(HttpStatus.CREATED)
    public ListingView addRoom(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @Valid @RequestBody RoomInput in) {
        return service.addRoom(me.id(), id, in);
    }

    @PutMapping("/api/owner/listings/{id}/rooms/{roomId}")
    public ListingView updateRoom(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @PathVariable Long roomId,
            @Valid @RequestBody RoomInput in) {
        return service.updateRoom(me.id(), id, roomId, in);
    }

    @PatchMapping("/api/owner/listings/{id}/rooms/{roomId}")
    public ListingView roomStatus(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @PathVariable Long roomId,
            @Valid @RequestBody RoomStatusInput in) {
        return service.setRoomStatus(me.id(), id, roomId, in);
    }

    @DeleteMapping("/api/owner/listings/{id}/rooms/{roomId}")
    public ListingView deleteRoom(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @PathVariable Long roomId) {
        return service.deleteRoom(me.id(), id, roomId);
    }

    @PostMapping(value = "/api/owner/listings/{id}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ListingView addPhotos(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
            @RequestParam("files") List<MultipartFile> files) {
        return service.addPhotos(me.id(), id, files);
    }

    @PatchMapping("/api/owner/listings/{id}/photos/{photoId}/cover")
    public ListingView cover(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @PathVariable Long photoId) {
        return service.setCover(me.id(), id, photoId);
    }

    @DeleteMapping("/api/owner/listings/{id}/photos/{photoId}")
    public ListingView deletePhoto(@AuthenticationPrincipal AuthUser me, @PathVariable Long id, @PathVariable Long photoId) {
        return service.deletePhoto(me.id(), id, photoId);
    }
}
