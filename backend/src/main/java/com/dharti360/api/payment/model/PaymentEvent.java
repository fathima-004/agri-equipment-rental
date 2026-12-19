package com.dharti360.api.payment.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/** A provider callback we accepted. (provider, eventId) is unique, so a replayed webhook is processed once. */
@Entity
@Table(name = "payment_events")
public class PaymentEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 12)
    private String provider;
    @Column(nullable = false, length = 120)
    private String eventId;
    private UUID paymentId;
    @Column(nullable = false, length = 40)
    private String eventType;
    @Column(nullable = false, length = 20)
    private String outcome;
    @Column(nullable = false)
    private Instant receivedAt = Instant.now();

    protected PaymentEvent() {}

    public PaymentEvent(String provider, String eventId, UUID paymentId, String eventType, String outcome) {
        this.provider = provider; this.eventId = eventId; this.paymentId = paymentId; this.eventType = eventType; this.outcome = outcome;
    }

    public String getOutcome() { return outcome; }
}
