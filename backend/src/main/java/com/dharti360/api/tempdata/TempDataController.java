package com.dharti360.api.tempdata;

import com.dharti360.api.tempdata.model.TempBooking;
import com.dharti360.api.tempdata.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;

/** TEMPORARY staff view of farmers, fleet and bookings, so phone bookings can be seen and updated. */
@RestController
@RequestMapping("/api/temp")
public class TempDataController {
    private static final Set<String> STATUSES = Set.of("BOOKED", "CONFIRMED", "ON_THE_WAY", "DONE", "CANCELLED");
    private final TempFarmerRepository farmers;
    private final TempMachineRepository machines;
    private final TempBookingRepository bookings;

    public TempDataController(TempFarmerRepository farmers, TempMachineRepository machines, TempBookingRepository bookings) {
        this.farmers = farmers;
        this.machines = machines;
        this.bookings = bookings;
    }

    @GetMapping("/farmers")
    public Object farmers() { return farmers.findAll(); }

    @GetMapping("/machines")
    public Object machines() { return machines.findAll(); }

    @GetMapping("/bookings")
    public List<TempBooking> bookings() { return bookings.findTop200ByOrderByDayAsc(); }

    public record StatusChange(String status) {}

    @PatchMapping("/bookings/{id}")
    public TempBooking update(@PathVariable Long id, @RequestBody StatusChange change) {
        if (change == null || !STATUSES.contains(change.status())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "status must be one of " + STATUSES);
        }
        TempBooking booking = bookings.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        booking.setStatus(change.status());
        return bookings.save(booking);
    }
}
