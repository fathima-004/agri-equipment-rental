package com.dharti360.api.tempdata.repository;

import com.dharti360.api.tempdata.model.TempBooking;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.*;

public interface TempBookingRepository extends JpaRepository<TempBooking, Long> {
    List<TempBooking> findByDayBetweenAndStatusNot(LocalDate from, LocalDate to, String status);
    Optional<TempBooking> findFirstByFarmerIdOrderByCreatedAtDesc(String farmerId);
    List<TempBooking> findTop200ByOrderByDayAsc();
}
