package com.dharti360.api.sarpanch.repository;

import com.dharti360.api.sarpanch.model.Sarpanch;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface SarpanchRepository extends JpaRepository<Sarpanch, Long> {
    Optional<Sarpanch> findByAccountId(UUID accountId);
}
