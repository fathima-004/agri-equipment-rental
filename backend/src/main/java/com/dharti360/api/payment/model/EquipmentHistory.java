package com.dharti360.api.payment.model;

import jakarta.persistence.*;
import org.hibernate.annotations.Formula;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** A finished rental of one unit. */
@Entity
@Table(name = "equipment_history")
public class EquipmentHistory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long orderId;
    private Long bookingId;
    @Column(nullable = false, length = 10)
    private String machineId;
    @Column(length = 10)
    private String farmerId;
    @Formula("(SELECT f.name FROM farmer_directory f WHERE f.id = farmer_id)")
    private String farmerName;
    @Column(nullable = false)
    private LocalDate rentalDay;
    @Column(nullable = false)
    private Instant startedAt;
    @Column(nullable = false)
    private Instant dueAt;
    @Column(nullable = false)
    private Instant returnedAt;
    private UUID checkoutVideo;
    private UUID returnVideo;
    @Column(length = 200)
    private String issue;

    protected EquipmentHistory() {}

    public static EquipmentHistory closing(ActiveEquipment active, UUID returnVideo, String issue) {
        EquipmentHistory h = new EquipmentHistory();
        h.orderId = active.getOrderId(); h.bookingId = active.getBookingId(); h.machineId = active.getMachineId();
        h.farmerId = active.getFarmerId(); h.farmerName = active.getFarmerName(); h.rentalDay = active.getRentalDay();
        h.startedAt = active.getStartedAt(); h.dueAt = active.getDueAt(); h.returnedAt = Instant.now();
        h.checkoutVideo = active.getCheckoutVideo(); h.returnVideo = returnVideo; h.issue = issue;
        return h;
    }

    public Long getId() { return id; }
    public Long getOrderId() { return orderId; }
    public Long getBookingId() { return bookingId; }
    public String getMachineId() { return machineId; }
    public String getFarmerId() { return farmerId; }
    public String getFarmerName() { return farmerName; }
    public LocalDate getRentalDay() { return rentalDay; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getDueAt() { return dueAt; }
    public Instant getReturnedAt() { return returnedAt; }
    public UUID getReturnVideo() { return returnVideo; }
    public String getIssue() { return issue; }
}
