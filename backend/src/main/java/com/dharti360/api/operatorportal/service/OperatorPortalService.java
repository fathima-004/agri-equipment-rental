package com.dharti360.api.operatorportal.service;

import com.dharti360.api.login.view.AccountView;
import com.dharti360.api.operator.model.Operator;
import com.dharti360.api.operator.repository.OperatorRepository;
import com.dharti360.api.operatorportal.model.*;
import com.dharti360.api.operatorportal.repository.*;
import com.dharti360.api.operatorportal.view.OperatorViews.*;
import com.dharti360.api.staff.model.*;
import com.dharti360.api.staff.repository.*;
import com.dharti360.api.tempdata.model.*;
import com.dharti360.api.tempdata.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class OperatorPortalService {
    private static final int MAX_LEAVE_DAYS_AHEAD = 60;
    private static final LocalTime EARLIEST = LocalTime.of(5, 0), LATEST = LocalTime.of(21, 0);
    private static final Map<String, String> CATEGORY = new LinkedHashMap<>();
    static {
        CATEGORY.put("ENGINE", "Engine"); CATEGORY.put("BRAKES_TYRES", "Brakes or tyres");
        CATEGORY.put("HYDRAULICS", "Hydraulics"); CATEGORY.put("ELECTRICAL", "Lights or electrical");
        CATEGORY.put("FUEL_LEAK", "Fuel or oil leak"); CATEGORY.put("ACCIDENT", "Accident or damage");
        CATEGORY.put("OTHER", "Other");
    }

    private final OperatorRepository operators;
    private final OperatorJobRepository jobs;
    private final OperatorLeaveRepository leaves;
    private final VehicleComplaintRepository complaints;
    private final MaintenanceRepository maintenance;
    private final TempMachineRepository machines;
    private final TempFarmerRepository farmers;
    private final EquipmentTypeRepository types;
    private final OperatorRoster roster;
    private final OperatorDemoHistory demo;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public OperatorPortalService(OperatorRepository operators, OperatorJobRepository jobs, OperatorLeaveRepository leaves,
                                 VehicleComplaintRepository complaints, MaintenanceRepository maintenance,
                                 TempMachineRepository machines, TempFarmerRepository farmers, EquipmentTypeRepository types,
                                 OperatorRoster roster, OperatorDemoHistory demo, JdbcTemplate jdbc,
                                 PlatformTransactionManager transactions) {
        this.operators = operators; this.jobs = jobs; this.leaves = leaves; this.complaints = complaints;
        this.maintenance = maintenance; this.machines = machines; this.farmers = farmers; this.types = types;
        this.roster = roster; this.demo = demo; this.jdbc = jdbc; this.tx = new TransactionTemplate(transactions);
    }

    private Operator me(AccountView account) {
        return operators.findByAccountId(account.id()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Operator profile not found."));
    }

    // ---- Home: today's schedule and the coming week ----

    public Home home(AccountView account) {
        Operator op = me(account);
        LocalDate today = OperatorRoster.today();
        if (!op.isComplete()) return new Home(false, today, List.of(), List.of(), List.of());
        demo.ensure(op);
        roster.fill(today, today.plusDays(7));
        Lookup look = lookup();
        List<OperatorJob> week = jobs.findByOperatorIdAndWorkDayBetweenOrderByWorkDayAscStartsAtAsc(op.getProfileId(), today, today.plusDays(7));
        List<Job> todayJobs = week.stream().filter(j -> j.getWorkDay().equals(today)).map(j -> job(j, look, today)).toList();
        List<Job> upcoming = week.stream().filter(j -> j.getWorkDay().isAfter(today)).map(j -> job(j, look, today)).toList();
        List<LeaveRow> off = leaves.findByOperatorIdAndLeaveDayAndStatus(op.getProfileId(), today, OperatorLeave.APPROVED)
                .stream().map(l -> leaveRow(l, today)).toList();
        return new Home(true, today, todayJobs, upcoming, off);
    }

    public Job start(AccountView account, Long jobId) {
        return tx.execute(s -> {
            OperatorJob job = mine(account, jobId);
            LocalDate today = OperatorRoster.today();
            if (!job.getWorkDay().equals(today)) throw conflict("This job is for " + job.getWorkDay() + ".");
            if (!OperatorJob.SCHEDULED.equals(job.getStatus())) throw conflict("This job has already started.");
            if (maintenance.existsByMachineIdAndStatus(job.getMachineId(), "OPEN"))
                throw conflict(job.getMachineId() + " is waiting for repair. Call the yard before you start.");
            job.start(Instant.now());
            return job(jobs.save(job), lookup(), today);
        });
    }

    public Job finish(AccountView account, Long jobId) {
        return tx.execute(s -> {
            OperatorJob job = mine(account, jobId);
            if (!OperatorJob.STARTED.equals(job.getStatus())) throw conflict("Start the job before finishing it.");
            job.finish(Instant.now());
            return job(jobs.save(job), lookup(), OperatorRoster.today());
        });
    }

    private OperatorJob mine(AccountView account, Long jobId) {
        Operator op = me(account);
        OperatorJob job = jobs.findById(jobId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found."));
        if (!job.getOperatorId().equals(op.getProfileId())) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found.");
        return job;
    }

    // ---- Leave ----

    public List<LeaveRow> leaves(AccountView account) {
        LocalDate today = OperatorRoster.today();
        return leaves.findByOperatorIdOrderByLeaveDayDescIdDesc(me(account).getProfileId()).stream().map(l -> leaveRow(l, today)).toList();
    }

    /**
     * Leave is approved straight away when it does not clash with work already started. Jobs not yet started in those
     * hours go back to the roster, which hands them to another operator in the same step.
     */
    public LeaveResult applyLeave(AccountView account, LeaveRequest request) {
        Operator op = me(account);
        if (request == null || request.day() == null) throw bad("Pick the day.");
        LocalDate today = OperatorRoster.today();
        LocalDate day = request.day();
        if (day.isBefore(today) || day.isAfter(today.plusDays(MAX_LEAVE_DAYS_AHEAD)))
            throw bad("Pick a day from today up to " + MAX_LEAVE_DAYS_AHEAD + " days ahead.");
        String reason = request.reason() == null ? null : request.reason().strip();
        if (reason != null && reason.length() > 200) throw bad("Keep the reason under 200 characters.");
        if (!request.wholeDay()) {
            if (request.from() == null || request.to() == null) throw bad("Pick the hours.");
            if (!request.to().isAfter(request.from())) throw bad("The end time must be after the start time.");
            if (request.from().isBefore(EARLIEST) || request.to().isAfter(LATEST)) throw bad("Pick hours between 5 am and 9 pm.");
            if (day.equals(today) && request.from().isBefore(LocalTime.now(OperatorRoster.IST).withSecond(0).withNano(0)))
                throw bad("Those hours have already started. Pick later hours.");
        }
        OperatorLeave asked = new OperatorLeave(op.getProfileId(), day, request.wholeDay(), request.from(), request.to(),
                reason == null || reason.isEmpty() ? null : reason);
        return roster.locked(() -> {
            List<Long> released = new ArrayList<>();
            OperatorLeave saved = tx.execute(s -> {
                for (OperatorLeave l : leaves.findByOperatorIdAndLeaveDayAndStatus(op.getProfileId(), day, OperatorLeave.APPROVED)) {
                    if (l.overlaps(asked.from(), asked.to())) throw conflict("You already have leave in those hours.");
                }
                List<OperatorJob> clash = jobs.findByOperatorIdAndWorkDay(op.getProfileId(), day).stream()
                        .filter(j -> j.overlaps(asked.from(), asked.to())).toList();
                Optional<OperatorJob> busy = clash.stream().filter(j -> !OperatorJob.SCHEDULED.equals(j.getStatus())).findFirst();
                if (busy.isPresent()) throw conflict("You have already started " + busy.get().getMachineId() + " in those hours.");
                clash.forEach(j -> { if (j.getBookingId() != null) released.add(j.getBookingId()); });
                jobs.deleteAll(clash);
                asked.released(clash.size());
                return leaves.save(asked);
            });
            roster.fill(day, day);
            int reassigned = (int) released.stream().filter(id -> jobs.findByBookingId(id).isPresent()).count();
            return new LeaveResult(leaveRow(saved, today), saved.getReleasedJobs(), reassigned);
        });
    }

    public LeaveRow cancelLeave(AccountView account, Long leaveId) {
        Operator op = me(account);
        LocalDate today = OperatorRoster.today();
        return tx.execute(s -> {
            OperatorLeave l = leaves.findById(leaveId).filter(x -> x.getOperatorId().equals(op.getProfileId()))
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Leave not found."));
            if (!OperatorLeave.APPROVED.equals(l.getStatus())) throw conflict("This leave is already cancelled.");
            if (!l.getLeaveDay().isAfter(today)) throw conflict("Leave for today or earlier cannot be cancelled here. Call the yard.");
            l.cancel();
            return leaveRow(leaves.save(l), today);
        });
    }

    // ---- Earnings ----

    public Earnings earnings(AccountView account) {
        Operator op = me(account);
        Lookup look = lookup();
        LocalDate today = OperatorRoster.today();
        List<OperatorJob> all = jobs.findByOperatorIdOrderByWorkDayDescStartsAtDesc(op.getProfileId());
        long earned = 0, month = 0, paid = 0, toBePaid = 0, upcoming = 0;
        int done = 0;
        List<EarningRow> rows = new ArrayList<>();
        for (OperatorJob j : all) {
            if (OperatorJob.DONE.equals(j.getStatus())) {
                earned += j.getPayPaise(); done++;
                if (j.getWorkDay().getYear() == today.getYear() && j.getWorkDay().getMonth() == today.getMonth()) month += j.getPayPaise();
                if ("PAID".equals(j.getPayoutStatus())) paid += j.getPayPaise(); else toBePaid += j.getPayPaise();
            } else {
                upcoming += j.getPayPaise();
            }
            TempFarmer f = j.getFarmerId() == null ? null : look.farmers.get(j.getFarmerId());
            rows.add(new EarningRow(j.getId(), j.getWorkDay(), j.getMachineId(), look.typeOf.getOrDefault(j.getMachineId(), "Machine"),
                    f == null ? null : f.getName(), j.getVillage(), j.getTask(),
                    Duration.between(j.getStartsAt(), j.getEndsAt()).toMinutes() / 60.0, j.getPayPaise(), j.getStatus(), j.getPayoutStatus()));
        }
        return new Earnings(earned, month, paid, toBePaid, upcoming, done, rows);
    }

    // ---- Vehicle complaints ----

    /** Units this operator has driven in the last 30 days or is down to drive in the next 7. */
    public List<Vehicle> vehicles(AccountView account) {
        Operator op = me(account);
        LocalDate today = OperatorRoster.today();
        Lookup look = lookup();
        Map<String, LocalDate> last = new TreeMap<>();
        for (OperatorJob j : jobs.findByOperatorIdAndWorkDayBetweenOrderByWorkDayAscStartsAtAsc(op.getProfileId(), today.minusDays(30), today.plusDays(7))) {
            last.merge(j.getMachineId(), j.getWorkDay(), (a, b) -> a.isAfter(b) ? a : b);
        }
        return last.entrySet().stream().map(e -> {
            String type = look.typeOf.getOrDefault(e.getKey(), "Machine");
            EquipmentType t = look.types.get(type);
            return new Vehicle(e.getKey(), type, t == null ? null : t.getPhotoUrl(), e.getValue());
        }).toList();
    }

    public List<ComplaintRow> complaints(AccountView account) {
        Operator op = me(account);
        Lookup look = lookup();
        return complaints.findTop50ByOperatorIdOrderByCreatedAtDesc(op.getProfileId()).stream().map(c -> complaintRow(c, look)).toList();
    }

    /** Saved for the operator and opened as a maintenance task for staff; an unsafe unit stops taking bookings. */
    public ComplaintRow complain(AccountView account, ComplaintRequest request) {
        Operator op = me(account);
        if (request == null || request.machineId() == null) throw bad("Choose the vehicle.");
        String category = request.category() == null ? "" : request.category().toUpperCase(Locale.ROOT);
        if (!CATEGORY.containsKey(category)) throw bad("Choose what the problem is.");
        String text = request.description() == null ? "" : request.description().strip();
        if (text.length() < 5) throw bad("Describe the problem in a few words.");
        if (text.length() > 500) throw bad("Keep it under 500 characters.");
        String unit = request.machineId().strip().toUpperCase(Locale.ROOT);
        if (vehicles(account).stream().noneMatch(v -> v.machineId().equals(unit)))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only report a vehicle you operate.");
        String name = account.name() == null ? "Operator" : account.name();
        String issue = (CATEGORY.get(category) + (request.unsafe() ? " (unsafe to drive)" : "") + ": " + text
                + " - reported by operator " + name);
        if (issue.length() > 200) issue = issue.substring(0, 197) + "...";
        String finalIssue = issue;
        return tx.execute(s -> {
            MaintenanceTask task = maintenance.save(new MaintenanceTask(unit, finalIssue,
                    request.unsafe() || category.equals("ACCIDENT") || category.equals("BRAKES_TYRES") ? "HIGH" : "MEDIUM",
                    "COMPLAINT", Instant.now()));
            VehicleComplaint saved = complaints.save(new VehicleComplaint(op.getProfileId(), unit, category, request.unsafe(), text, task.getId()));
            return complaintRow(saved, lookup());
        });
    }

    // ---- views ----

    private record Lookup(Map<String, String> typeOf, Map<String, EquipmentType> types, Map<String, TempFarmer> farmers, Set<String> broken) {}

    private Lookup lookup() {
        return new Lookup(
                machines.findAll().stream().collect(Collectors.toMap(TempMachine::getId, TempMachine::getType)),
                types.findAll().stream().collect(Collectors.toMap(EquipmentType::getType, Function.identity())),
                farmers.findAll().stream().collect(Collectors.toMap(TempFarmer::getId, Function.identity())),
                maintenance.findByStatus("OPEN").stream().map(MaintenanceTask::getMachineId).collect(Collectors.toSet()));
    }

    private Job job(OperatorJob j, Lookup look, LocalDate today) {
        String type = look.typeOf.getOrDefault(j.getMachineId(), "Machine");
        EquipmentType t = look.types.get(type);
        TempFarmer f = j.getFarmerId() == null ? null : look.farmers.get(j.getFarmerId());
        String village = j.getVillage() != null ? j.getVillage() : f == null ? null : f.getVillage();
        String map = village == null ? null : village + ", Indore, Madhya Pradesh";
        return new Job(j.getId(), j.getMachineId(), type, t == null ? null : t.getPhotoUrl(), details(j.getMachineId(), t, look),
                j.getWorkDay(), j.getStartsAt(), j.getEndsAt(), j.getTask(), f == null ? null : f.getName(),
                f == null ? null : f.getPhone(), village, j.getFieldNote(), map, j.getStatus(), j.getPayPaise(),
                j.getWorkDay().equals(today) && OperatorJob.SCHEDULED.equals(j.getStatus()),
                OperatorJob.STARTED.equals(j.getStatus()));
    }

    private MachineDetails details(String machineId, EquipmentType t, Lookup look) {
        List<MachineDetails> rows = jdbc.query("""
                SELECT registration_number, manufacturer, model, fuel_type, condition_status, engine_hours, next_service_due_date
                FROM operator_equipment WHERE machine_id = ?""", (rs, n) -> new MachineDetails(
                rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5),
                rs.getBigDecimal(6), rs.getObject(7, LocalDate.class), t == null ? null : t.getSpecs(),
                look.broken.contains(machineId)), machineId);
        return rows.isEmpty() ? new MachineDetails(null, null, null, null, null, null, null,
                t == null ? null : t.getSpecs(), look.broken.contains(machineId)) : rows.get(0);
    }

    private LeaveRow leaveRow(OperatorLeave l, LocalDate today) {
        return new LeaveRow(l.getId(), l.getLeaveDay(), l.isWholeDay(), l.getFromTime(), l.getToTime(), l.getReason(),
                l.getStatus(), l.getReleasedJobs(), OperatorLeave.APPROVED.equals(l.getStatus()) && l.getLeaveDay().isAfter(today),
                l.getCreatedAt());
    }

    private ComplaintRow complaintRow(VehicleComplaint c, Lookup look) {
        String status = c.getMaintenanceId() == null ? "OPEN"
                : maintenance.findById(c.getMaintenanceId()).map(MaintenanceTask::getStatus).orElse("OPEN");
        return new ComplaintRow(c.getId(), c.getMachineId(), look.typeOf.getOrDefault(c.getMachineId(), "Machine"),
                c.getCategory(), c.isUnsafe(), c.getDescription(), status, c.getCreatedAt());
    }

    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
    private static ResponseStatusException conflict(String m) { return new ResponseStatusException(HttpStatus.CONFLICT, m); }
}
