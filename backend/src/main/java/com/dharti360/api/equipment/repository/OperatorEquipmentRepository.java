package com.dharti360.api.equipment.repository;

import com.dharti360.api.equipment.model.OperatorEquipment;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OperatorEquipmentRepository extends JpaRepository<OperatorEquipment, Long> {
    boolean existsByMachineId(String machineId);
}
