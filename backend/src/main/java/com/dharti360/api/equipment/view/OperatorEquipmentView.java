package com.dharti360.api.equipment.view;

import com.dharti360.api.equipment.model.OperatorEquipment;
import java.time.Instant;

public record OperatorEquipmentView(Long serialId, String machineId, String equipmentType,
                                    EquipmentDetails details, Instant createdAt, Instant updatedAt) {
    public static OperatorEquipmentView from(OperatorEquipment equipment, String type) {
        return new OperatorEquipmentView(equipment.getSerialId(), equipment.getMachineId(), type,
                equipment.details(), equipment.getCreatedAt(), equipment.getUpdatedAt());
    }
}
