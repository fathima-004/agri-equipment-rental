package com.dharti360.api.operatorportal.repository;

import com.dharti360.api.operatorportal.model.OperatorJob;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.*;

public interface OperatorJobRepository extends JpaRepository<OperatorJob, Long> {
    List<OperatorJob> findByWorkDayBetween(LocalDate from, LocalDate to);
    List<OperatorJob> findByOperatorIdAndWorkDayBetweenOrderByWorkDayAscStartsAtAsc(Long operatorId, LocalDate from, LocalDate to);
    List<OperatorJob> findByOperatorIdAndWorkDay(Long operatorId, LocalDate day);
    List<OperatorJob> findByOperatorIdOrderByWorkDayDescStartsAtDesc(Long operatorId);
    boolean existsByOperatorIdAndWorkDayBefore(Long operatorId, LocalDate day);
    Optional<OperatorJob> findByBookingId(Long bookingId);
}
