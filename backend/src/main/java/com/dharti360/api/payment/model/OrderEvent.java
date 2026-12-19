package com.dharti360.api.payment.model;

import jakarta.persistence.*;
import java.time.Instant;

/** Append-only order history line. */
@Entity
@Table(name = "order_events")
public class OrderEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long orderId;
    @Column(nullable = false, length = 20)
    private String status;
    @Column(length = 300)
    private String note;
    @Column(nullable = false)
    private Instant happenedAt = Instant.now();

    protected OrderEvent() {}

    public OrderEvent(Long orderId, String status, String note) {
        this.orderId = orderId; this.status = status;
        this.note = note != null && note.length() > 300 ? note.substring(0, 300) : note;
    }

    public Long getId() { return id; }
    public Long getOrderId() { return orderId; }
    public String getStatus() { return status; }
    public String getNote() { return note; }
    public Instant getHappenedAt() { return happenedAt; }
}
