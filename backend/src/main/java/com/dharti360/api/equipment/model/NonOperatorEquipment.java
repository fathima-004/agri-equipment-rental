package com.dharti360.api.equipment.model;

import com.dharti360.api.equipment.view.NonOperatorEquipmentDetails;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "non_operator_equipment")
public class NonOperatorEquipment {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "non_operator_equipment_serial")
    @SequenceGenerator(name = "non_operator_equipment_serial", sequenceName = "equipment_serial_sequence", allocationSize = 1)
    @Column(name = "serial_id")
    private Long serialId;

    @Column(nullable = false, unique = true, updatable = false, length = 10)
    private String machineId;

    @Column(nullable = false, updatable = false, length = 40)
    private String equipmentType;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private EquipmentCategory equipmentCategory;

    @Column(unique = true, length = 80)
    private String manufacturerSerial;
    @Column(length = 100)
    private String manufacturer;
    @Column(length = 100)
    private String model;
    private Integer manufactureYear;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private EquipmentCondition conditionStatus;

    @Column(length = 500)
    private String conditionNotes;
    @Column(length = 300)
    private String specifications;
    @Column(length = 200)
    private String compatibilityNotes;

    @Column(precision = 12, scale = 2)
    private BigDecimal hoursUsed;

    private LocalDate lastServiceDate;
    private LocalDate nextServiceDueDate;
    private Instant lastInspectedAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant updatedAt;

    protected NonOperatorEquipment() {}

    public NonOperatorEquipment(String machineId, String equipmentType, EquipmentCategory category) {
        this.machineId = machineId;
        this.equipmentType = equipmentType;
        this.equipmentCategory = category;
        conditionStatus = EquipmentCondition.UNKNOWN;
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    public void update(NonOperatorEquipmentDetails details) {
        equipmentCategory = details.equipmentCategory();
        manufacturerSerial = details.manufacturerSerial();
        manufacturer = details.manufacturer();
        model = details.model();
        manufactureYear = details.manufactureYear();
        conditionStatus = details.conditionStatus();
        conditionNotes = details.conditionNotes();
        specifications = details.specifications();
        compatibilityNotes = details.compatibilityNotes();
        hoursUsed = details.hoursUsed();
        lastServiceDate = details.lastServiceDate();
        nextServiceDueDate = details.nextServiceDueDate();
        lastInspectedAt = details.lastInspectedAt();
        updatedAt = Instant.now();
    }

    public Long getSerialId() { return serialId; }
    public String getMachineId() { return machineId; }
    public String getEquipmentType() { return equipmentType; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public NonOperatorEquipmentDetails details() {
        return new NonOperatorEquipmentDetails(equipmentCategory, manufacturerSerial, manufacturer, model,
                manufactureYear, conditionStatus, conditionNotes, specifications, compatibilityNotes,
                hoursUsed, lastServiceDate, nextServiceDueDate, lastInspectedAt);
    }
}
