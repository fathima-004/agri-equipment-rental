package com.dharti360.api.payment.model;

import jakarta.persistence.*;
import org.hibernate.annotations.Formula;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** A paid rental: PAID (waiting for pickup) or OUT (in the field). Removed on return, into EquipmentHistory. */
@Entity
@Table(name = "active_equipment")
public class ActiveEquipment {
    public static final String PAID = "PAID", OUT = "OUT";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(unique = true)
    private Long orderId;
    private Long bookingId;
    @Column(nullable = false, length = 10)
    private String machineId;
    @Column(length = 10)
    private String farmerId;
    // Farmer details are read from temp_farmers, not copied into this table.
    @Formula("(SELECT f.name FROM farmer_directory f WHERE f.id = farmer_id)")
    private String farmerName;
    @Formula("(SELECT f.phone FROM farmer_directory f WHERE f.id = farmer_id)")
    private String farmerPhone;
    @Formula("(SELECT f.village FROM farmer_directory f WHERE f.id = farmer_id)")
    private String village;
    @Column(nullable = false)
    private LocalDate rentalDay;
    @Column(nullable = false, length = 10)
    private String status = PAID;
    private Instant startedAt;
    private Instant dueAt;
    private UUID checkoutVideo;
    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    protected ActiveEquipment() {}

    public ActiveEquipment(Long orderId, Long bookingId, String machineId, String farmerId, String farmerName,
                           String farmerPhone, String village, LocalDate rentalDay) {
        this.orderId = orderId; this.bookingId = bookingId; this.machineId = machineId; this.farmerId = farmerId;
        this.farmerName = farmerName; this.farmerPhone = farmerPhone; this.village = village; this.rentalDay = rentalDay;
    }

    public void handOut(Instant startedAt, Instant dueAt, UUID checkoutVideo) {
        if (!PAID.equals(status)) throw new IllegalStateException("Unit " + machineId + " is already out");
        this.status = OUT; this.startedAt = startedAt; this.dueAt = dueAt; this.checkoutVideo = checkoutVideo;
    }

    public Long getId() { return id; }
    public Long getOrderId() { return orderId; }
    public Long getBookingId() { return bookingId; }
    public String getMachineId() { return machineId; }
    public String getFarmerId() { return farmerId; }
    public String getFarmerName() { return farmerName; }
    public String getFarmerPhone() { return farmerPhone; }
    public String getVillage() { return village; }
    public LocalDate getRentalDay() { return rentalDay; }
    public String getStatus() { return status; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getDueAt() { return dueAt; }
    public UUID getCheckoutVideo() { return checkoutVideo; }
}
