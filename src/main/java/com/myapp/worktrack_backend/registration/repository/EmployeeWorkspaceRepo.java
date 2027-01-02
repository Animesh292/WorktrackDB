package com.myapp.worktrack_backend.registration.repository;

import com.myapp.worktrack_backend.registration.dto.MyDepartmentDTO;
import com.myapp.worktrack_backend.registration.entity.EmpWorkspace;
import com.myapp.worktrack_backend.registration.entity.EmpWorkspaceId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface EmployeeWorkspaceRepo extends JpaRepository<EmpWorkspace, EmpWorkspaceId> {
    @Query(value = "select count(*) from emp_workspace where emp_id=:targetId and work_id in (select work_id from emp_workspace where emp_id=:actorId)", nativeQuery = true)
    long isScopeValid(@Param("targetId") String targetId,@Param("actorId") String actorId);
    @Query(value = "select count(*) from emp_workspace ew inner join employee e on e.emp_id=ew.emp_id where ew.dept_id=:deptId and ew.work_id=:workId and e.employee_status in ('Active', 'Suspended')", nativeQuery = true)
    long countWorkDeptEmployees(@Param("deptId") String deptId, @Param("workId") int workId);
    @Query(value = "select count(*) from emp_workspace where emp_id=:deptHeadId and work_id=:workId", nativeQuery = true)
    long getCountOfDeptHeadWorkspaces(@Param("deptHeadId") String deptHeadId, @Param("workId") int workId);

    @Query(value = "select count(*) from emp_workspace where emp_id=:empId and work_id=:workId", nativeQuery = true)
    long isAssignedToWorkspace(@Param("empId") String empId, @Param("workId") int workId);

    @Query(value = "select emp_id from emp_workspace where work_id=:workId and dept_id=:deptId and emp_id in (:empIds)", nativeQuery = true)
    java.util.Set<String> findAssignedAmong(@Param("workId") int workId, @Param("deptId") String deptId, @Param("empIds") java.util.Collection<String> empIds);

    @Query(value = "select count(*) from emp_workspace where emp_id=:empId and work_id=:workId and dept_id=:deptId", nativeQuery = true)
    long isAssignedToWorkspaceAndDepartment(@Param("empId") String empId, @Param("workId") int workId, @Param("deptId") String deptId);

    @Query(value = "select count(*) from emp_workspace ew inner join employee e on e.emp_id=ew.emp_id where ew.work_id=:workId and e.role='Admin' and e.employee_status='Active'", nativeQuery = true)
    long countActiveAdmins(@Param("workId") int workId);

    @Query("SELECT new com.myapp.worktrack_backend.registration.dto.MyDepartmentDTO(d.departmentwkspc.wId, d.workspace.workspaceName, d.departmentwkspc.deptId, d.deptName)"
            + " FROM EmpWorkspace a, Department d WHERE a.empWorkspaceId.empId = :empId"
            + " AND d.departmentwkspc.wId = a.empWorkspaceId.workSpaceId AND d.departmentwkspc.deptId = a.deptId ORDER BY d.departmentwkspc.wId")
    List<MyDepartmentDTO> findDepartmentsOf(@Param("empId") String empId);

    interface Assignment {
        String getEmpId();
        int getWorkspaceId();
        String getWorkspaceName();
        String getDeptId();
        String getDeptName();
    }

    @Query("SELECT a.empWorkspaceId.empId AS empId, d.departmentwkspc.wId AS workspaceId, d.workspace.workspaceName AS workspaceName, d.departmentwkspc.deptId AS deptId, d.deptName AS deptName"
            + " FROM EmpWorkspace a, Department d WHERE a.empWorkspaceId.empId IN :empIds"
            + " AND d.departmentwkspc.wId = a.empWorkspaceId.workSpaceId AND d.departmentwkspc.deptId = a.deptId ORDER BY d.departmentwkspc.wId")
    List<Assignment> findDepartmentsOfAll(@Param("empIds") java.util.Collection<String> empIds);
}

// query for scope -> select count(*) from emp_workspace where targetId=7 and work_id in (select work_id from emp_workspace where ActorId=3);
