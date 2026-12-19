package com.dharti360.api.tempdata.service;

import com.dharti360.api.call.data.FarmData;
import com.dharti360.api.tempdata.model.*;
import com.dharti360.api.tempdata.repository.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/** TEMPORARY implementation of FarmData on the temp_ tables. Replace with the real backend later. */
@Service
public class TemporaryFarmData implements FarmData {
    public static final List<String> TYPES = List.of("Tractor", "Seed drill", "Harvester", "Straw reaper");

    private final TempFarmerRepository farmers;
    private final TempMachineRepository machines;
    private final TempBookingRepository bookings;

    public TemporaryFarmData(TempFarmerRepository farmers, TempMachineRepository machines, TempBookingRepository bookings) {
        this.farmers = farmers;
        this.machines = machines;
        this.bookings = bookings;
    }

    @Override
    public List<String> machineTypes() { return TYPES; }

    @Override
    public Optional<Farmer> farmerById(String id) {
        return farmers.findById(id).map(f -> new Farmer(f.getId(), f.getName(), f.getNameHi(), f.getPhone()));
    }

    @Override
    public Optional<Booking> lastBooking(String farmerId) {
        return bookings.findFirstByFarmerIdOrderByCreatedAtDesc(farmerId).map(this::view);
    }

    private Booking view(TempBooking b) {
        String type = machines.findById(b.getMachineId()).map(TempMachine::getType).orElse("Machine");
        return new Booking(b.getId(), type, b.getMachineId(), b.getDay(), b.getStatus());
    }

    /** Units of this type that are free, per day, between from and to. */
    private Map<LocalDate, List<String>> freeUnits(String type, LocalDate from, LocalDate to) {
        List<String> units = machines.findByTypeOrderById(type).stream().map(TempMachine::getId).toList();
        Map<LocalDate, Set<String>> taken = bookings.findByDayBetweenAndStatusNot(from, to, "CANCELLED").stream()
                .collect(Collectors.groupingBy(TempBooking::getDay, Collectors.mapping(TempBooking::getMachineId, Collectors.toSet())));
        Map<LocalDate, List<String>> free = new TreeMap<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            Set<String> busy = taken.getOrDefault(d, Set.of());
            free.put(d, units.stream().filter(u -> !busy.contains(u)).toList());
        }
        return free;
    }

    @Override
    public boolean isFree(String machineType, LocalDate day) {
        return !freeUnits(machineType, day, day).get(day).isEmpty();
    }

    @Override
    public Optional<LocalDate> earliestFree(String machineType, LocalDate from, LocalDate to) {
        return freeUnits(machineType, from, to).entrySet().stream()
                .filter(e -> !e.getValue().isEmpty()).map(Map.Entry::getKey).findFirst();
    }

    @Override
    public Optional<Booking> book(String farmerId, String machineType, LocalDate day, String source) {
        for (String unit : freeUnits(machineType, day, day).get(day)) {
            try {
                return Optional.of(view(bookings.saveAndFlush(new TempBooking(farmerId, unit, day, "BOOKED", source))));
            } catch (DataIntegrityViolationException taken) {
                // Someone booked this unit a moment ago; try the next one.
            }
        }
        return Optional.empty();
    }
}
