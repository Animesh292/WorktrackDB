package com.myapp.worktrack_backend.registration.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;
import com.myapp.worktrack_backend.registration.entity.Registration;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Optional;


public interface RegistrationRepo extends JpaRepository<Registration, Integer> {
    boolean existsByWorkEmailAndApplicationStatusIn(String workEmail, Collection<String> applicationStatuses);
    Optional<Registration> findByRegistrationUUID(String regUUID);

    interface PersonName {
        String getFirstName();
        String getLastName();
    }

    /** Only the names: a hand-written row may lack values that the entity needs. */
    @Query("select r.firstName as firstName, r.lastName as lastName from Registration r where r.regId = :regId")
    Optional<PersonName> findName(@Param("regId") int regId);

    // scopedToEmpId null means every workspace and department
    @Query("""
            select r from Registration r where r.applicationStatus = :status
            and (:workspaceId is null or r.workspaceId = :workspaceId)
            and (:departmentId is null or r.departmentId = :departmentId)
            and (:scopedToEmpId is null or exists (select 1 from EmpWorkspace ew
                 where ew.empWorkspaceId.empId = :scopedToEmpId and ew.empWorkspaceId.workSpaceId = r.workspaceId and ew.deptId = r.departmentId))""")
    Page<Registration> findForApprover(@Param("status") String status, @Param("workspaceId") Integer workspaceId,
                                       @Param("departmentId") String departmentId, @Param("scopedToEmpId") String scopedToEmpId, Pageable pageable);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Registration r where r.registrationUUID = :registrationUUID")
    Optional<Registration> findByRegistrationUUIDForUpdate(@Param("registrationUUID") String registrationUUID);
//    public Boolean existsByDepartment(String department);
//    public Boolean existsByWorkspace(String workspace);
}
