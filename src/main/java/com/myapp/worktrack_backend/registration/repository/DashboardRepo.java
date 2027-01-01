package com.myapp.worktrack_backend.registration.repository;

import com.myapp.worktrack_backend.registration.dto.ActiveSprintProgressDTO;
import com.myapp.worktrack_backend.registration.dto.DepartmentOverviewDTO;
import com.myapp.worktrack_backend.registration.dto.EmployeeProgressDTO;
import com.myapp.worktrack_backend.registration.entity.Project;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;

/** Overviews with one line per employee, sprint or department, counted and paged by the database. */
public interface DashboardRepo extends Repository<Project, Long> {
    String EMPLOYEE_ITEMS = "(SELECT COUNT(w) FROM WorkItem w WHERE w.assignee = e AND w.project.workspace.wId = :wId AND w.project.deptId = :deptId AND ";
    String DEPARTMENT_ITEMS = "(SELECT COUNT(w) FROM WorkItem w WHERE w.project.workspace.wId = d.departmentwkspc.wId AND w.project.deptId = d.departmentwkspc.deptId AND ";
    String UNFINISHED = "w.status NOT IN ('COMPLETED', 'CANCELLED')" + WorkItemRepo.OPEN_PROJECT;
    String EMPLOYEE_NAMES = " FROM Employee e LEFT JOIN Registration r ON r.regId = e.regId";
    String EMPLOYEES = " WHERE e.employeeStatus IN ('Active', 'Suspended') AND EXISTS (SELECT 1 FROM EmpWorkspace a"
            + " WHERE a.empWorkspaceId.empId = e.empId AND a.empWorkspaceId.workSpaceId = :wId AND a.deptId = :deptId)";
    String SPRINTS = " FROM Sprint s WHERE s.state = 'ACTIVE' AND s.project.workspace.wId = :wId AND s.project.deptId = :deptId";

    @Query(value = "SELECT new com.myapp.worktrack_backend.registration.dto.EmployeeProgressDTO(e.empId, r.firstName, r.lastName, e.role, e.employeeStatus, "
            + EMPLOYEE_ITEMS + UNFINISHED + "), "
            + EMPLOYEE_ITEMS + UNFINISHED + " AND w.status = 'IN_REVIEW'), "
            + EMPLOYEE_ITEMS + UNFINISHED + " AND w.status = 'BLOCKED'), "
            + EMPLOYEE_ITEMS + UNFINISHED + " AND w.dueDate < :today), "
            + EMPLOYEE_ITEMS + "w.status = 'COMPLETED'))" + EMPLOYEE_NAMES + EMPLOYEES + " ORDER BY e.empId",
            countQuery = "SELECT COUNT(e) FROM Employee e" + EMPLOYEES)
    Page<EmployeeProgressDTO> employeeProgress(@Param("wId") int workspaceId, @Param("deptId") String deptId, @Param("today") LocalDate today, Pageable pageable);

    @Query(value = "SELECT new com.myapp.worktrack_backend.registration.dto.ActiveSprintProgressDTO(s.id, s.name, s.endDate, s.project.projectId, s.project.projectKey, s.project.name, "
            + "(SELECT COUNT(w) FROM WorkItem w WHERE w.sprintId = s.id), "
            + "(SELECT COUNT(w) FROM WorkItem w WHERE w.sprintId = s.id AND w.status = 'COMPLETED'), "
            + "(SELECT COUNT(w) FROM WorkItem w WHERE w.sprintId = s.id AND w.status = 'CANCELLED'), "
            + "(SELECT COUNT(w) FROM WorkItem w WHERE w.sprintId = s.id AND w.status = 'BLOCKED'), "
            + "(SELECT COALESCE(SUM(w.estimationPoints), 0L) FROM WorkItem w WHERE w.sprintId = s.id AND w.status <> 'CANCELLED'), "
            + "(SELECT COALESCE(SUM(w.estimationPoints), 0L) FROM WorkItem w WHERE w.sprintId = s.id AND w.status = 'COMPLETED'))"
            + SPRINTS + " ORDER BY s.endDate, s.id",
            countQuery = "SELECT COUNT(s)" + SPRINTS)
    Page<ActiveSprintProgressDTO> activeSprints(@Param("wId") int workspaceId, @Param("deptId") String deptId, Pageable pageable);

    @Query(value = "SELECT new com.myapp.worktrack_backend.registration.dto.DepartmentOverviewDTO("
            + "d.departmentwkspc.wId, d.workspace.workspaceName, d.departmentwkspc.deptId, d.deptName, h.empId, r.firstName, r.lastName, "
            + "(SELECT COUNT(e) FROM Employee e, EmpWorkspace a WHERE a.empWorkspaceId.empId = e.empId AND e.employeeStatus IN ('Active', 'Suspended')"
            + " AND a.empWorkspaceId.workSpaceId = d.departmentwkspc.wId AND a.deptId = d.departmentwkspc.deptId), "
            + "(SELECT COUNT(p) FROM Project p WHERE p.workspace.wId = d.departmentwkspc.wId AND p.deptId = d.departmentwkspc.deptId AND p.status NOT IN ('COMPLETED', 'CANCELLED', 'RETIRED') AND LOWER(d.status) = 'active'), "
            + "(SELECT COUNT(s) FROM Sprint s WHERE s.project.workspace.wId = d.departmentwkspc.wId AND s.project.deptId = d.departmentwkspc.deptId AND s.state = 'ACTIVE'), "
            + DEPARTMENT_ITEMS + UNFINISHED + " AND w.status = 'BLOCKED'), "
            + DEPARTMENT_ITEMS + UNFINISHED + " AND w.dueDate < :today), "
            + DEPARTMENT_ITEMS + UNFINISHED + " AND w.status = 'IN_REVIEW'), d.status, d.capacity, d.budget, "
            + "(SELECT COUNT(p) FROM Project p WHERE p.workspace.wId = d.departmentwkspc.wId AND p.deptId = d.departmentwkspc.deptId AND p.status IN ('DRAFT', 'ACTIVE') AND (d.status IS NULL OR LOWER(d.status) <> 'active')))"
            + " FROM Department d LEFT JOIN d.departmentHead h LEFT JOIN Registration r ON r.regId = h.regId ORDER BY d.departmentwkspc.wId, d.departmentwkspc.deptId",
            countQuery = "SELECT COUNT(d) FROM Department d")
    Page<DepartmentOverviewDTO> departments(@Param("today") LocalDate today, Pageable pageable);
}
