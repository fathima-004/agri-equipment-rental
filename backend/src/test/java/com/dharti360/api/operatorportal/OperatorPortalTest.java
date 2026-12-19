package com.dharti360.api.operatorportal;

import com.dharti360.api.login.model.*;
import com.dharti360.api.login.service.LoginService;
import com.dharti360.api.login.view.AccountView;
import com.dharti360.api.operator.view.OperatorProfileInput;
import com.dharti360.api.operatorportal.model.OperatorJob;
import com.dharti360.api.operatorportal.repository.OperatorJobRepository;
import com.dharti360.api.operatorportal.service.*;
import com.dharti360.api.operatorportal.view.OperatorViews.*;
import com.dharti360.api.profile.view.ContactInput;
import com.dharti360.api.staff.repository.MaintenanceRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:operator-portal-test", "dharti.operators.roster-ms=3600000", "dharti.operators.demo-crew=false"})
class OperatorPortalTest {
    @Autowired LoginService login;
    @Autowired OperatorPortalService portal;
    @Autowired OperatorRoster roster;
    @Autowired OperatorJobRepository jobs;
    @Autowired MaintenanceRepository maintenance;

    private AccountView operator(String name, String phone, String... equipment) {
        var google = new GoogleProfile("sub-" + phone, phone + "@gmail.com", name);
        return login.register(name, Role.OPERATOR, google, null, null, new OperatorProfileInput(
                new ContactInput(phone, "Rampur", "Indore", "Madhya Pradesh", "453001", "hi"), List.of(equipment), 6));
    }

    private static LocalDate today() { return OperatorRoster.today(); }

