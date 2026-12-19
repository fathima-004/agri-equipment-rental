package com.dharti360.api.staff.repository;

import com.dharti360.api.staff.model.MaintenanceTask;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MaintenanceRepository extends JpaRepository<MaintenanceTask, Long> {
    List<MaintenanceTask> findByStatus(String status);
    List<MaintenanceTask> findTop50ByStatusOrderByDoneAtDesc(String status);
    boolean existsByMachineIdAndStatus(String machineId, String status);
}
