package com.myapp.worktrack_backend.registration.repository;

import com.myapp.worktrack_backend.registration.entity.Project;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

// Queries on Workspace.wId are written out: Spring Data derives the property name "WId" from the Lombok
// getter getWId(), which Hibernate cannot resolve, so derived "...WorkspaceWId..." queries fail at runtime.
public interface ProjectRepo extends JpaRepository<Project, Long> {

    /** All projects in a specific department within a workspace — for Admin/HOD scope */
    @Query("SELECT p FROM Project p WHERE p.workspace.wId = :workspaceId AND p.deptId = :deptId")
    Page<Project> findByWorkspaceWIdAndDeptId(@Param("workspaceId") int workspaceId, @Param("deptId") String deptId, Pageable pageable);

    /** All projects across a workspace — for Super-Admin workspace-level view */
    @Query("SELECT p FROM Project p WHERE p.workspace.wId = :workspaceId")
    Page<Project> findByWorkspaceWId(@Param("workspaceId") int workspaceId, Pageable pageable);

    /** Check if a project key already exists in the same workspace+department scope */
    @Query("SELECT COUNT(p) > 0 FROM Project p WHERE p.projectKey = :projectKey AND p.workspace.wId = :workspaceId AND p.deptId = :deptId")
    boolean existsByProjectKeyAndWorkspaceWIdAndDeptId(@Param("projectKey") String projectKey, @Param("workspaceId") int workspaceId, @Param("deptId") String deptId);

    /** The keys of a department that start like this. An underscore in the prefix matches more, which does no harm. */
    @Query("SELECT p.projectKey FROM Project p WHERE p.workspace.wId = :workspaceId AND p.deptId = :deptId AND UPPER(p.projectKey) LIKE CONCAT(:prefix, '%')")
    List<String> findKeysStartingWith(@Param("prefix") String prefix, @Param("workspaceId") int workspaceId, @Param("deptId") String deptId);

    /** All projects a specific employee created — useful for dashboards */
    @Query(value = "SELECT p AS project, m.role AS role FROM Project p JOIN ProjectMember m ON m.project = p WHERE m.employee.employeeId = :employeeId AND m.status = 'ACTIVE' AND (:status IS NULL OR p.status = :status)",
            countQuery = "SELECT COUNT(p) FROM Project p JOIN ProjectMember m ON m.project = p WHERE m.employee.employeeId = :employeeId AND m.status = 'ACTIVE' AND (:status IS NULL OR p.status = :status)")
    Page<com.myapp.worktrack_backend.registration.repository.projection.MyProjectProjection> findMyProjects(@Param("employeeId") Long employeeId, @Param("status") String status, Pageable pageable);

    List<Project> findByCreatedByEmpId(String empId);

    /**
     * Projects visible to a staff member — only those in which they are a member.
     * Phase 3 (ProjectMember) will add the join. This query is a placeholder
     * that will be replaced when ProjectMember entity is introduced.
     * For now returns empty — Staff project visibility is gated in service layer.
     */
    @Query("SELECT p FROM Project p WHERE p.workspace.wId = :workspaceId AND p.deptId = :deptId AND p.status != 'CANCELLED'")
    List<Project> findActiveProjectsByWorkspaceAndDept(
            @Param("workspaceId") int workspaceId,
            @Param("deptId") String deptId);

    @Query("SELECT p.status as status, COUNT(p) as count FROM Project p GROUP BY p.status")
    List<com.myapp.worktrack_backend.registration.repository.projection.StatusCountProjection> countAllGroupedByStatus();

    @Query("SELECT p.status as status, COUNT(p) as count FROM Project p WHERE p.workspace.wId = :wId AND p.deptId = :deptId GROUP BY p.status")
    List<com.myapp.worktrack_backend.registration.repository.projection.StatusCountProjection> countByDeptGroupedByStatus(@Param("wId") int wId, @Param("deptId") String deptId);

    @Query("SELECT COUNT(p) FROM Project p WHERE p.workspace.wId = :workspaceId AND p.deptId = :deptId")
    long countByWorkspaceWIdAndDeptId(@Param("workspaceId") int workspaceId, @Param("deptId") String deptId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Project p WHERE p.projectId = :id")
    java.util.Optional<Project> findByIdForUpdate(@Param("id") Long id);
}
