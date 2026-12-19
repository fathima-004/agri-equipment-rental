package com.dharti360.api.farmerportal.repository;

import com.dharti360.api.call.model.Complaint;
import org.springframework.data.repository.Repository;
import java.util.List;

/** The signed-in farmer's own complaints (the table belongs to the call module). */
public interface PortalComplaintQueries extends Repository<Complaint, Long> {
    List<Complaint> findTop50ByFarmerIdOrderByCreatedAtDesc(String farmerId);
}
