package com.dharti360.api.payment.model;

import jakarta.persistence.*;
import org.hibernate.annotations.Formula;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.Set;

/** One booked unit-day and what it costs. Status moves only along ALLOWED. */
@Entity
@Table(name = "rental_orders")
public class RentalOrder {
    public static final String AWAITING_PAYMENT = "AWAITING_PAYMENT", PAID = "PAID", IN_USE = "IN_USE",
            COMPLETED = "COMPLETED", EXPIRED = "EXPIRED", REFUND_DUE = "REFUND_DUE";
    private static final Map<String, Set<String>> ALLOWED = Map.of(
            AWAITING_PAYMENT, Set.of(PAID, EXPIRED),
            PAID, Set.of(IN_USE),
            IN_USE, Set.of(COMPLETED),
            EXPIRED, Set.of(REFUND_DUE),
            COMPLETED, Set.of(),
            REFUND_DUE, Set.of());

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    // What was ordered and its price never change after the order is created (updatable = false):
    // a price change on the catalogue only affects new orders.
    @Column(updatable = false)
    private Long bookingId;
    @Column(nullable = false, length = 10, updatable = false)
    private String farmerId;
    @Column(nullable = false, length = 10, updatable = false)
    private String machineId;
    /** Read from temp_machines, never stored twice. */
    @Formula("(SELECT m.type FROM temp_machines m WHERE m.id = machine_id)")
    private String machineType;
    @Column(nullable = false, updatable = false)
    private LocalDate rentalDay;
    /** FULL or EMI */
    @Column(nullable = false, length = 4, updatable = false)
    private String plan;
    /** APP or COUNTER */
    @Column(nullable = false, length = 10, updatable = false)
    private String channel;
    @Column(nullable = false, updatable = false)
    private long totalPaise;
    @Column(nullable = false, length = 20)
    private String status = AWAITING_PAYMENT;
    private Instant holdExpiresAt;
    /** Set when a sarpanch booked this as part of a group booking. */
    @Column(updatable = false)
    private Long groupBookingId;
    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();
    @Column(nullable = false)
    private Instant updatedAt = createdAt;

    protected RentalOrder() {}

    public RentalOrder(Long bookingId, String farmerId, String machineId, String machineType, LocalDate rentalDay,
                       String plan, String channel, long totalPaise, Instant holdExpiresAt) {
        this.bookingId = bookingId; this.farmerId = farmerId; this.machineId = machineId; this.machineType = machineType;
        this.rentalDay = rentalDay; this.plan = plan; this.channel = channel; this.totalPaise = totalPaise;
        this.holdExpiresAt = holdExpiresAt;
    }

    public void moveTo(String next) {
        if (!ALLOWED.getOrDefault(status, Set.of()).contains(next)) {
            throw new IllegalStateException("Order " + id + " cannot go from " + status + " to " + next);
        }
        status = next;
        updatedAt = Instant.now();
        if (!AWAITING_PAYMENT.equals(next)) holdExpiresAt = null;
    }

    public Long getId() { return id; }
    public Long getGroupBookingId() { return groupBookingId; }
    public RentalOrder inGroup(Long groupBookingId) { this.groupBookingId = groupBookingId; return this; }
    public Long getBookingId() { return bookingId; }
    public String getFarmerId() { return farmerId; }
    public String getMachineId() { return machineId; }
    public String getMachineType() { return machineType; }
    public LocalDate getRentalDay() { return rentalDay; }
    public String getPlan() { return plan; }
    public String getChannel() { return channel; }
    public long getTotalPaise() { return totalPaise; }
    public String getStatus() { return status; }
    public Instant getHoldExpiresAt() { return holdExpiresAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
