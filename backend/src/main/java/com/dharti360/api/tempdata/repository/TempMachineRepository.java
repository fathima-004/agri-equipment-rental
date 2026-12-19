package com.dharti360.api.tempdata.repository;

import com.dharti360.api.tempdata.model.TempMachine;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface TempMachineRepository extends JpaRepository<TempMachine, String> {
    List<TempMachine> findByTypeOrderById(String type);
}
