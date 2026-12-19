package com.dharti360.api.payment.repository;

import com.dharti360.api.payment.model.ActiveEquipment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface ActiveEquipmentRepository extends JpaRepository<ActiveEquipment, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from ActiveEquipment a where a.id = :id")
    Optional<ActiveEquipment> lock(@Param("id") Long id);
    List<ActiveEquipment> findByStatus(String status);
    List<ActiveEquipment> findByFarmerId(String farmerId);
    Optional<ActiveEquipment> findByBookingId(Long bookingId);
    boolean existsByMachineIdAndStatus(String machineId, String status);
}
