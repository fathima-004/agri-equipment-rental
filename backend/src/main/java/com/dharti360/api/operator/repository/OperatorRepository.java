package com.dharti360.api.operator.repository;

import com.dharti360.api.operator.model.Operator;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface OperatorRepository extends JpaRepository<Operator, Long> {
    Optional<Operator> findByAccountId(UUID accountId);
}
