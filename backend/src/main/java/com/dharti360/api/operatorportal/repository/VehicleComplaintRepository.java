package com.dharti360.api.operatorportal.repository;

import com.dharti360.api.operatorportal.model.VehicleComplaint;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface VehicleComplaintRepository extends JpaRepository<VehicleComplaint, Long> {
    List<VehicleComplaint> findTop50ByOperatorIdOrderByCreatedAtDesc(Long operatorId);
}
