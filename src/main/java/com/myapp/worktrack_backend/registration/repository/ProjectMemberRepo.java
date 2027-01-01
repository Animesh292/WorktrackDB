package com.myapp.worktrack_backend.registration.repository;

import com.myapp.worktrack_backend.registration.entity.Employee;
import java.util.Collection;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.myapp.worktrack_backend.registration.entity.ProjectMemberRole;
import com.myapp.worktrack_backend.registration.entity.ProjectMember;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProjectMemberRepo extends JpaRepository<ProjectMember, Long> {

    Page<ProjectMember> findByProjectProjectIdAndStatus(Long projectId, String status, Pageable pageable);

    Optional<ProjectMember> findByProjectProjectIdAndEmployeeEmployeeId(Long projectId, Long employeeId);

    Optional<ProjectMember> findByProjectProjectIdAndEmployeeEmployeeIdAndStatus(Long projectId, Long employeeId, String status);

    boolean existsByProjectProjectIdAndEmployeeEmployeeIdAndStatus(Long projectId, Long employeeId, String status);

    // Reads the column, not a cached entity, so it is current after waiting for the project lock
    @Query("SELECT m.role FROM ProjectMember m WHERE m.project.projectId = :projectId AND m.employee.employeeId = :employeeId AND m.status = 'ACTIVE'")
    Optional<ProjectMemberRole> findActiveRole(@Param("projectId") Long projectId, @Param("employeeId") Long employeeId);

    @Query("SELECT m.employee FROM ProjectMember m WHERE m.project.projectId = :projectId AND m.status = 'ACTIVE' AND m.role IN :roles")
    List<Employee> findActiveEmployees(@Param("projectId") Long projectId, @Param("roles") Collection<ProjectMemberRole> roles);

    // An owner whose employee account is suspended or terminated cannot act, and does not count
    @Query("SELECT COUNT(m) FROM ProjectMember m WHERE m.project.projectId = :projectId AND m.role = com.myapp.worktrack_backend.registration.entity.ProjectMemberRole.OWNER AND m.status = 'ACTIVE' AND m.employee.employeeStatus = 'Active' AND m.id <> :memberId")
    long countOtherActiveOwners(@Param("projectId") Long projectId, @Param("memberId") Long memberId);

    Optional<ProjectMember> findByProjectProjectIdAndEmployeeEmpIdAndStatus(Long projectId, String empId, String status);

    Optional<ProjectMember> findByIdAndProjectProjectId(Long id, Long projectId);

    Page<ProjectMember> findByEmployeeEmployeeIdAndStatus(Long employeeId, String status, Pageable pageable);

    List<ProjectMember> findByEmployeeEmployeeIdAndStatus(Long employeeId, String status);

    long countByEmployeeEmployeeIdAndStatus(Long employeeId, String status);
}