    @Test
    void scheduleLeaveEarningsAndComplaints() throws Exception {
        AccountView raju = operator("Raju Operator", "9100000001", "TRACTOR", "HARVESTER");
        AccountView sohan = operator("Sohan Operator", "9100000002", "TRACTOR", "HARVESTER");
        AccountView vikram = operator("Vikram Operator", "9100000003", "HARVESTER");

        // Eight requests racing the roster for the coming week: no booking gets two operators, nobody is double-booked.
        ExecutorService pool = Executors.newFixedThreadPool(8);
        List<Future<Integer>> runs = new ArrayList<>();
        for (int i = 0; i < 8; i++) runs.add(pool.submit(() -> roster.fill(today(), today().plusDays(7))));
        for (Future<Integer> r : runs) r.get(30, TimeUnit.SECONDS);
        pool.shutdown();
        List<OperatorJob> week = jobs.findByWorkDayBetween(today(), today().plusDays(7));
        assertFalse(week.isEmpty());
        assertEquals(week.size(), week.stream().map(OperatorJob::getBookingId).distinct().count(), "one operator per booking");
        Map<String, Long> perOperatorDay = week.stream().collect(Collectors.groupingBy(j -> j.getOperatorId() + "@" + j.getWorkDay(), Collectors.counting()));
        assertTrue(perOperatorDay.values().stream().allMatch(n -> n == 1), "nobody has two full-day jobs at once");

        Home home = portal.home(raju);
        assertTrue(home.profileComplete());
        assertEquals(1, home.todayJobs().size());
        Job today = home.todayJobs().get(0);
        assertNotNull(today.farmerName());
        assertNotNull(today.village());
        assertNotNull(today.machine());
        assertTrue(today.canStart());
        assertEquals(8 * OperatorRoster.ratePaisePerHour(today.type()), today.payPaise());

        // Whole-day leave tomorrow: Raju's harvester job goes to Vikram, who is free.
        Job tomorrow = home.upcoming().stream().filter(j -> j.day().equals(today().plusDays(1))).findFirst().orElseThrow();
        LeaveResult leave = portal.applyLeave(raju, new LeaveRequest(today().plusDays(1), true, null, null, "Family wedding"));
        assertEquals(1, leave.releasedJobs());
        assertEquals(1, leave.reassigned());
        assertTrue(portal.home(raju).upcoming().stream().noneMatch(j -> j.day().equals(today().plusDays(1))));
        OperatorJob moved = jobs.findByWorkDayBetween(tomorrow.day(), tomorrow.day()).stream()
                .filter(j -> j.getMachineId().equals(tomorrow.machineId())).findFirst().orElseThrow();
        assertNotEquals(jobs.findById(today.id()).orElseThrow().getOperatorId(), moved.getOperatorId(), "the job moved to a free operator");
        assertFalse(portal.home(vikram).upcoming().isEmpty() && portal.home(sohan).upcoming().isEmpty());
        roster.fill(today().plusDays(1), today().plusDays(1));
        assertTrue(portal.home(raju).upcoming().stream().noneMatch(j -> j.day().equals(today().plusDays(1))), "roster respects leave");
        var twice = assertThrows(ResponseStatusException.class,
                () -> portal.applyLeave(raju, new LeaveRequest(today().plusDays(1), false, LocalTime.of(9, 0), LocalTime.of(11, 0), null)));
        assertEquals(409, twice.getStatusCode().value());
        assertThrows(ResponseStatusException.class,
                () -> portal.applyLeave(raju, new LeaveRequest(today().plusDays(2), false, LocalTime.of(11, 0), LocalTime.of(9, 0), null)));

        // Hours off on a later working day overlap the 8-to-4 job, so that job is released too.
        List<Job> ahead = portal.home(raju).upcoming();
        int before = ahead.size();
        LocalDate working = ahead.stream().map(Job::day).filter(d -> d.isAfter(today().plusDays(1))).findFirst().orElseThrow();
        LeaveResult hours = portal.applyLeave(raju, new LeaveRequest(working, false, LocalTime.of(14, 0), LocalTime.of(16, 0), null));
        assertEquals(1, hours.releasedJobs());
        assertEquals(before - 1, portal.home(raju).upcoming().size());
        assertTrue(portal.leaves(raju).stream().anyMatch(l -> l.id().equals(hours.leave().id()) && l.canCancel()));
        assertEquals("CANCELLED", portal.cancelLeave(raju, hours.leave().id()).status());

        // Start and finish today's job; leave over work already started is refused.
        assertEquals("STARTED", portal.start(raju, today.id()).status());
        var started = assertThrows(ResponseStatusException.class, () -> portal.applyLeave(raju, new LeaveRequest(today(), true, null, null, null)));
        assertEquals(409, started.getStatusCode().value());
        assertThrows(ResponseStatusException.class, () -> portal.start(sohan, today.id()), "not his job");
        assertEquals("DONE", portal.finish(raju, today.id()).status());

        Earnings money = portal.earnings(raju);
        assertTrue(money.jobsDone() >= 10, "demo history + today's job");
        assertEquals(money.earnedTotalPaise(), money.paidOutPaise() + money.toBePaidPaise());
        assertTrue(money.jobs().stream().anyMatch(r -> r.jobId().equals(today.id()) && r.status().equals("DONE") && r.payoutStatus().equals("UNPAID")));

        // Complaint about his own vehicle opens a staff maintenance task; someone else's vehicle is refused.
        assertTrue(portal.vehicles(raju).stream().anyMatch(v -> v.machineId().equals(today.machineId())));
        var notMine = assertThrows(ResponseStatusException.class,
                () -> portal.complain(raju, new ComplaintRequest("SD3", "ENGINE", false, "Smoke from the exhaust")));
        assertEquals(403, notMine.getStatusCode().value());
        ComplaintRow complaint = portal.complain(raju, new ComplaintRequest(today.machineId(), "brakes_tyres", true, "Left brake pulls hard"));
        assertEquals("OPEN", complaint.maintenanceStatus());
        assertTrue(maintenance.findByStatus("OPEN").stream().anyMatch(t -> t.getMachineId().equals(today.machineId())
                && t.getPriority().equals("HIGH") && t.getSource().equals("COMPLAINT") && t.getIssue().contains("Raju Operator")));
        assertEquals(1, portal.complaints(raju).size());
    }
}
