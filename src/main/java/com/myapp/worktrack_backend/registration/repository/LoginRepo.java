package com.myapp.worktrack_backend.registration.repository;

import com.myapp.worktrack_backend.registration.entity.Login;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface LoginRepo extends JpaRepository<Login, Integer> {
    boolean existsByWorkEmail(String workEmail);
    Optional<Login> findByWorkEmail(String workEmail);
    Optional<Login> findByEmployeeEmployeeId(Long employeeId);

    /** Two changes of one password happen one after the other, so that an old password cannot undo a reset. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM Login l WHERE l.employee.employeeId = :employeeId")
    Optional<Login> findByEmployeeIdForUpdate(@Param("employeeId") Long employeeId);
}
