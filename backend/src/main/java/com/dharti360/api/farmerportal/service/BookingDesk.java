package com.dharti360.api.farmerportal.service;

import com.dharti360.api.farmerportal.model.PortalBooking;
import com.dharti360.api.farmerportal.repository.*;
import com.dharti360.api.tempdata.model.*;
import com.dharti360.api.tempdata.repository.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Books one unit of a machine type for one day without ever overbooking.
 *
 * Two guards:
 * 1. A mutex per (type, day). Check-free-unit-then-insert runs while holding it, and each insert commits before
 *    the lock is released, so two app bookings for the same type and day can never pick the same unit.
 * 2. The database's unique (machine_id, booking_day). Bookings that do not take this lock (the phone agent, or a
 *    second server) are still stopped there; the losing insert rolls back and we try the next free unit.
 */
@Component
public class BookingDesk {
    private static final long WAIT_SECONDS = 5;
    private final Map<String, ReentrantLock> locks = new ConcurrentHashMap<>();
    private final Availability availability;
    private final TempBookingRepository bookings;
    private final PortalBookingQueries bookingQueries;
    private final TempMachineRepository machines;
    private final PortalBookingRepository portalBookings;
    private final TransactionTemplate tx;

    public BookingDesk(Availability availability, TempBookingRepository bookings, PortalBookingQueries bookingQueries,
                       TempMachineRepository machines, PortalBookingRepository portalBookings,
                       PlatformTransactionManager transactions) {
        this.availability = availability; this.bookings = bookings; this.bookingQueries = bookingQueries;
        this.machines = machines; this.portalBookings = portalBookings;
        this.tx = new TransactionTemplate(transactions);
    }

    public record Reservation(Long bookingId, String machineId) {}

    public Reservation reserve(String farmerId, String type, LocalDate day, String plan, long amountPaise) {
        ReentrantLock lock = locks.computeIfAbsent(type + "|" + day, key -> new ReentrantLock(true));
        try {
            if (!lock.tryLock(WAIT_SECONDS, TimeUnit.SECONDS)) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Many people are booking right now. Try again.");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Booking was interrupted. Try again.");
        }
        try {
            if (alreadyHas(farmerId, type, day)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "You already have a " + type.toLowerCase(Locale.ROOT) + " booked on " + day + ".");
            }
            for (String unit : availability.freeUnits(type, day)) {
                try {
                    return tx.execute(status -> {
                        TempBooking booking = bookings.saveAndFlush(new TempBooking(farmerId, unit, day, "BOOKED", "APP"));
                        portalBookings.saveAndFlush(new PortalBooking(booking.getId(), plan, amountPaise));
                        return new Reservation(booking.getId(), unit);
                    });
                } catch (DataIntegrityViolationException taken) {
                    // Booked outside this lock (phone line) a moment ago: that transaction rolled back, try the next unit.
                }
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No " + type.toLowerCase(Locale.ROOT) + " is free on " + day + ". Pick another day.");
        } finally {
            lock.unlock();
        }
    }

    private boolean alreadyHas(String farmerId, String type, LocalDate day) {
        return bookingQueries.findByDay(day).stream()
                .filter(b -> b.getFarmerId().equals(farmerId) && !"CANCELLED".equals(b.getStatus()))
                .anyMatch(b -> machines.findById(b.getMachineId()).map(TempMachine::getType).orElse("").equals(type));
    }
}
