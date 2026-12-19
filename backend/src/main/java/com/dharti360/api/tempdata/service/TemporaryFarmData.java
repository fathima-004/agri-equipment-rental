package com.dharti360.api.tempdata.service;

import com.dharti360.api.call.data.FarmData;
import com.dharti360.api.tempdata.model.*;
import com.dharti360.api.tempdata.repository.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/** TEMPORARY implementation of FarmData on the temp_ tables. Replace with the real backend later. */
@Service
public class TemporaryFarmData implements FarmData {
    public static final List<String> TYPES = List.of("Tractor", "Seed drill", "Harvester", "Straw reaper", "Battery sprayer", "Water pump");

    private final TempFarmerRepository farmers;
    private final TempMachineRepository machines;
    private final TempBookingRepository bookings;
    private final TransactionTemplate tx;
    private final com.dharti360.api.operatorportal.service.DriverCapacity drivers;

    public TemporaryFarmData(TempFarmerRepository farmers, TempMachineRepository machines, TempBookingRepository bookings,
                             PlatformTransactionManager txManager, com.dharti360.api.operatorportal.service.DriverCapacity drivers) {
        this.drivers = drivers;
        this.farmers = farmers;
        this.machines = machines;
        this.bookings = bookings;
        this.tx = new TransactionTemplate(txManager);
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

    /** A booking row is one day; a phone rental is a run of days on the same unit, so report the whole run. */
    private Booking view(TempBooking b) {
        String type = machines.findById(b.getMachineId()).map(TempMachine::getType).orElse("Machine");
        Map<LocalDate, TempBooking> run = bookings.findByDayBetweenAndStatusNot(b.getDay().minusDays(MAX_DAYS), b.getDay().plusDays(MAX_DAYS), "CANCELLED")
                .stream().filter(o -> o.getMachineId().equals(b.getMachineId()) && Objects.equals(o.getFarmerId(), b.getFarmerId()))
                .collect(Collectors.toMap(TempBooking::getDay, o -> o, (x, y) -> x));
        LocalDate first = b.getDay();
        LocalDate last = b.getDay();
        while (run.containsKey(first.minusDays(1))) first = first.minusDays(1);
        while (run.containsKey(last.plusDays(1))) last = last.plusDays(1);
        TempBooking head = run.getOrDefault(first, b);
        return new Booking(head.getId(), type, b.getMachineId(), first, last, head.getStatus());
    }

    static final int MAX_DAYS = 30;

    /** Units of this type free on every day from..to, in fleet order. */
    private List<String> unitsFreeFor(String type, LocalDate from, LocalDate to) {
        Set<String> busy = bookings.findByDayBetweenAndStatusNot(from, to, "CANCELLED").stream()
                .map(TempBooking::getMachineId).collect(Collectors.toSet());
        long driversFree = Long.MAX_VALUE;   // a tractor needs an operator on every one of those days
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) driversFree = Math.min(driversFree, drivers.free(type, d));
        return machines.findByTypeOrderById(type).stream().map(TempMachine::getId).filter(u -> !busy.contains(u)).limit(driversFree).toList();
    }

    @Override
    public boolean isFree(String machineType, LocalDate from, LocalDate to) {
        return !unitsFreeFor(machineType, from, to).isEmpty();
    }

    @Override
    public Optional<LocalDate> earliestFree(String machineType, LocalDate windowFrom, LocalDate windowTo, int days) {
        for (LocalDate d = windowFrom; !d.isAfter(windowTo); d = d.plusDays(1)) {
            if (isFree(machineType, d, d.plusDays(days - 1L))) return Optional.of(d);
        }
        return Optional.empty();
    }

    @Override
    public Optional<Booking> book(String farmerId, String machineType, LocalDate from, LocalDate to, String source) {
        for (String unit : unitsFreeFor(machineType, from, to)) {
            try {
                // One transaction per unit: every day is saved or none is.
                TempBooking first = tx.execute(status -> {
                    TempBooking head = null;
                    for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
                        TempBooking row = bookings.saveAndFlush(new TempBooking(farmerId, unit, d, "BOOKED", source));
                        if (head == null) head = row;
                    }
                    return head;
                });
                return Optional.of(view(first));
            } catch (DataIntegrityViolationException taken) {
                // Someone booked one of these days on this unit a moment ago; try the next unit.
            }
        }
        return Optional.empty();
    }
}
