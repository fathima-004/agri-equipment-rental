package com.dharti360.api.tempdata.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

/** TEMPORARY: one machine unit booked for one day. The database refuses two bookings of a unit on a day. */
@Entity
@EntityListeners(com.dharti360.api.messages.BookingSms.class)
@Table(name = "temp_bookings", uniqueConstraints = @UniqueConstraint(columnNames = {"machine_id", "booking_day"}))
public class TempBooking {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "farmer_id", nullable = false, length = 10)
    private String farmerId;
    @Column(name = "machine_id", nullable = false, length = 10)
    private String machineId;
    @Column(name = "booking_day", nullable = false)
    private LocalDate day;
    @Column(nullable = false, length = 20)
    private String status;
    @Column(nullable = false, length = 20)
    private String source;
    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    protected TempBooking() {}

    public TempBooking(String farmerId, String machineId, LocalDate day, String status, String source) {
        this.farmerId = farmerId; this.machineId = machineId; this.day = day; this.status = status; this.source = source;
    }

    public Long getId() { return id; }
    public String getFarmerId() { return farmerId; }
    public String getMachineId() { return machineId; }
    public LocalDate getDay() { return day; }
    public String getStatus() { return status; }
    public String getSource() { return source; }
    public Instant getCreatedAt() { return createdAt; }
    public void setStatus(String status) { this.status = status; }
}
