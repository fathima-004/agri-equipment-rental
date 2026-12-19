package com.dharti360.api.staff.view;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** JSON shapes the staff screens read. */
public final class StaffViews {
    private StaffViews() {}

    /** A unit out in the field. progress = share of the rental time used, 0-100. */
    public record RentalCard(Long id, String machineId, String type, String photoUrl, String farmerName,
                             String farmerPhone, String village, Instant startedAt, Instant dueAt,
                             int progress, boolean overdue, long minutesLeft, long ratePaisePerHour) {}

    /** FREE, OUT, BOOKED_TODAY or MAINTENANCE. */
    public record UnitState(String id, String state) {}

    public record InventoryItem(String type, String nameHi, String photoUrl, String description, String specs,
                                long ratePaisePerHour, long depositPaise, int total, int free, int out,
                                int bookedToday, int maintenance, List<UnitState> units) {}

    public record StaffHome(List<RentalCard> rentedOut, List<InventoryItem> inventory) {}

    /** paymentState: UNPAID (take it at the counter), AWAITING_ONLINE (farmer is paying in the app) or PAID. */
    public record BookingRow(Long id, String machineId, String type, String photoUrl, LocalDate day, String status,
                             String source, String farmerId, String farmerName, String farmerPhone, String village,
                             String blockedReason, String paymentState, long dayPricePaise, Long orderId) {}

    public record MaintenanceRow(Long id, String machineId, String type, String photoUrl, String issue,
                                 String priority, String source, String status, Instant reportedAt, Instant doneAt) {}

    /** QR text scanned off the machine, the inspection clip id from /api/video/inspections, rental length. */
    public record Handover(String qr, UUID videoId, Integer hours) {}

    /** QR text, the return clip id, and an optional problem found during the check (opens a maintenance task). */
    /** damagePaise: repair cost staff confirmed at the counter, taken from the deposit. */
    public record Return(String qr, UUID videoId, String issue, Long damagePaise) {
        public Return(String qr, UUID videoId, String issue) { this(qr, videoId, issue, null); }
    }
}
