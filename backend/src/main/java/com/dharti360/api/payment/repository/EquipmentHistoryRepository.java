package com.dharti360.api.payment.repository;

import com.dharti360.api.payment.model.EquipmentHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface EquipmentHistoryRepository extends JpaRepository<EquipmentHistory, Long> {
    List<EquipmentHistory> findTop300ByOrderByReturnedAtDesc();
    List<EquipmentHistory> findByFarmerIdOrderByReturnedAtDesc(String farmerId);
    List<EquipmentHistory> findByOrderIdIn(Collection<Long> orderIds);
}
