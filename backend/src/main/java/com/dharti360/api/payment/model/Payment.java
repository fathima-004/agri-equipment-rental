package com.dharti360.api.payment.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * One instalment of an order (FULL = 1 of 1). SCHEDULED until the farmer starts paying it, PENDING while a
 * provider checkout is open, then SUCCEEDED (terminal) or EXPIRED (terminal). A failed attempt does not end
 * the row: like a provider order, it can be retried until the hold expires.
 */
@Entity
@Table(name = "payments")
public class Payment {
    public static final String SCHEDULED = "SCHEDULED", PENDING = "PENDING", SUCCEEDED = "SUCCEEDED", EXPIRED = "EXPIRED";

    @Id
    private UUID id = UUID.randomUUID();
    // Which order, which part and how much never change once the row exists.
    @Column(nullable = false, updatable = false)
    private Long orderId;
    @Column(nullable = false, updatable = false)
    private int instalmentNo;
    @Column(nullable = false, updatable = false)
    private int instalments;
    @Column(nullable = false, updatable = false)
    private long amountPaise;
    @Column(nullable = false, length = 3, updatable = false)
    private String currency = "INR";
    /** Status as read from the database: a SUCCEEDED payment is final and can never be written again. */
    @Transient
    private String loadedStatus;

    @PostLoad
    void remember() { loadedStatus = status; }

    @PreUpdate
    void refuseChangesToSettledPayment() {
        if (SUCCEEDED.equals(loadedStatus)) throw new IllegalStateException("A completed payment cannot be changed.");
    }
    @Column(nullable = false, length = 10)
    private String status;
    @Column(length = 12)
    private String provider;
    @Column(unique = true, length = 80)
    private String providerOrderId;
    @Column(unique = true, length = 80)
    private String providerPaymentId;
    @Column(unique = true, length = 80)
    private String idempotencyKey;
    @Column(length = 20)
    private String method;
    @Column(length = 80)
    private String reference;
    @Column(nullable = false)
    private LocalDate dueDate;
    @Column(length = 200)
    private String lastError;
    @Column(nullable = false)
    private Instant createdAt = Instant.now();
    @Column(nullable = false)
    private Instant updatedAt = createdAt;
    private Instant paidAt;
    @Version
    private long version;

    protected Payment() {}

    public Payment(Long orderId, int instalmentNo, int instalments, long amountPaise, String status, LocalDate dueDate,
                   String idempotencyKey) {
        this.orderId = orderId; this.instalmentNo = instalmentNo; this.instalments = instalments;
        this.amountPaise = amountPaise; this.status = status; this.dueDate = dueDate; this.idempotencyKey = idempotencyKey;
    }

    public boolean isTerminal() { return SUCCEEDED.equals(status) || EXPIRED.equals(status); }

    public void open(String provider) {
        if (isTerminal()) throw new IllegalStateException("Payment " + id + " is " + status);
        if (this.provider != null && !this.provider.equals(provider) && providerOrderId != null) {
            throw new IllegalStateException("Payment " + id + " already has a " + this.provider + " checkout");
        }
        this.provider = provider;
        this.status = PENDING;
        touch();
    }

    public void attachProviderOrder(String providerOrderId) { this.providerOrderId = providerOrderId; touch(); }

    public void succeed(String providerPaymentId, String method, String reference) {
        this.providerPaymentId = providerPaymentId; this.method = method; this.reference = reference;
        this.status = SUCCEEDED; this.paidAt = Instant.now(); this.lastError = null; touch();
    }

    public void fail(String reason) {
        this.lastError = reason == null ? "Payment failed" : reason.length() > 200 ? reason.substring(0, 200) : reason;
        touch();
    }

    public void expire() { this.status = EXPIRED; touch(); }

    /** A later instalment whose checkout was abandoned goes back to waiting; the debt is still due. */
    public void reschedule() { this.status = SCHEDULED; touch(); }

    private void touch() { this.updatedAt = Instant.now(); }

    public UUID getId() { return id; }
    public Long getOrderId() { return orderId; }
    public int getInstalmentNo() { return instalmentNo; }
    public int getInstalments() { return instalments; }
    public long getAmountPaise() { return amountPaise; }
    public String getCurrency() { return currency; }
    public String getStatus() { return status; }
    public String getProvider() { return provider; }
    public String getProviderOrderId() { return providerOrderId; }
    public String getProviderPaymentId() { return providerPaymentId; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getMethod() { return method; }
    public String getReference() { return reference; }
    public LocalDate getDueDate() { return dueDate; }
    public String getLastError() { return lastError; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getPaidAt() { return paidAt; }
}
