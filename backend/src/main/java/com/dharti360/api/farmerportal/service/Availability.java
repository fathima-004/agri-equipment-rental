package com.dharti360.api.farmerportal.service;

import com.dharti360.api.farmerportal.repository.PortalBookingQueries;
import com.dharti360.api.payment.model.ActiveEquipment;
import com.dharti360.api.payment.repository.ActiveEquipmentRepository;
import com.dharti360.api.staff.repository.MaintenanceRepository;
import com.dharti360.api.tempdata.model.*;
import com.dharti360.api.tempdata.repository.TempMachineRepository;
import org.springframework.stereotype.Component;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Which units of a type can still be booked on a day. A unit is taken on a day if any booking row exists for it
 * (the database allows one row per unit per day, whatever its status). Today, units out in the field
 * (active_equipment OUT) or in maintenance are taken as well.
 */
@Component
public class Availability {
    static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private final TempMachineRepository machines;
    private final PortalBookingQueries bookings;
    private final ActiveEquipmentRepository active;
    private final MaintenanceRepository maintenance;
    private final com.dharti360.api.operatorportal.service.DriverCapacity drivers;

    public Availability(TempMachineRepository machines, PortalBookingQueries bookings, ActiveEquipmentRepository active,
                        MaintenanceRepository maintenance, com.dharti360.api.operatorportal.service.DriverCapacity drivers) {
        this.machines = machines; this.bookings = bookings; this.active = active; this.maintenance = maintenance; this.drivers = drivers;
    }

    public static LocalDate today() { return LocalDate.now(IST); }

    public List<String> freeUnits(String type, LocalDate day) {
        Set<String> taken = bookings.findByDay(day).stream().map(TempBooking::getMachineId).collect(Collectors.toSet());
        if (day.equals(today())) taken.addAll(busyToday());
        return machines.findByTypeOrderById(type).stream().map(TempMachine::getId).filter(id -> !taken.contains(id))
                .limit(drivers.free(type, day)).toList();
    }

    /** Free unit count per day for one type, from..to inclusive. */
    public Map<LocalDate, Integer> freeCounts(String type, LocalDate from, LocalDate to) {
        List<String> units = machines.findByTypeOrderById(type).stream().map(TempMachine::getId).toList();
        Map<LocalDate, Set<String>> taken = new HashMap<>();
        for (TempBooking b : bookings.findByDayBetween(from, to)) taken.computeIfAbsent(b.getDay(), d -> new HashSet<>()).add(b.getMachineId());
        if (!today().isBefore(from) && !today().isAfter(to)) taken.computeIfAbsent(today(), d -> new HashSet<>()).addAll(busyToday());
        Map<LocalDate, Integer> counts = new LinkedHashMap<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            Set<String> busy = taken.getOrDefault(d, Set.of());
            counts.put(d, (int) Math.min(units.stream().filter(u -> !busy.contains(u)).count(), drivers.free(type, d)));
        }
        return counts;
    }

    private Set<String> busyToday() {
        Set<String> busy = new HashSet<>();
        active.findByStatus(ActiveEquipment.OUT).forEach(a -> busy.add(a.getMachineId()));
        maintenance.findByStatus("OPEN").forEach(t -> busy.add(t.getMachineId()));
        return busy;
    }
}
