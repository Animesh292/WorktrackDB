package com.myapp.worktrack_backend.registration.repository;

import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import java.util.Collection;
import java.util.Optional;
import com.myapp.worktrack_backend.registration.entity.ActivityLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ActivityLogRepo extends JpaRepository<ActivityLog, Long>, JpaSpecificationExecutor<ActivityLog> {

    Optional<ActivityLog> findFirstByEntityTypeAndEntityIdAndActionInOrderByIdDesc(String entityType, Long entityId, Collection<String> actions);

    Page<ActivityLog> findByProjectIdOrderByTimestampDescIdDesc(Long projectId, Pageable pageable);

    Page<ActivityLog> findByProjectIdAndEntityTypeAndEntityIdOrderByTimestampDescIdDesc(Long projectId, String entityType, Long entityId, Pageable pageable);

    Page<ActivityLog> findByProjectIdAndEntityTypeOrderByTimestampDescIdDesc(Long projectId, String entityType, Pageable pageable);
}
