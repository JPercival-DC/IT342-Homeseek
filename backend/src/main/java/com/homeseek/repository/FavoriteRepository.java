package com.homeseek.repository;

import com.homeseek.model.Favorite;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FavoriteRepository extends JpaRepository<Favorite, Long> {

    Optional<Favorite> findByTenantIdAndListingId(Long tenantId, Long listingId);

    List<Favorite> findByTenantIdOrderByCreatedAtDesc(Long tenantId);

    List<Favorite> findByListingId(Long listingId);

    long countByTenantId(Long tenantId);
}
