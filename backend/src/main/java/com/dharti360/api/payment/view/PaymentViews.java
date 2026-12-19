package com.dharti360.api.payment.view;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class PaymentViews {
    private PaymentViews() {}

    /** Everything the browser needs to show and open a checkout. params hold public values only. */
    public record CheckoutView(UUID paymentId, Long orderId, String status, String orderStatus, String provider,
                               long amountPaise, String currency, String providerOrderId, Map<String, String> params,
                               Instant holdExpiresAt, int instalmentNo, int instalments, String machineId,
                               String machineType, LocalDate rentalDay, String lastError) {}

    public record TransactionRow(UUID paymentId, Long orderId, String farmerId, String farmerName, String machineId,
                                 String machineType, LocalDate rentalDay, int instalmentNo, int instalments,
                                 long amountPaise, String status, String provider, String method, String reference,
                                 String providerPaymentId, LocalDate dueDate, Instant paidAt, Instant updatedAt) {}

    public record EventRow(String status, String note, Instant at) {}

    public record InstalmentRow(UUID paymentId, int instalmentNo, long amountPaise, String status, LocalDate dueDate, Instant paidAt) {}

    public record OrderRow(Long orderId, Long bookingId, String machineId, String machineType, String photoUrl,
                           LocalDate rentalDay, String plan, String channel, long totalPaise, long paidPaise, String status,
                           Instant createdAt, Instant holdExpiresAt, Instant startedAt, Instant returnedAt, String issue,
                           UUID nextPaymentId, List<InstalmentRow> instalments, List<EventRow> events) {}

    /** One line of the item history: a rental that is active now or has been returned. */
    public record ItemRow(String key, String machineId, String machineType, String farmerName, LocalDate rentalDay,
                          String state, Instant startedAt, Instant dueAt, Instant returnedAt, String issue, Long orderId) {}

    public record CounterPayment(String plan, String method, String reference) {}

    public record WalkIn(String type, String farmerId, LocalDate day, String plan, String method, String reference) {}
}
