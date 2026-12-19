package com.dharti360.api.call.repository;

import com.dharti360.api.call.model.Callback;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface CallbackRepository extends JpaRepository<Callback, Long> {
    boolean existsBySourceKey(String sourceKey);
    List<Callback> findTop100ByStatusOrderByCreatedAtAsc(String status);
    List<Callback> findTop100ByOrderByCreatedAtDesc();
}
