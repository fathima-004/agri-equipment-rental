package com.dharti360.api.equipment.view;

import com.dharti360.api.equipment.model.EquipmentCategory;
import com.dharti360.api.equipment.model.EquipmentCondition;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record NonOperatorEquipmentDetails(
        EquipmentCategory equipmentCategory, String manufacturerSerial, String manufacturer, String model,
        Integer manufactureYear, EquipmentCondition conditionStatus, String conditionNotes, String specifications,
        String compatibilityNotes, BigDecimal hoursUsed, LocalDate lastServiceDate,
        LocalDate nextServiceDueDate, Instant lastInspectedAt) {}
