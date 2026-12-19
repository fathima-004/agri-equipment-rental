package com.dharti360.api.call.data;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Booking and farmer lookup contract used by the telephone intake service. */
public interface FarmData {
    record Farmer(String id, String name, String nameHi, String phone) {}
    /** One rental: the unit is held every day from day to lastDay (the same day for a one-day rental). */
    record Booking(long number, String machineType, String unit, LocalDate day, LocalDate lastDay, String status) {}

    List<String> machineTypes();
    Optional<Farmer> farmerById(String id);
    Optional<Booking> lastBooking(String farmerId);
    /** True if one unit of this type is free on every day from..to. */
    boolean isFree(String machineType, LocalDate from, LocalDate to);
    /** The earliest start in [windowFrom, windowTo] where one unit is free for the given number of days in a row. */
    Optional<LocalDate> earliestFree(String machineType, LocalDate windowFrom, LocalDate windowTo, int days);
    /** Books one unit for every day from..to, all or nothing. Empty if no single unit is free for the whole range. */
    Optional<Booking> book(String farmerId, String machineType, LocalDate from, LocalDate to, String source);
}
