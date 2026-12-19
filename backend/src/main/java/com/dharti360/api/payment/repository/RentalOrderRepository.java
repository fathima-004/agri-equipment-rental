package com.dharti360.api.payment.repository;

import com.dharti360.api.payment.model.RentalOrder;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.*;

public interface RentalOrderRepository extends JpaRepository<RentalOrder, Long> {
    List<RentalOrder> findByGroupBookingIdOrderById(Long groupBookingId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from RentalOrder o where o.id = :id")
    Optional<RentalOrder> lock(@Param("id") Long id);
    List<RentalOrder> findByStatusAndHoldExpiresAtBefore(String status, Instant now);
    List<RentalOrder> findByFarmerIdOrderByCreatedAtDesc(String farmerId);
    List<RentalOrder> findByFarmerIdAndStatus(String farmerId, String status);
    Optional<RentalOrder> findFirstByBookingIdOrderByIdDesc(Long bookingId);
    List<RentalOrder> findByBookingIdIn(Collection<Long> bookingIds);
}
