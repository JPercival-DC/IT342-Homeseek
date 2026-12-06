package com.homeseek.repository;

import com.homeseek.model.Listing;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ListingRepository extends JpaRepository<Listing, Long>, JpaSpecificationExecutor<Listing> {

    List<Listing> findByOwnerIdOrderByCreatedAtDesc(Long ownerId);

    List<Listing> findByStatusOrderByCreatedAtAsc(Listing.Status status);

    long countByStatus(Listing.Status status);

    long countByOwnerId(Long ownerId);

    long countByOwnerIdAndStatus(Long ownerId, Listing.Status status);
}
