package com.dharti360.api.equipment.view;

import com.dharti360.api.equipment.model.EquipmentCondition;
import com.dharti360.api.equipment.model.FuelType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record EquipmentDetails(
        String manufacturerSerial, String registrationNumber, String chassisNumber,
        String manufacturer, String model, Integer manufactureYear,
        EquipmentCondition conditionStatus, String conditionNotes,
        BigDecimal odometerKm, BigDecimal engineHours, BigDecimal hoursUsed, FuelType fuelType,
        BigDecimal mileageKmPerLitre, BigDecimal fuelConsumptionLitresPerHour,
        LocalDate lastServiceDate, LocalDate nextServiceDueDate, Instant lastInspectedAt) {}
