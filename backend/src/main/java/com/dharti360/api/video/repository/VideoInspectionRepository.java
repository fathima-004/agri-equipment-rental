package com.dharti360.api.video.repository;

import com.dharti360.api.video.model.VideoInspection;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface VideoInspectionRepository extends JpaRepository<VideoInspection, UUID> {
    List<VideoInspection> findByMachineOrderByRecordedAtDesc(String machine);
    List<VideoInspection> findTop100ByOrderByRecordedAtDesc();
}
