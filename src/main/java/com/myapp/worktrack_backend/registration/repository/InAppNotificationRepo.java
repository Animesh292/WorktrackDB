package com.myapp.worktrack_backend.registration.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import com.myapp.worktrack_backend.registration.entity.InAppNotification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface InAppNotificationRepo extends JpaRepository<InAppNotification, Long> {

    Page<InAppNotification> findByRecipientEmployeeIdOrderByIdDesc(Long employeeId, Pageable pageable);

    Page<InAppNotification> findByRecipientEmployeeIdAndIsReadFalseOrderByIdDesc(Long employeeId, Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE InAppNotification n SET n.isRead = true WHERE n.recipient.employeeId = :employeeId AND n.isRead = false")
    void markAllAsRead(@Param("employeeId") Long employeeId);

    long countByRecipientEmployeeIdAndIsReadFalse(Long employeeId);

    Optional<InAppNotification> findByIdAndRecipientEmployeeId(Long id, Long employeeId);
}
