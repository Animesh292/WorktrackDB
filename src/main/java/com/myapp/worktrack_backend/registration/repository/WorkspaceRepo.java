package com.myapp.worktrack_backend.registration.repository;

import com.myapp.worktrack_backend.registration.dto.WorkspaceOverviewDTO;
import com.myapp.worktrack_backend.registration.entity.Workspace;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface WorkspaceRepo extends JpaRepository<Workspace, Integer> {
    public List<Workspace> findByStatusIgnoreCase(String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM Workspace w WHERE w.wId = :id")
    Optional<Workspace> findByIdForUpdate(@Param("id") int id);

    @Query("SELECT COUNT(w) FROM Workspace w WHERE LOWER(w.workspaceName) = LOWER(:name) AND w.wId <> :except")
    long countOthersNamed(@Param("name") String name, @Param("except") int except);

    /** One workspace, or all of them when the id is null. */
    @Query("SELECT new com.myapp.worktrack_backend.registration.dto.WorkspaceOverviewDTO(w.wId, w.workspaceName, w.city, w.state, w.country, w.address, w.headquartersName, w.status, "
            + "(SELECT COUNT(d) FROM Department d WHERE d.departmentwkspc.wId = w.wId), "
            + "(SELECT COUNT(e) FROM Employee e, EmpWorkspace a WHERE a.empWorkspaceId.empId = e.empId AND a.empWorkspaceId.workSpaceId = w.wId AND e.employeeStatus = 'Active' AND e.role = 'Admin'), "
            + "(SELECT COUNT(e) FROM Employee e, EmpWorkspace a WHERE a.empWorkspaceId.empId = e.empId AND a.empWorkspaceId.workSpaceId = w.wId AND e.employeeStatus IN ('Active', 'Suspended')), "
            + "(SELECT COUNT(p) FROM Project p WHERE p.workspace.wId = w.wId AND p.status IN ('DRAFT', 'ACTIVE')))"
            + " FROM Workspace w WHERE :id IS NULL OR w.wId = :id ORDER BY w.workspaceName, w.wId")
    List<WorkspaceOverviewDTO> overview(@Param("id") Integer id);
}
