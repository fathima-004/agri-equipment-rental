package com.dharti360.api.farmer.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "farmers")
public class Farmer {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "farmer_id")
    private Long farmerId;

    @Column(nullable = false, unique = true, updatable = false)
    private UUID accountId;

    @Column(length = 10)
    private String phone;

    @Column(length = 100)
    private String village;

    @Column(length = 100)
    private String district;

    @Column(length = 100)
    private String state;

    @Column(length = 6)
    private String postalCode;

    @Column(length = 10)
    private String preferredLanguage;

    @Column(precision = 12, scale = 2)
    private BigDecimal farmAreaAcres;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected Farmer() {}

    public Farmer(UUID accountId) {
        this.accountId = accountId;
        this.createdAt = Instant.now();
        this.updatedAt = createdAt;
    }

    public void updateContact(String phone, String village, String district, String state,
                              String postalCode, String preferredLanguage, BigDecimal farmAreaAcres) {
        this.phone = phone;
        this.village = village;
        this.district = district;
        this.state = state;
        this.postalCode = postalCode;
        this.preferredLanguage = preferredLanguage;
        this.farmAreaAcres = farmAreaAcres;
        this.updatedAt = Instant.now();
    }

    public Long getFarmerId() { return farmerId; }
    public UUID getAccountId() { return accountId; }
    public String getPhone() { return phone; }
    public String getVillage() { return village; }
    public String getDistrict() { return district; }
    public String getState() { return state; }
    public String getPostalCode() { return postalCode; }
    public String getPreferredLanguage() { return preferredLanguage; }
    public BigDecimal getFarmAreaAcres() { return farmAreaAcres; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public boolean isComplete() {
        return phone != null && village != null && district != null && state != null && postalCode != null && preferredLanguage != null && farmAreaAcres != null;
    }
}
