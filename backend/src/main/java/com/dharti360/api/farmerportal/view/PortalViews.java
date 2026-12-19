package com.dharti360.api.farmerportal.view;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** JSON shapes the farmer screens read and send. */
public final class PortalViews {
    private PortalViews() {}

    public record Machine(String type, String nameHi, String photoUrl, String description, String specs,
                          boolean requiresOperator, long ratePaisePerHour, long dayPricePaise, long depositPaise,
                          int total, int freeToday) {}

    /** A unit the farmer has now (OUT) or a booking still to collect. */
    public record MyMachine(Long bookingId, Long rentalId, String machineId, String type, String photoUrl, LocalDate day,
                            String status, Instant startedAt, Instant dueAt, int progress, boolean overdue) {}

    public record Home(boolean profileComplete, List<MyMachine> withMe, List<MyMachine> upcoming, List<Machine> machines) {}

    public record DayFree(LocalDate day, int free) {}

    /** plan = FULL or EMI */
    public record BookingRequest(String type, LocalDate day, String plan) {}

    public record Booked(Long bookingId, String machineId, String type, LocalDate day, String plan, long amountPaise) {}

    public record HistoryRow(Long bookingId, String machineId, String type, String photoUrl, LocalDate day, String status,
                             String source, String plan, Long amountPaise, Instant startedAt, Instant returnedAt) {}

    public record ComplaintRequest(String category, String machineId, String description) {}

    public record ComplaintRow(Long id, String category, String machineId, String description, String source,
                               String status, Instant createdAt) {}
}
