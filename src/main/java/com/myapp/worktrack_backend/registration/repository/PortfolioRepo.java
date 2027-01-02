package com.myapp.worktrack_backend.registration.repository;

import com.myapp.worktrack_backend.registration.dto.ProjectPersonDTO;
import com.myapp.worktrack_backend.registration.entity.Project;
import com.myapp.worktrack_backend.registration.entity.ProjectMemberRole;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/** The figures beside the projects of one page, in one query for all of them. */
public interface PortfolioRepo extends Repository<Project, Long> {

    interface Items {
        Long getProjectId();
        long getTotal();
        long getCompleted();
        long getBlocked();
        long getOverdue();
    }

    interface Team {
        Long getProjectId();
        int getWorkspaceId();
        String getWorkspaceName();
        String getDepartmentName();
        String getDepartmentStatus();
        String getWorkspaceStatus();
        String getLeadEmpId();
        String getLeadFirstName();
        String getLeadLastName();
        long getMembers();
    }

    @Query("""
            SELECT w.project.projectId AS projectId, COUNT(w) AS total,
                   SUM(CASE WHEN w.status = 'COMPLETED' THEN 1L ELSE 0L END) AS completed,
                   SUM(CASE WHEN w.status = 'BLOCKED' THEN 1L ELSE 0L END) AS blocked,
                   SUM(CASE WHEN w.dueDate < :today AND w.status <> 'COMPLETED' THEN 1L ELSE 0L END) AS overdue
            FROM WorkItem w WHERE w.project.projectId IN :ids AND w.status <> 'CANCELLED' GROUP BY w.project.projectId""")
    List<Items> items(@Param("ids") Collection<Long> projectIds, @Param("today") LocalDate today);

    /** The lead is the active OWNER with the lowest member id, and is missing when the project has none. */
    @Query("""
            SELECT p.projectId AS projectId, p.workspace.wId AS workspaceId, p.workspace.workspaceName AS workspaceName,
                   d.deptName AS departmentName, d.status AS departmentStatus, p.workspace.status AS workspaceStatus,
                   e.empId AS leadEmpId, r.firstName AS leadFirstName, r.lastName AS leadLastName,
                   (SELECT COUNT(m) FROM ProjectMember m WHERE m.project = p AND m.status = 'ACTIVE') AS members
            FROM Project p
            LEFT JOIN Department d ON d.departmentwkspc.wId = p.workspace.wId AND d.departmentwkspc.deptId = p.deptId
            LEFT JOIN ProjectMember o ON o.id = (SELECT MIN(f.id) FROM ProjectMember f WHERE f.project = p AND f.status = 'ACTIVE' AND f.role = 'OWNER')
            LEFT JOIN Employee e ON e.employeeId = o.employee.employeeId
            LEFT JOIN Registration r ON r.regId = e.regId
            WHERE p.projectId IN :ids""")
    List<Team> teams(@Param("ids") Collection<Long> projectIds);

    interface MyRole {
        Long getProjectId();
        ProjectMemberRole getRole();
    }

    @Query("SELECT m.project.projectId AS projectId, m.role AS role FROM ProjectMember m"
            + " WHERE m.project.projectId IN :ids AND m.status = 'ACTIVE' AND m.employee.employeeId = :employeeId")
    List<MyRole> roles(@Param("ids") Collection<Long> projectIds, @Param("employeeId") long employeeId);

    @Query("SELECT new com.myapp.worktrack_backend.registration.dto.ProjectPersonDTO(e.empId, r.firstName, r.lastName)"
            + " FROM Employee e LEFT JOIN Registration r ON r.regId = e.regId WHERE e.empId IN :ids")
    List<ProjectPersonDTO> people(@Param("ids") Collection<String> empIds);
}
