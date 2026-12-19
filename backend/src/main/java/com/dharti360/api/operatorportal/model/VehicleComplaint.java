package com.dharti360.api.operatorportal.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "operator_vehicle_complaints")
public class VehicleComplaint {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false) private Long operatorId;
    @Column(nullable = false) private String machineId;
    @Column(nullable = false) private String category;
    @Column(nullable = false) private boolean unsafe;
    @Column(nullable = false) private String description;
    private Long maintenanceId;
    @Column(nullable = false) private Instant createdAt = Instant.now();

    protected VehicleComplaint() {}

    public VehicleComplaint(Long operatorId, String machineId, String category, boolean unsafe, String description, Long maintenanceId) {
        this.operatorId = operatorId; this.machineId = machineId; this.category = category; this.unsafe = unsafe;
        this.description = description; this.maintenanceId = maintenanceId;
    }

    public Long getId() { return id; }
    public String getMachineId() { return machineId; }
    public String getCategory() { return category; }
    public boolean isUnsafe() { return unsafe; }
    public String getDescription() { return description; }
    public Long getMaintenanceId() { return maintenanceId; }
    public Instant getCreatedAt() { return createdAt; }
}
