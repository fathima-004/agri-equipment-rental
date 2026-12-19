package com.dharti360.api.farmerportal.model;

import jakarta.persistence.*;
import java.time.Instant;

/** The payment plan and amount of a booking the farmer made in the app. */
@Entity
@Table(name = "farmer_portal_bookings")
public class PortalBooking {
    @Id
    @Column(name = "booking_id")
    private Long bookingId;
    /** FULL or EMI */
    @Column(nullable = false, length = 4)
    private String paymentPlan;
    @Column(nullable = false)
    private long amountPaise;
    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    protected PortalBooking() {}

    public PortalBooking(Long bookingId, String paymentPlan, long amountPaise) {
        this.bookingId = bookingId; this.paymentPlan = paymentPlan; this.amountPaise = amountPaise;
    }

    public Long getBookingId() { return bookingId; }
    public String getPaymentPlan() { return paymentPlan; }
    public long getAmountPaise() { return amountPaise; }
    public Instant getCreatedAt() { return createdAt; }
}
