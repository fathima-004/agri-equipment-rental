package com.dharti360.api.operatorportal.repository;

import com.dharti360.api.operatorportal.model.OperatorLeave;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;

public interface OperatorLeaveRepository extends JpaRepository<OperatorLeave, Long> {
    List<OperatorLeave> findByStatusAndLeaveDayBetween(String status, LocalDate from, LocalDate to);
    List<OperatorLeave> findByOperatorIdAndLeaveDayAndStatus(Long operatorId, LocalDate day, String status);
    List<OperatorLeave> findByOperatorIdOrderByLeaveDayDescIdDesc(Long operatorId);
}
