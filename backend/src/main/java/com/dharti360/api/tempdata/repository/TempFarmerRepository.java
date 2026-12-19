package com.dharti360.api.tempdata.repository;

import com.dharti360.api.tempdata.model.TempFarmer;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface TempFarmerRepository extends JpaRepository<TempFarmer, String> {
    Optional<TempFarmer> findByAppFarmerId(Long appFarmerId);
}
