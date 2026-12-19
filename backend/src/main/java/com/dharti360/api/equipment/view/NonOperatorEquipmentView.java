package com.dharti360.api.equipment.view;

import com.dharti360.api.equipment.model.NonOperatorEquipment;
import java.time.Instant;

public record NonOperatorEquipmentView(Long serialId, String machineId, String equipmentType,
                                       NonOperatorEquipmentDetails details, Instant createdAt, Instant updatedAt) {
    public static NonOperatorEquipmentView from(NonOperatorEquipment equipment) {
        return new NonOperatorEquipmentView(equipment.getSerialId(), equipment.getMachineId(),
                equipment.getEquipmentType(), equipment.details(), equipment.getCreatedAt(), equipment.getUpdatedAt());
    }
}
