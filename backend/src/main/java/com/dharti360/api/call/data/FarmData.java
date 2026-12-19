package com.dharti360.api.call.data;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Booking and farmer lookup contract used by the telephone intake service. */
public interface FarmData {
    record Farmer(String id, String name, String nameHi, String phone) {}
    record Booking(long number, String machineType, String unit, LocalDate day, String status) {}

    List<String> machineTypes();
    Optional<Farmer> farmerById(String id);
    Optional<Booking> lastBooking(String farmerId);
    boolean isFree(String machineType, LocalDate day);
    Optional<LocalDate> earliestFree(String machineType, LocalDate from, LocalDate to);
    Optional<Booking> book(String farmerId, String machineType, LocalDate day, String source);
}
