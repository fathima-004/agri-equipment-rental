package com.dharti360.api.farmerportal.repository;

import com.dharti360.api.staff.model.Rental;
import org.springframework.data.repository.Repository;
import java.util.Collection;
import java.util.List;

/** Read-only queries on staff_rentals that the portal needs (the table belongs to staff). */
public interface PortalRentalQueries extends Repository<Rental, Long> {
    List<Rental> findByBookingIdIn(Collection<Long> bookingIds);
    List<Rental> findByStatus(String status);
}
