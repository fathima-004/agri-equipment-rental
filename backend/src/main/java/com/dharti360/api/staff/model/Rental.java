package com.dharti360.api.staff.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/** One machine unit handed to a farmer. OUT until staff scan it back in. */
@Entity
@Table(name = "staff_rentals")
public class Rental {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "machine_id", nullable = false, length = 10)
    private String machineId;
    @Column(name = "booking_id")
    private Long bookingId;
    @Column(nullable = false, length = 100)
    private String farmerName;
    @Column(nullable = false, length = 10)
    private String farmerPhone;
    @Column(length = 60)
    private String village;
    @Column(nullable = false, length = 10)
    private String status = "OUT";
    @Column(nullable = false)
    private Instant startedAt;
    @Column(nullable = false)
    private Instant dueAt;
    private Instant returnedAt;
    private UUID checkoutVideo;
    private UUID returnVideo;

    protected Rental() {}

    public Rental(String machineId, Long bookingId, String farmerName, String farmerPhone, String village,
                  Instant startedAt, Instant dueAt, UUID checkoutVideo) {
        this.machineId = machineId; this.bookingId = bookingId; this.farmerName = farmerName;
        this.farmerPhone = farmerPhone; this.village = village; this.startedAt = startedAt; this.dueAt = dueAt;
        this.checkoutVideo = checkoutVideo;
    }

    public Long getId() { return id; }
    public String getMachineId() { return machineId; }
    public Long getBookingId() { return bookingId; }
    public String getFarmerName() { return farmerName; }
    public String getFarmerPhone() { return farmerPhone; }
    public String getVillage() { return village; }
    public String getStatus() { return status; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getDueAt() { return dueAt; }
    public Instant getReturnedAt() { return returnedAt; }
    public UUID getCheckoutVideo() { return checkoutVideo; }
    public UUID getReturnVideo() { return returnVideo; }

    public void markReturned(UUID video) {
        this.status = "RETURNED";
        this.returnedAt = Instant.now();
        this.returnVideo = video;
    }
}
