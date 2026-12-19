package com.dharti360.api.admin.repository;

import com.dharti360.api.admin.model.AdminAction;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AdminActionRepository extends JpaRepository<AdminAction, Long> {
    List<AdminAction> findTop300ByOrderByHappenedAtDescIdDesc();
    List<AdminAction> findByActionAndTargetOrderByHappenedAtDescIdDesc(String action, String target);
}
