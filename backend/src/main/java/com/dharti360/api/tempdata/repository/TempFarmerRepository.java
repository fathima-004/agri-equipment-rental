package com.dharti360.api.tempdata.repository;

import com.dharti360.api.tempdata.model.TempFarmer;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TempFarmerRepository extends JpaRepository<TempFarmer, String> {}
