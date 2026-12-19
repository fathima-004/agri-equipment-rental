package com.dharti360.api.farmerportal.model;

import jakarta.persistence.*;
import java.time.Instant;

/** Ties a signed-in farmer (farmers table) to the farmer id that bookings and the phone line use (temp_farmers). */
@Entity
@Table(name = "farmer_portal_links")
public class PortalLink {
    @Id
    @Column(name = "farmer_id")
    private Long farmerId;
    @Column(name = "temp_farmer_id", nullable = false, unique = true, length = 10)
    private String tempFarmerId;
    @Column(nullable = false)
    private Instant linkedAt = Instant.now();

    protected PortalLink() {}

    public PortalLink(Long farmerId, String tempFarmerId) { this.farmerId = farmerId; this.tempFarmerId = tempFarmerId; }

    public Long getFarmerId() { return farmerId; }
    public String getTempFarmerId() { return tempFarmerId; }
}
