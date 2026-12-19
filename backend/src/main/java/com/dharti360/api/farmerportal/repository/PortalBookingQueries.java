package com.dharti360.api.farmerportal.repository;

import com.dharti360.api.tempdata.model.TempBooking;
import org.springframework.data.repository.Repository;
import java.time.LocalDate;
import java.util.List;

/** Read-only queries on temp_bookings that the portal needs (the table belongs to tempdata). */
public interface PortalBookingQueries extends Repository<TempBooking, Long> {
    List<TempBooking> findByFarmerIdOrderByDayDesc(String farmerId);
    List<TempBooking> findByDay(LocalDate day);
    List<TempBooking> findByDayBetween(LocalDate from, LocalDate to);
}
