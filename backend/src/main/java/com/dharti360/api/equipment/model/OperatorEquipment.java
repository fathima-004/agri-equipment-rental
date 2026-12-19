package com.dharti360.api.equipment.model;

import com.dharti360.api.equipment.view.EquipmentDetails;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "operator_equipment")
public class OperatorEquipment {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "operator_equipment_serial")
    @SequenceGenerator(name = "operator_equipment_serial", sequenceName = "equipment_serial_sequence", allocationSize = 1)
    @Column(name = "serial_id")
    private Long serialId;

    @Column(nullable = false, unique = true, updatable = false, length = 10)
    private String machineId;

    @Column(unique = true, length = 80)
    private String manufacturerSerial;

    @Column(unique = true, length = 20)
    private String registrationNumber;

    @Column(unique = true, length = 80)
    private String chassisNumber;

    @Column(length = 100)
    private String manufacturer;

    @Column(length = 100)
    private String model;

    private Integer manufactureYear;

    @Enumerated(EnumType.STRING)
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private EquipmentCondition conditionStatus;

    @Column(length = 500)
    private String conditionNotes;

    @Column(precision = 12, scale = 2)
    private BigDecimal odometerKm;

    @Column(precision = 12, scale = 2)
    private BigDecimal engineHours;

    @Column(precision = 12, scale = 2)
    private BigDecimal hoursUsed;

    @Enumerated(EnumType.STRING)
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    @Column(length = 20)
    private FuelType fuelType;

    @Column(precision = 8, scale = 2)
    private BigDecimal mileageKmPerLitre;

    @Column(precision = 8, scale = 2)
    private BigDecimal fuelConsumptionLitresPerHour;

    private LocalDate lastServiceDate;
    private LocalDate nextServiceDueDate;
    private Instant lastInspectedAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected OperatorEquipment() {}

    public OperatorEquipment(String machineId) {
        this.machineId = machineId;
        conditionStatus = EquipmentCondition.UNKNOWN;
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    public void update(EquipmentDetails details) {
        manufacturerSerial = details.manufacturerSerial();
        registrationNumber = details.registrationNumber();
        chassisNumber = details.chassisNumber();
        manufacturer = details.manufacturer();
        model = details.model();
        manufactureYear = details.manufactureYear();
        conditionStatus = details.conditionStatus();
        conditionNotes = details.conditionNotes();
        odometerKm = details.odometerKm();
        engineHours = details.engineHours();
        hoursUsed = details.hoursUsed();
        fuelType = details.fuelType();
        mileageKmPerLitre = details.mileageKmPerLitre();
        fuelConsumptionLitresPerHour = details.fuelConsumptionLitresPerHour();
        lastServiceDate = details.lastServiceDate();
        nextServiceDueDate = details.nextServiceDueDate();
        lastInspectedAt = details.lastInspectedAt();
        updatedAt = Instant.now();
    }

    public Long getSerialId() { return serialId; }
    public String getMachineId() { return machineId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public EquipmentDetails details() {
        return new EquipmentDetails(manufacturerSerial, registrationNumber, chassisNumber, manufacturer,
                model, manufactureYear, conditionStatus, conditionNotes, odometerKm, engineHours, hoursUsed, fuelType,
                mileageKmPerLitre, fuelConsumptionLitresPerHour, lastServiceDate, nextServiceDueDate, lastInspectedAt);
    }
}
