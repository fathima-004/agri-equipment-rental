package com.dharti360.api.staff.model;

import jakarta.persistence.*;

/** Catalogue entry for one machine type. Its units are the temp_machines rows with the same type. */
@Entity
@Table(name = "equipment_types")
public class EquipmentType {
    @Id
    @Column(length = 40)
    private String type;
    @Column(nullable = false, length = 60)
    private String nameHi;
    @Column(nullable = false, length = 200)
    private String photoUrl;
    @Column(nullable = false, length = 400)
    private String description;
    @Column(nullable = false, length = 200)
    private String specs;
    @Column(name = "rate_paise_per_hour", nullable = false)
    private long ratePaisePerHour;
    @Column(nullable = false)
    private long depositPaise;
    @Column(nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private boolean requiresOperator;

    protected EquipmentType() {}

    public EquipmentType(String type, String nameHi, String photoUrl, String description, String specs,
                         long ratePaisePerHour, long depositPaise, int sortOrder, boolean requiresOperator) {
        this.type = type; this.nameHi = nameHi; this.photoUrl = photoUrl; this.description = description; this.specs = specs;
        this.ratePaisePerHour = ratePaisePerHour; this.depositPaise = depositPaise; this.sortOrder = sortOrder;
        this.requiresOperator = requiresOperator;
    }

    /** New orders use the new price; existing orders keep the total they were created with. */
    public void reprice(long ratePaisePerHour, long depositPaise) {
        this.ratePaisePerHour = ratePaisePerHour; this.depositPaise = depositPaise;
    }

    public String getType() { return type; }
    public String getNameHi() { return nameHi; }
    public String getPhotoUrl() { return photoUrl; }
    public String getDescription() { return description; }
    public String getSpecs() { return specs; }
    public long getRatePaisePerHour() { return ratePaisePerHour; }
    public long getDepositPaise() { return depositPaise; }
    public int getSortOrder() { return sortOrder; }
    public boolean isRequiresOperator() { return requiresOperator; }
}
