package com.dharti360.api.operatorportal.view;

import java.math.BigDecimal;
import java.time.*;
import java.util.List;

public final class OperatorViews {
    private OperatorViews() {}

    /** Registration and condition of the unit, from operator_equipment. Any field may be unknown (null). */
    public record MachineDetails(String registrationNumber, String manufacturer, String model, String fuelType,
                                 String condition, BigDecimal engineHours, LocalDate nextServiceDue, String specs,
                                 boolean inMaintenance) {}

    public record Job(Long id, String machineId, String type, String photoUrl, MachineDetails machine,
                      LocalDate day, LocalTime startsAt, LocalTime endsAt, String task,
                      String farmerName, String farmerPhone, String village, String fieldNote, String mapQuery,
                      String status, long payPaise, boolean canStart, boolean canFinish) {}

    public record LeaveRow(Long id, LocalDate day, boolean wholeDay, LocalTime from, LocalTime to, String reason,
                           String status, int releasedJobs, boolean canCancel, Instant createdAt) {}

    public record Home(boolean profileComplete, LocalDate today, List<Job> todayJobs, List<Job> upcoming, List<LeaveRow> leaveToday) {}

    /** wholeDay, or from/to as HH:mm. */
    public record LeaveRequest(LocalDate day, boolean wholeDay, LocalTime from, LocalTime to, String reason) {}

    public record LeaveResult(LeaveRow leave, int releasedJobs, int reassigned) {}

    public record EarningRow(Long jobId, LocalDate day, String machineId, String type, String farmerName, String village,
                             String task, double hours, long payPaise, String status, String payoutStatus) {}

    public record Earnings(long earnedTotalPaise, long earnedThisMonthPaise, long paidOutPaise, long toBePaidPaise,
                           long upcomingPaise, int jobsDone, List<EarningRow> jobs) {}

    public record Vehicle(String machineId, String type, String photoUrl, LocalDate lastDay) {}

    public record ComplaintRequest(String machineId, String category, boolean unsafe, String description) {}

    public record ComplaintRow(Long id, String machineId, String type, String category, boolean unsafe, String description,
                               String maintenanceStatus, Instant createdAt) {}
}
