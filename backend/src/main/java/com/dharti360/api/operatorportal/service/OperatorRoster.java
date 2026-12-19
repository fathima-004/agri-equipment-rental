package com.dharti360.api.operatorportal.service;

import com.dharti360.api.operator.model.Operator;
import com.dharti360.api.operator.repository.OperatorRepository;
import com.dharti360.api.operatorportal.model.*;
import com.dharti360.api.operatorportal.repository.*;
import com.dharti360.api.staff.model.EquipmentType;
import com.dharti360.api.staff.repository.EquipmentTypeRepository;
import com.dharti360.api.tempdata.model.*;
import com.dharti360.api.tempdata.repository.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.*;
import java.util.*;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Gives every booking of a machine that needs a driver (tractor, harvester) to one operator who can drive that type,
 * is not on leave in that window and has no other job then; the least-loaded operator first.
 * Assigning and applying for leave share one lock, so a job can never land on someone in the middle of taking leave;
 * the unique booking_id on operator_jobs is the second guard.
 */
@Service
public class OperatorRoster {
    public static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    public static final LocalTime DAY_START = LocalTime.of(8, 0), DAY_END = LocalTime.of(16, 0);
    private static final Set<String> NEEDS_WORK = Set.of("BOOKED", "CONFIRMED", "ON_THE_WAY");
    private static final Map<String, Long> RATE_PAISE_PER_HOUR = Map.of("Tractor", 15000L, "Harvester", 30000L);
    private static final Map<String, String> TASK = Map.of("Tractor", "Ploughing and haulage", "Harvester", "Harvesting");

    private final OperatorJobRepository jobs;
    private final OperatorLeaveRepository leaves;
    private final OperatorRepository operators;
    private final TempBookingRepository bookings;
    private final TempMachineRepository machines;
    private final TempFarmerRepository farmers;
    private final EquipmentTypeRepository types;
    private final TransactionTemplate tx;
    private final ReentrantLock lock = new ReentrantLock(true);

    public OperatorRoster(OperatorJobRepository jobs, OperatorLeaveRepository leaves, OperatorRepository operators,
                          TempBookingRepository bookings, TempMachineRepository machines, TempFarmerRepository farmers,
                          EquipmentTypeRepository types, PlatformTransactionManager transactions) {
        this.jobs = jobs; this.leaves = leaves; this.operators = operators; this.bookings = bookings;
        this.machines = machines; this.farmers = farmers; this.types = types; this.tx = new TransactionTemplate(transactions);
    }

    public static LocalDate today() { return LocalDate.now(IST); }

    /** Operator wage for an hour on this machine type. */
    public static long ratePaisePerHour(String type) { return RATE_PAISE_PER_HOUR.getOrDefault(type, 12000L); }

    public static String task(String type) { return TASK.getOrDefault(type, "Field work"); }

    /** Operator profiles store equipment as TRACTOR, SEED_DRILL... */
    public static String code(String type) { return type.toUpperCase(Locale.ROOT).replace(' ', '_'); }

    public <T> T locked(Supplier<T> work) {
        lock.lock();
        try { return work.get(); } finally { lock.unlock(); }
    }

    @Scheduled(fixedDelayString = "${dharti.operators.roster-ms:60000}", initialDelay = 20000)
    public void fillComingWeek() { fill(today(), today().plusDays(7)); }

    /** Assigns operators to uncovered bookings in [from, to]. Returns how many jobs were made. */
    public int fill(LocalDate from, LocalDate to) {
        return locked(() -> tx.execute(status -> assign(from, to)));
    }

    private int assign(LocalDate from, LocalDate to) {
        List<Operator> crew = operators.findAll().stream().filter(Operator::isComplete)
                .sorted(Comparator.comparing(Operator::getProfileId)).toList();
        if (crew.isEmpty()) return 0;
        Set<String> needsDriver = types.findAll().stream().filter(EquipmentType::isRequiresOperator)
                .map(EquipmentType::getType).collect(Collectors.toSet());
        Map<String, String> typeOf = machines.findAll().stream().collect(Collectors.toMap(TempMachine::getId, TempMachine::getType));
        Map<String, TempFarmer> people = farmers.findAll().stream().collect(Collectors.toMap(TempFarmer::getId, Function.identity()));
        List<OperatorJob> existing = new ArrayList<>(jobs.findByWorkDayBetween(from, to));
        Set<Long> covered = existing.stream().map(OperatorJob::getBookingId).filter(Objects::nonNull).collect(Collectors.toSet());
        List<OperatorLeave> off = leaves.findByStatusAndLeaveDayBetween(OperatorLeave.APPROVED, from, to);

        List<TempBooking> open = bookings.findByDayBetweenAndStatusNot(from, to, "CANCELLED").stream()
                .filter(b -> NEEDS_WORK.contains(b.getStatus()) && needsDriver.contains(typeOf.get(b.getMachineId()))
                        && !covered.contains(b.getId()))
                .sorted(Comparator.comparing(TempBooking::getDay).thenComparing(TempBooking::getId))
                .toList();
        int made = 0;
        for (TempBooking b : open) {
            String type = typeOf.get(b.getMachineId());
            LocalDate day = b.getDay();
            Optional<Operator> pick = crew.stream()
                    .filter(o -> o.equipmentView().contains(code(type)))
                    .filter(o -> off.stream().noneMatch(l -> l.getOperatorId().equals(o.getProfileId())
                            && l.getLeaveDay().equals(day) && l.overlaps(DAY_START, DAY_END)))
                    .filter(o -> existing.stream().noneMatch(j -> j.getOperatorId().equals(o.getProfileId())
                            && j.getWorkDay().equals(day) && j.overlaps(DAY_START, DAY_END)))
                    .min(Comparator.<Operator>comparingLong(o -> existing.stream().filter(j -> j.getOperatorId().equals(o.getProfileId())).count())
                            .thenComparing(Operator::getProfileId));
            if (pick.isEmpty()) continue;
            TempFarmer farmer = people.get(b.getFarmerId());
            long hours = Duration.between(DAY_START, DAY_END).toHours();
            OperatorJob job = jobs.save(new OperatorJob(pick.get().getProfileId(), b.getId(), b.getMachineId(), b.getFarmerId(),
                    day, DAY_START, DAY_END, farmer == null ? null : farmer.getVillage(), null, task(type),
                    hours * ratePaisePerHour(type)));
            existing.add(job);
            made++;
        }
        return made;
    }
}
