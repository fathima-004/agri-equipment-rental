package com.dharti360.api.staff.repository;

import com.dharti360.api.staff.model.EquipmentType;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface EquipmentTypeRepository extends JpaRepository<EquipmentType, String> {
    List<EquipmentType> findAllByOrderBySortOrderAsc();
}
