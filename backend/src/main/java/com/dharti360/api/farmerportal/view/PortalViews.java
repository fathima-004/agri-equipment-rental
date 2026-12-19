package com.dharti360.api.farmerportal.view;

import com.dharti360.api.payment.view.PaymentViews.OrderRow;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** JSON shapes the farmer screens read and send. */
public final class PortalViews {
    private PortalViews() {}

    public record Machine(String type, String nameHi, String photoUrl, String description, String specs,
                          boolean requiresOperator, long ratePaisePerHour, long dayPricePaise, long depositPaise,
                          int total, int freeToday) {}

    /**
     * A unit of the farmer's: OUT (with them), PAID (paid, collect on the day) - both read from active_equipment -
     * or AWAITING_PAYMENT (held for 15 minutes while they pay).
     */
    public record MyMachine(Long activeId, Long orderId, UUID paymentId, String machineId, String type, String photoUrl,
                            LocalDate day, String status, Instant startedAt, Instant dueAt, Instant holdExpiresAt,
                            int progress, boolean overdue) {}

    public record Home(boolean profileComplete, List<MyMachine> withMe, List<MyMachine> upcoming, List<Machine> machines) {}

    public record DayFree(LocalDate day, int free) {}

    /** plan = FULL or EMI. No amount: the server prices the booking. */
    public record BookingRequest(String type, LocalDate day, String plan) {}

    /** Bookings made without an order (phone line, counter before payments existed). */
    public record OtherBooking(Long bookingId, String machineId, String type, String photoUrl, LocalDate day,
                               String status, String source) {}

    public record History(List<OrderRow> orders, List<OtherBooking> otherBookings) {}

    public record ComplaintRequest(String category, String machineId, String description) {}

    public record ComplaintRow(Long id, String category, String machineId, String description, String source,
                               String status, Instant createdAt) {}
}
