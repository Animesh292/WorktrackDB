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

    interface Person {
        String getEmpId();
        String getFirstName();
        String getLastName();
    }

    /** Everyone whose employee id is shown in the project: members, also former ones, and whoever created it, reported, was given, commented on or changed something. */
    @Query(nativeQuery = true, value = """
            SELECT e.emp_id AS empId, r.first_name AS firstName, r.last_name AS lastName
            FROM (SELECT created_by_emp_id AS emp_id FROM project WHERE project_id = :projectId
                  UNION SELECT reporter_emp_id FROM work_items WHERE project_id = :projectId
                  UNION SELECT actor_emp_id FROM activity_logs WHERE project_id = :projectId
                  UNION SELECT me.emp_id FROM project_members m JOIN employee me ON me.employee_id = m.employee_id WHERE m.project_id = :projectId
                  UNION SELECT we.emp_id FROM work_items w JOIN employee we ON we.employee_id = w.assignee_id WHERE w.project_id = :projectId
                  UNION SELECT ce.emp_id FROM work_item_comments c JOIN work_items cw ON cw.id = c.work_item_id JOIN employee ce ON ce.employee_id = c.author_id
                        WHERE cw.project_id = :projectId AND c.is_deleted = FALSE) shown
            JOIN employee e ON e.emp_id = shown.emp_id
            LEFT JOIN registration r ON r.reg_id = e.reg_id
            ORDER BY e.emp_id""")
    List<Person> findPeople(@Param("projectId") Long projectId);

    Optional<ProjectMember> findByProjectProjectIdAndEmployeeEmpIdAndStatus(Long projectId, String empId, String status);

    Optional<ProjectMember> findByIdAndProjectProjectId(Long id, Long projectId);

    Page<ProjectMember> findByEmployeeEmployeeIdAndStatus(Long employeeId, String status, Pageable pageable);

    List<ProjectMember> findByEmployeeEmployeeIdAndStatus(Long employeeId, String status);

    long countByEmployeeEmployeeIdAndStatus(Long employeeId, String status);
}
