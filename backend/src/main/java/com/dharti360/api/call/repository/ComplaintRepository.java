package com.dharti360.api.call.repository;

import com.dharti360.api.call.model.Complaint;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ComplaintRepository extends JpaRepository<Complaint, Long> {
    Optional<Complaint> findByCallSid(String callSid);
    List<Complaint> findTop100ByOrderByCreatedAtDesc();
}
