package com.dharti360.api.farmerportal.repository;

import com.dharti360.api.farmerportal.model.PortalLink;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PortalLinkRepository extends JpaRepository<PortalLink, Long> {
    boolean existsByTempFarmerId(String tempFarmerId);
}
