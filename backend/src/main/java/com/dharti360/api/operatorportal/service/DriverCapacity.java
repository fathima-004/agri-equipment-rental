package com.dharti360.api.operatorportal.service;

import com.dharti360.api.login.model.GoogleProfile;
import com.dharti360.api.login.model.Role;
import com.dharti360.api.login.service.LoginService;
import com.dharti360.api.operator.model.Operator;
import com.dharti360.api.operator.repository.OperatorRepository;
import com.dharti360.api.operator.view.OperatorProfileInput;
import com.dharti360.api.operatorportal.model.OperatorLeave;
import com.dharti360.api.operatorportal.repository.OperatorLeaveRepository;
import com.dharti360.api.profile.view.ContactInput;
import com.dharti360.api.staff.model.EquipmentType;
import com.dharti360.api.staff.repository.EquipmentTypeRepository;
import com.dharti360.api.tempdata.model.TempMachine;
import com.dharti360.api.tempdata.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * A tractor or harvester is only free on a day if someone can drive it: the operators who can drive that type and are
 * not on leave, less the driver bookings already made that day. Farmer app, sarpanch, counter and phone line all ask this.
 */
@Component
public class DriverCapacity {
    private final OperatorRepository operators;
    private final OperatorLeaveRepository leaves;
    private final TempBookingRepository bookings;
    private final TempMachineRepository machines;
    private final EquipmentTypeRepository types;
    private final LoginService login;
    private final boolean seed;

    public DriverCapacity(OperatorRepository operators, OperatorLeaveRepository leaves, TempBookingRepository bookings,
                          TempMachineRepository machines, EquipmentTypeRepository types, LoginService login,
                          @Value("${dharti.operators.demo-crew:${dharti.temp.seed:true}}") boolean seed) {
        this.operators = operators; this.leaves = leaves; this.bookings = bookings; this.machines = machines;
        this.types = types; this.login = login; this.seed = seed;
    }

    /** The fewest drivers free for this type on any day from..to: one database read per table, not one per day. */
    public int freeBetween(String type, LocalDate from, LocalDate to) {
        Set<String> needsDriver = types.findAll().stream().filter(EquipmentType::isRequiresOperator)
                .map(EquipmentType::getType).collect(Collectors.toSet());
        if (!needsDriver.contains(type)) return Integer.MAX_VALUE;
        List<Operator> crew = operators.findAll().stream().filter(Operator::isComplete).toList();
        String code = OperatorRoster.code(type);
        Map<Long, Boolean> drives = crew.stream().collect(Collectors.toMap(Operator::getProfileId, o -> o.equipmentView().contains(code), (x, y) -> x));
        Map<LocalDate, Set<Long>> offOn = leaves.findByStatusAndLeaveDayBetween(OperatorLeave.APPROVED, from, to).stream()
                .filter(l -> l.overlaps(OperatorRoster.DAY_START, OperatorRoster.DAY_END))
                .collect(Collectors.groupingBy(OperatorLeave::getLeaveDay, Collectors.mapping(OperatorLeave::getOperatorId, Collectors.toSet())));
        Map<String, String> typeOf = machines.findAll().stream().collect(Collectors.toMap(TempMachine::getId, TempMachine::getType));
        Map<LocalDate, List<String>> bookedOn = bookings.findByDayBetweenAndStatusNot(from, to, "CANCELLED").stream()
                .filter(b -> needsDriver.contains(typeOf.get(b.getMachineId())))
                .collect(Collectors.groupingBy(com.dharti360.api.tempdata.model.TempBooking::getDay, Collectors.mapping(b -> typeOf.get(b.getMachineId()), Collectors.toList())));
        int least = Integer.MAX_VALUE;
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            Set<Long> off = offOn.getOrDefault(d, Set.of());
            long onDuty = crew.stream().filter(o -> !off.contains(o.getProfileId())).count();
            long able = crew.stream().filter(o -> !off.contains(o.getProfileId()) && drives.get(o.getProfileId())).count();
            List<String> booked = bookedOn.getOrDefault(d, List.of());
            long sameType = booked.stream().filter(type::equals).count();
            least = (int) Math.min(least, Math.max(0, Math.min(able - sameType, onDuty - booked.size())));
        }
        return least;
    }

    /** How many more bookings of this type the crew can drive on the day; no limit for tools that need no driver. */
    public int free(String type, LocalDate day) {
        Set<String> needsDriver = types.findAll().stream().filter(EquipmentType::isRequiresOperator)
                .map(EquipmentType::getType).collect(Collectors.toSet());
        if (!needsDriver.contains(type)) return Integer.MAX_VALUE;
        Set<Long> off = leaves.findByStatusAndLeaveDayBetween(OperatorLeave.APPROVED, day, day).stream()
                .filter(l -> l.overlaps(OperatorRoster.DAY_START, OperatorRoster.DAY_END))
                .map(OperatorLeave::getOperatorId).collect(Collectors.toSet());
        List<Operator> onDuty = operators.findAll().stream().filter(Operator::isComplete)
                .filter(o -> !off.contains(o.getProfileId())).toList();
        long able = onDuty.stream().filter(o -> o.equipmentView().contains(OperatorRoster.code(type))).count();
        Map<String, String> typeOf = machines.findAll().stream().collect(Collectors.toMap(TempMachine::getId, TempMachine::getType));
        List<String> booked = bookings.findByDayBetweenAndStatusNot(day, day, "CANCELLED").stream()
                .map(b -> typeOf.get(b.getMachineId())).filter(needsDriver::contains).toList();
        long sameType = booked.stream().filter(type::equals).count();
        return (int) Math.max(0, Math.min(able - sameType, onDuty.size() - booked.size()));
    }

    /** Demo crew: six operators for eight tractors and two harvesters, so drivers are the real limit on a busy day. */
    @Order(30)
    @EventListener(ApplicationReadyEvent.class)
    public void seedCrew() {
        if (!seed || operators.count() > 0) return;
        String[][] crew = {{"Raju Yadav", "9876500101", "Rampur", "TRACTOR,HARVESTER"}, {"Suresh Patel", "9876500102", "Sanwer", "TRACTOR,HARVESTER"},
                {"Mukesh Verma", "9876500103", "Depalpur", "TRACTOR"}, {"Dinesh Chouhan", "9876500104", "Mhow", "TRACTOR"},
                {"Ramesh Gurjar", "9876500105", "Rampur", "TRACTOR"}, {"Kailash Meena", "9876500106", "Sanwer", "TRACTOR"}};
        for (String[] c : crew) {
            login.register(c[0], Role.OPERATOR, new GoogleProfile("demo-operator-" + c[1], "operator." + c[1] + "@example.com", c[0]),
                    null, null, new OperatorProfileInput(new ContactInput(c[1], c[2], "Indore", "Madhya Pradesh", "453001", "hi"),
                            List.of(c[3].split(",")), 5));
        }
    }
}
