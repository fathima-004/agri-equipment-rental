package com.dharti360.api.farmer.repository;

import com.dharti360.api.farmer.model.Farmer;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface FarmerRepository extends JpaRepository<Farmer, Long> {
    Optional<Farmer> findByAccountId(UUID accountId);
}
