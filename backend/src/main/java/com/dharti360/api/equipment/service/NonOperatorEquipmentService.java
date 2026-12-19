package com.dharti360.api.equipment.service;

import com.dharti360.api.equipment.model.*;
import com.dharti360.api.equipment.repository.NonOperatorEquipmentRepository;
import com.dharti360.api.equipment.view.*;
import com.dharti360.api.staff.model.EquipmentType;
import com.dharti360.api.staff.repository.EquipmentTypeRepository;
import com.dharti360.api.tempdata.repository.TempMachineRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.Year;
import java.util.*;
import java.util.stream.Collectors;
import static com.dharti360.api.equipment.service.EquipmentValidation.*;

@Service
public class NonOperatorEquipmentService {
    private final NonOperatorEquipmentRepository equipment;
    private final TempMachineRepository machines;
    private final EquipmentTypeRepository types;

    public NonOperatorEquipmentService(NonOperatorEquipmentRepository equipment, TempMachineRepository machines,
                                       EquipmentTypeRepository types) {
        this.equipment = equipment;
        this.machines = machines;
        this.types = types;
    }

    @Transactional
    public void syncFleet() {
        Set<String> eligibleTypes = types.findAll().stream().filter(type -> !type.isRequiresOperator())
                .map(EquipmentType::getType).collect(Collectors.toSet());
        Set<String> registered = equipment.findAll().stream().map(NonOperatorEquipment::getMachineId)
                .collect(Collectors.toSet());
        var missing = machines.findAll().stream()
                .filter(machine -> eligibleTypes.contains(machine.getType()) && !registered.contains(machine.getId()))
                .map(machine -> new NonOperatorEquipment(machine.getId(), machine.getType(), category(machine.getType())))
                .toList();
        equipment.saveAllAndFlush(missing);
    }

    private EquipmentCategory category(String type) {
        return switch (type) {
            case "Seed drill", "Straw reaper" -> EquipmentCategory.ATTACHMENT;
            default -> EquipmentCategory.OTHER;
        };
    }

    @Transactional(readOnly = true)
    public List<NonOperatorEquipmentView> list() {
        return equipment.findAll().stream().sorted(Comparator.comparing(NonOperatorEquipment::getSerialId))
                .map(NonOperatorEquipmentView::from).toList();
    }

    @Transactional(readOnly = true)
    public NonOperatorEquipmentView get(long serialId) {
        return NonOperatorEquipmentView.from(find(serialId));
    }

    @Transactional
    public NonOperatorEquipmentView update(long serialId, NonOperatorEquipmentDetails input) {
        var unit = find(serialId);
        unit.update(validate(input));
        try {
            return NonOperatorEquipmentView.from(equipment.saveAndFlush(unit));
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Manufacturer serial already belongs to another unit.", ex);
        }
    }

    private NonOperatorEquipment find(long serialId) {
        return equipment.findById(serialId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Non-operator equipment not found."));
    }

    private NonOperatorEquipmentDetails validate(NonOperatorEquipmentDetails input) {
        if (input == null || input.conditionStatus() == null || input.equipmentCategory() == null) {
            throw bad("Select an equipment category and condition.");
        }
        Integer year = input.manufactureYear();
        if (year != null && (year < 1900 || year > Year.now().getValue())) throw bad("Enter a valid manufacture year.");
        if (input.lastServiceDate() != null && input.nextServiceDueDate() != null
                && input.nextServiceDueDate().isBefore(input.lastServiceDate())) {
            throw bad("Next service must not be earlier than the last service.");
        }
        return new NonOperatorEquipmentDetails(input.equipmentCategory(),
                identifier(input.manufacturerSerial(), "manufacturer serial", 80),
                text(input.manufacturer(), "manufacturer", 100), text(input.model(), "model", 100), year,
                input.conditionStatus(), text(input.conditionNotes(), "condition notes", 500),
                text(input.specifications(), "specifications", 300),
                text(input.compatibilityNotes(), "compatibility notes", 200),
                quantity(input.hoursUsed(), 12, true, "hours used"),
                input.lastServiceDate(), input.nextServiceDueDate(), input.lastInspectedAt());
    }
}
