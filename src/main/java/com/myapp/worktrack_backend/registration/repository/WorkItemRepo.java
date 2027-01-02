package com.myapp.worktrack_backend.registration.repository;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.domain.Specification;
import com.myapp.worktrack_backend.registration.entity.WorkItem;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface WorkItemRepo extends JpaRepository<WorkItem, Long>, JpaSpecificationExecutor<WorkItem> {

    /** A project in use: not closed, not retired, and its department and workspace are active. The same rule as ProjectScope.openOnly(). */
    String IN_USE = ".status NOT IN ('COMPLETED', 'CANCELLED', 'RETIRED') AND NOT EXISTS (SELECT 1 FROM Department off"
            + " WHERE off.departmentwkspc.wId = ";

    /** Nothing can be done about items in other projects, so they are neither blocked nor overdue nor waiting. */
    String OPEN_PROJECT = " AND w.project" + IN_USE + "w.project.workspace.wId AND off.departmentwkspc.deptId = w.project.deptId AND (off.status IS NULL OR LOWER(off.status) <> 'active' OR off.workspace.status IS NULL OR LOWER(off.workspace.status) <> 'active'))";

    /** The same rule as ProjectPermissionService, for the employee :empId. */
    String VISIBLE = " AND (EXISTS (SELECT 1 FROM ProjectMember m WHERE m.project = w.project AND m.employee.empId = :empId AND m.status = 'ACTIVE')"
            + " OR EXISTS (SELECT 1 FROM Employee e WHERE e.empId = :empId AND (e.role = 'Super-Admin' OR (e.role = 'Admin' AND EXISTS ("
            + "SELECT 1 FROM EmpWorkspace a WHERE a.empWorkspaceId.empId = :empId AND a.empWorkspaceId.workSpaceId = w.project.workspace.wId AND a.deptId = w.project.deptId)))))";

    @Override
    @EntityGraph(attributePaths = {"project", "assignee", "parent"})
    Page<WorkItem> findAll(Specification<WorkItem> specification, Pageable pageable);

    Optional<WorkItem> findByIdAndProjectProjectId(Long id, Long projectId);

    Optional<WorkItem> findByProjectProjectIdAndItemKey(Long projectId, String itemKey);

    Page<WorkItem> findByProjectProjectId(Long projectId, Pageable pageable);

    Page<WorkItem> findByProjectProjectIdAndSprintIdIsNull(Long projectId, Pageable pageable);

    Page<WorkItem> findByProjectProjectIdAndSprintId(Long projectId, Long sprintId, Pageable pageable);

    List<WorkItem> findByProjectProjectIdAndSprintId(Long projectId, Long sprintId);

    List<WorkItem> findByParentId(Long parentId);

    List<WorkItem> findByProjectProjectIdAndAssigneeEmployeeIdAndStatusNotIn(Long projectId, Long employeeId, List<com.myapp.worktrack_backend.registration.entity.WorkItemStatus> finishedStatuses);

    @Query("SELECT coalesce(max(w.boardPosition), 0) FROM WorkItem w WHERE w.project.projectId = :projectId")
    long findMaxBoardPositionByProjectId(@Param("projectId") Long projectId);

    interface Place {
        Long getId();
        long getPosition();
    }

    @Query("SELECT w.id AS id, w.boardPosition AS position FROM WorkItem w WHERE w.project.projectId = :projectId ORDER BY w.boardPosition, w.itemNumber")
    List<Place> findPlaces(@Param("projectId") Long projectId);

    /** Written directly, so that arranging cards does not count as a change of the item (updatedAt). */
    @org.springframework.data.jpa.repository.Modifying
    @Query("UPDATE WorkItem w SET w.boardPosition = :position WHERE w.id = :id")
    void setBoardPosition(@Param("id") Long id, @Param("position") long position);

    interface Parts {
        Long getParentId();
        long getTotal();
        long getDone();
    }

    /** Cancelled parts do not count. */
    @Query("SELECT w.parent.id AS parentId, COUNT(w) AS total, SUM(CASE WHEN w.status = 'COMPLETED' THEN 1 ELSE 0 END) AS done FROM WorkItem w WHERE w.parent.id IN :parentIds AND w.status <> 'CANCELLED' GROUP BY w.parent.id")
    List<Parts> countParts(@Param("parentIds") List<Long> parentIds);

    @Query("SELECT coalesce(max(w.itemNumber), 0) FROM WorkItem w WHERE w.project.projectId = :projectId")
    int findMaxItemNumberByProjectId(@Param("projectId") Long projectId);

    @Query("SELECT w.status as status, COUNT(w) as count FROM WorkItem w WHERE w.project.projectId = :projectId GROUP BY w.status")
    List<com.myapp.worktrack_backend.registration.repository.projection.StatusCountProjection> countByProjectGroupedByStatus(@Param("projectId") Long projectId);

    @Query("SELECT w.type as type, COUNT(w) as count FROM WorkItem w WHERE w.project.projectId = :projectId GROUP BY w.type")
    List<com.myapp.worktrack_backend.registration.repository.projection.TypeCountProjection> countByProjectGroupedByType(@Param("projectId") Long projectId);

    @Query("SELECT w.status as status, COUNT(w) as count FROM WorkItem w WHERE w.project.workspace.wId = :wId AND w.project.deptId = :deptId GROUP BY w.status")
    List<com.myapp.worktrack_backend.registration.repository.projection.StatusCountProjection> countByDepartmentGroupedByStatus(@Param("wId") int wId, @Param("deptId") String deptId);

    @Query("SELECT w.assignee.empId as assigneeEmpId, COUNT(w) as count FROM WorkItem w WHERE w.project.workspace.wId = :wId AND w.project.deptId = :deptId AND w.assignee IS NOT NULL GROUP BY w.assignee.empId")
    List<com.myapp.worktrack_backend.registration.repository.projection.AssigneeCountProjection> countWorkloadByDepartment(@Param("wId") int wId, @Param("deptId") String deptId);

    /** Finished items count wherever they are, unfinished ones only where somebody can work on them, as in the lists. */
    @Query("SELECT w.status as status, COUNT(w) as count FROM WorkItem w WHERE w.assignee.empId = :empId AND (w.status IN ('COMPLETED', 'CANCELLED') OR (w.status IS NOT NULL" + OPEN_PROJECT + "))" + VISIBLE + " GROUP BY w.status")
    List<com.myapp.worktrack_backend.registration.repository.projection.StatusCountProjection> countByAssigneeGroupedByStatus(@Param("empId") String empId);

    @Query("SELECT COUNT(w) FROM WorkItem w WHERE w.reporterEmpId = :empId" + VISIBLE)
    long countByReporterEmpId(@Param("empId") String reporterEmpId);

    @Query("SELECT coalesce(SUM(w.estimationPoints), 0) FROM WorkItem w WHERE w.project.projectId = :projectId")
    Long sumEstimationPointsByProjectId(@Param("projectId") Long projectId);

    @Query("SELECT coalesce(SUM(w.estimationPoints), 0) FROM WorkItem w WHERE w.project.projectId = :projectId AND w.status = 'COMPLETED'")
    Long sumCompletedEstimationPointsByProjectId(@Param("projectId") Long projectId);

    @Query("SELECT COUNT(w) FROM WorkItem w WHERE w.dueDate < :date AND w.status NOT IN :finishedStatuses" + OPEN_PROJECT)
    long countByDueDateBeforeAndStatusNotIn(@Param("date") java.time.LocalDate date, @Param("finishedStatuses") List<com.myapp.worktrack_backend.registration.entity.WorkItemStatus> finishedStatuses);

    @Query("SELECT COUNT(w) FROM WorkItem w WHERE w.status = :status" + OPEN_PROJECT)
    long countByStatus(@Param("status") com.myapp.worktrack_backend.registration.entity.WorkItemStatus status);

    @Query("SELECT COUNT(w) FROM WorkItem w WHERE w.project.workspace.wId = :wId AND w.project.deptId = :deptId AND w.status = :status" + OPEN_PROJECT)
    long countByProjectWorkspaceWIdAndProjectDeptIdAndStatus(@Param("wId") int wId, @Param("deptId") String deptId, @Param("status") com.myapp.worktrack_backend.registration.entity.WorkItemStatus status);

    @Query("SELECT COUNT(w) FROM WorkItem w WHERE w.project.workspace.wId = :wId AND w.project.deptId = :deptId AND w.dueDate < :date AND w.status NOT IN :finishedStatuses" + OPEN_PROJECT)
    long countByProjectWorkspaceWIdAndProjectDeptIdAndDueDateBeforeAndStatusNotIn(@Param("wId") int wId, @Param("deptId") String deptId, @Param("date") java.time.LocalDate date, @Param("finishedStatuses") List<com.myapp.worktrack_backend.registration.entity.WorkItemStatus> finishedStatuses);

    @Query("SELECT COUNT(w) FROM WorkItem w WHERE w.assignee.empId = :empId AND w.dueDate < :date AND w.status NOT IN :finishedStatuses" + OPEN_PROJECT + VISIBLE)
    long countByAssigneeEmpIdAndDueDateBeforeAndStatusNotIn(@Param("empId") String empId, @Param("date") java.time.LocalDate date, @Param("finishedStatuses") List<com.myapp.worktrack_backend.registration.entity.WorkItemStatus> finishedStatuses);

    @Query("SELECT COUNT(w) FROM WorkItem w WHERE w.assignee.empId = :empId AND w.status = :status" + OPEN_PROJECT + VISIBLE)
    long countByAssigneeEmpIdAndStatus(@Param("empId") String empId, @Param("status") com.myapp.worktrack_backend.registration.entity.WorkItemStatus status);

    @Query("SELECT COUNT(w) FROM WorkItem w, Sprint s WHERE w.sprintId = s.id AND s.state = com.myapp.worktrack_backend.registration.entity.SprintState.ACTIVE AND w.assignee.empId = :empId AND w.project.projectId IN (SELECT pm.project.projectId FROM ProjectMember pm WHERE pm.employee.employeeId = :employeeId AND pm.status = 'ACTIVE')")
    long countActiveSprintItemsForStaff(@Param("empId") String empId, @Param("employeeId") Long employeeId);
}
