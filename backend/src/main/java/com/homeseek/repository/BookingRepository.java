package com.homeseek.repository;

import com.homeseek.model.BookingRequest;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRepository extends JpaRepository<BookingRequest, Long> {

    List<BookingRequest> findByTenantIdOrderByCreatedAtDescIdDesc(Long tenantId);

    boolean existsByTenantIdAndRoomIdAndStatus(Long tenantId, Long roomId, BookingRequest.Status status);

    long countByTenantIdAndStatus(Long tenantId, BookingRequest.Status status);

    @Query("select b from BookingRequest b where b.room.listing.owner.id = :ownerId order by b.createdAt desc, b.id desc")
    List<BookingRequest> findForOwner(@Param("ownerId") Long ownerId);

    @Query("select count(b) from BookingRequest b where b.room.listing.owner.id = :ownerId and b.status = :status")
    long countForOwner(@Param("ownerId") Long ownerId, @Param("status") BookingRequest.Status status);
}
