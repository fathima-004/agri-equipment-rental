package com.dharti360.api.equipment.service;

import com.dharti360.api.equipment.model.*;
import com.dharti360.api.equipment.repository.OperatorEquipmentRepository;
import com.dharti360.api.equipment.view.*;
import com.dharti360.api.staff.model.EquipmentType;
import com.dharti360.api.staff.repository.EquipmentTypeRepository;
import com.dharti360.api.tempdata.repository.TempMachineRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.math.*;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class OperatorEquipmentService {
    private final OperatorEquipmentRepository equipment;
    private final TempMachineRepository machines;
    private final EquipmentTypeRepository types;

    public OperatorEquipmentService(OperatorEquipmentRepository equipment, TempMachineRepository machines,
                                    EquipmentTypeRepository types) {
        this.equipment = equipment;
        this.machines = machines;
        this.types = types;
    }

    @Transactional
    public void syncFleet() {
        Set<String> requiringOperator = types.findAll().stream().filter(EquipmentType::isRequiresOperator)
                .map(EquipmentType::getType).collect(Collectors.toSet());
        Set<String> registered = equipment.findAll().stream().map(OperatorEquipment::getMachineId)
                .collect(Collectors.toSet());
        var missing = machines.findAll().stream()
                .filter(machine -> requiringOperator.contains(machine.getType()) && !registered.contains(machine.getId()))
                .map(machine -> new OperatorEquipment(machine.getId())).toList();
        equipment.saveAllAndFlush(missing);
    }

    @Transactional(readOnly = true)
    public List<OperatorEquipmentView> list() {
        Map<String, String> fleet = machines.findAll().stream()
                .collect(Collectors.toMap(machine -> machine.getId(), machine -> machine.getType()));
        return equipment.findAll().stream().sorted(Comparator.comparing(OperatorEquipment::getSerialId))
                .map(unit -> OperatorEquipmentView.from(unit, fleet.get(unit.getMachineId()))).toList();
    }

    @Transactional(readOnly = true)
    public OperatorEquipmentView get(long serialId) { return view(find(serialId)); }

    @Transactional
    public OperatorEquipmentView update(long serialId, EquipmentDetails request) {
        var unit = find(serialId);
        unit.update(validate(request));
        try {
            return view(equipment.saveAndFlush(unit));
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Registration, chassis or manufacturer serial already belongs to another unit.", ex);
        }
    }

    private OperatorEquipment find(long serialId) {
        return equipment.findById(serialId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Operator equipment not found."));
    }

    private OperatorEquipmentView view(OperatorEquipment unit) {
        String type = machines.findById(unit.getMachineId()).orElseThrow().getType();
        return OperatorEquipmentView.from(unit, type);
    }

    private EquipmentDetails validate(EquipmentDetails input) {
        if (input == null || input.conditionStatus() == null) throw bad("Select an equipment condition.");
        Integer year = input.manufactureYear();
        if (year != null && (year < 1900 || year > Year.now().getValue())) throw bad("Enter a valid manufacture year.");
        if (input.lastServiceDate() != null && input.nextServiceDueDate() != null
                && input.nextServiceDueDate().isBefore(input.lastServiceDate())) {
            throw bad("Next service must not be earlier than the last service.");
        }
        return new EquipmentDetails(
                identifier(input.manufacturerSerial(), "manufacturer serial", 80),
                registration(input.registrationNumber()), identifier(input.chassisNumber(), "chassis number", 80),
                text(input.manufacturer(), "manufacturer", 100), text(input.model(), "model", 100), year,
                input.conditionStatus(), text(input.conditionNotes(), "condition notes", 500),
                quantity(input.odometerKm(), 12, true, "odometer"),
                quantity(input.engineHours(), 12, true, "engine hours"), input.fuelType(),
                quantity(input.mileageKmPerLitre(), 8, false, "mileage"),
                quantity(input.fuelConsumptionLitresPerHour(), 8, false, "fuel consumption"),
                input.lastServiceDate(), input.nextServiceDueDate(), input.lastInspectedAt());
    }

    private String registration(String value) {
        if (value == null || value.isBlank()) return null;
        String normalized = value.strip().toUpperCase(Locale.ROOT).replaceAll("[\\s-]", "");
        if (!normalized.matches("[A-Z0-9]{4,20}")) throw bad("Enter a valid vehicle registration number.");
        return normalized;
    }

    private String identifier(String value, String label, int max) {
        String normalized = text(value, label, max);
        if (normalized == null) return null;
        normalized = normalized.toUpperCase(Locale.ROOT);
        if (!normalized.matches("[A-Z0-9./_-]+")) throw bad("Enter a valid " + label + ".");
        return normalized;
    }

    private String text(String value, String label, int max) {
        if (value == null || value.isBlank()) return null;
        String cleaned = value.strip();
        if (cleaned.length() > max) throw bad("The " + label + " is too long.");
        return cleaned;
    }

    private BigDecimal quantity(BigDecimal value, int precision, boolean zeroAllowed, String label) {
        if (value == null) return null;
        if (value.signum() < 0 || (!zeroAllowed && value.signum() == 0)
                || value.compareTo(BigDecimal.TEN.pow(precision - 2)) >= 0) throw bad("Enter a valid " + label + ".");
        try {
            return value.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException ex) {
            throw bad("The " + label + " supports up to two decimal places.");
        }
    }

    private ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
