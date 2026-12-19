package com.dharti360.api.staff.repository;

import com.dharti360.api.staff.model.Rental;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface RentalRepository extends JpaRepository<Rental, Long> {
    List<Rental> findByStatus(String status);
    boolean existsByMachineIdAndStatus(String machineId, String status);
    boolean existsByBookingId(Long bookingId);
}
