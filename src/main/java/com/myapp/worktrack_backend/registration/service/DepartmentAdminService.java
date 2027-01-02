package com.myapp.worktrack_backend.registration.service;

import com.myapp.worktrack_backend.registration.auth.AuthenticatedEmployeeDetails;
import com.myapp.worktrack_backend.registration.dto.DepartmentResponseDTO;
import com.myapp.worktrack_backend.registration.entity.Department;
import com.myapp.worktrack_backend.registration.entity.DepartmentWorkspace;
import com.myapp.worktrack_backend.registration.entity.Employee;
import com.myapp.worktrack_backend.registration.entity.Workspace;
import com.myapp.worktrack_backend.registration.exceptionhandler.*;
import com.myapp.worktrack_backend.registration.repository.DepartmentRepo;
import com.myapp.worktrack_backend.registration.repository.EmployeeRepo;
import com.myapp.worktrack_backend.registration.repository.EmployeeWorkspaceRepo;
import com.myapp.worktrack_backend.registration.repository.WorkspaceRepo;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import com.myapp.worktrack_backend.registration.dto.CreateDepartmentRequestDTO;
import com.myapp.worktrack_backend.registration.dto.SaveDepartmentRequestDTO;
import com.myapp.worktrack_backend.registration.event.Changes;
import com.myapp.worktrack_backend.registration.exceptionhandler.DuplicateDepartmentException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Objects;

/**
 * Service for Super-Admin department management operations:
 * - Creating a department, changing its settings, making it inactive and active again
 * - Assigning / clearing a Department Head (HOD)
 *
 * HOD eligibility rules (spec section 5):
 *   - Must be an existing, Active employee
 *   - Must have the Admin system role
 *   - Must be assigned to the same workspace as the department
 *   - Appointment is department-specific
 *
 * Only a Super-Admin (temporary or permanent) may assign the HOD.
 */
@Service
public class DepartmentAdminService {

    private final DepartmentRepo departmentRepo;
    private final WorkspaceRepo workspaceRepo;
    private final EmployeeRepo employeeRepo;
    private final EmployeeWorkspaceRepo employeeWorkspaceRepo;
    private final AuthenticatedEmployeeDetails authEmpDetails;
    private final ProjectActivity activity;

    public DepartmentAdminService(DepartmentRepo departmentRepo,
                                  WorkspaceRepo workspaceRepo,
                                  EmployeeRepo employeeRepo,
                                  EmployeeWorkspaceRepo employeeWorkspaceRepo,
                                  AuthenticatedEmployeeDetails authEmpDetails,
                                  ProjectActivity activity) {
        this.departmentRepo = departmentRepo;
        this.workspaceRepo = workspaceRepo;
        this.employeeRepo = employeeRepo;
        this.employeeWorkspaceRepo = employeeWorkspaceRepo;
        this.authEmpDetails = authEmpDetails;
        this.activity = activity;
    }

    /**
     * Assigns an eligible employee as Department Head for the given department.
     *
     * @param workspaceId workspace of the department
     * @param deptId      department string ID (e.g. "D001")
     * @param hodEmpId    business empId of the employee to appoint as HOD
     */
    @Transactional
    public DepartmentResponseDTO assignDepartmentHead(int workspaceId, String deptId, String hodEmpId) {
        // 1. Verify actor is an active Super-Admin
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        if (!"Super-Admin".equals(actor.getRole())) {
            throw new AccessDeniedException("Only a Super-Admin can assign a Department Head");
        }

        // 2. Resolve workspace
        Workspace workspace = workspaceRepo.findById(workspaceId)
                .orElseThrow(() -> new WorkspaceNotFound("Workspace not found"));
        if (!"Active".equalsIgnoreCase(workspace.getStatus())) {
            throw new WorkspaceIsInactiveException("Workspace is inactive");
        }

        // 3. Resolve department (with write lock to prevent concurrent modification)
        DepartmentWorkspace dw = new DepartmentWorkspace();
        dw.setWId(workspaceId);
        dw.setDeptId(deptId);
        Department department = departmentRepo.findByIdForUpdate(dw)
                .orElseThrow(() -> new DepartmentNotFoundException("Department not found"));

        // 4. Resolve the HOD candidate
        Employee hodCandidate = employeeRepo.findByEmpId(hodEmpId)
                .orElseThrow(() -> new EmployeeNotFoundException("Candidate employee not found: " + hodEmpId));

        // 5. Validate HOD eligibility
        validateHodEligibility(hodCandidate, workspaceId);

        // 6. Assign and persist
        changeHead(actor, department, hodCandidate);

        return toDepartmentResponseDTO(department);
    }

    /**
     * Clears the Department Head from a department.
     * Only a Super-Admin may perform this action.
     */
    @Transactional
    public DepartmentResponseDTO clearDepartmentHead(int workspaceId, String deptId) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        if (!"Super-Admin".equals(actor.getRole())) {
            throw new AccessDeniedException("Only a Super-Admin can clear a Department Head");
        }

        Workspace workspace = workspaceRepo.findById(workspaceId)
                .orElseThrow(() -> new WorkspaceNotFound("Workspace not found"));

        DepartmentWorkspace dw = new DepartmentWorkspace();
        dw.setWId(workspaceId);
        dw.setDeptId(deptId);
        Department department = departmentRepo.findByIdForUpdate(dw)
                .orElseThrow(() -> new DepartmentNotFoundException("Department not found"));

        changeHead(actor, department, null);
        return toDepartmentResponseDTO(department);
    }

    // ── Settings ───────────────────────────────────────────────────────────────

    /** A new department is active, but nobody can be approved for it until it has a head. */
    @Transactional
    public DepartmentResponseDTO createDepartment(int workspaceId, CreateDepartmentRequestDTO request) {
        Employee actor = superAdmin();
        Workspace workspace = workspaceRepo.findById(workspaceId)
                .orElseThrow(() -> new WorkspaceNotFound("Workspace not found"));
        if (!"Active".equalsIgnoreCase(workspace.getStatus())) {
            throw new WorkspaceIsInactiveException("Workspace is inactive");
        }
        DepartmentWorkspace id = id(workspaceId, request.deptId());
        if (departmentRepo.existsById(id)) {
            throw new DuplicateDepartmentException("Department code '" + request.deptId() + "' already exists in this workspace");
        }
        Department department = new Department();
        department.setDepartmentwkspc(id);
        department.setWorkspace(workspace);
        department.setDeptName(request.settings().deptName().trim());
        department.setCapacity(request.settings().capacity());
        department.setBudget(request.settings().budget());
        department.setStatus("Active");
        departmentRepo.save(department);
        record(actor, department, "DEPARTMENT_CREATED", "created department " + name(department), null, "Active");
        return toDepartmentResponseDTO(department);
    }

    // READ_COMMITTED: the people are counted after the lock is granted, as in an approval
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DepartmentResponseDTO updateDepartment(int workspaceId, String deptId, SaveDepartmentRequestDTO request) {
        Employee actor = superAdmin();
        Department department = lock(workspaceId, deptId);
        long people = employeeWorkspaceRepo.countWorkDeptEmployees(deptId, workspaceId);
        if (request.capacity() < people) {
            throw new IllegalArgumentException("Capacity must be at least " + people + ", because that many people work in this department");
        }
        Changes changes = new Changes()
                .add("name", department.getDeptName(), request.deptName().trim())
                .add("capacity", department.getCapacity(), request.capacity())
                .add("budget", money(department.getBudget()), money(request.budget()));
        if (!changes.isEmpty()) {
            department.setDeptName(request.deptName().trim());
            department.setCapacity(request.capacity());
            department.setBudget(request.budget());
            departmentRepo.save(department);
            record(actor, department, "DEPARTMENT_UPDATED", "changed " + changes.fields() + " of department " + name(department), changes.oldValues(), changes.newValues());
        }
        return toDepartmentResponseDTO(department);
    }

    /** The projects of an inactive department can only be read, and nobody can register for it. Nothing is deleted. */
    @Transactional
    public DepartmentResponseDTO changeStatus(int workspaceId, String deptId, String newStatus) {
        Employee actor = superAdmin();
        Department department = lock(workspaceId, deptId);
        String oldStatus = "Active".equalsIgnoreCase(department.getStatus()) ? "Active" : "Inactive";
        if (!oldStatus.equals(newStatus)) {
            department.setStatus(newStatus);
            departmentRepo.save(department);
            record(actor, department, "DEPARTMENT_STATUS_CHANGED", "made department " + name(department) + " " + newStatus.toLowerCase(Locale.ROOT), oldStatus, newStatus);
        }
        return toDepartmentResponseDTO(department);
    }

    // ── Helpers ────────────────────────────────────────────────────────────────

    private Employee superAdmin() {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        if (!"Super-Admin".equals(actor.getRole())) {
            throw new AccessDeniedException("Only a Super-Admin can manage departments");
        }
        return actor;
    }

    private static DepartmentWorkspace id(int workspaceId, String deptId) {
        DepartmentWorkspace id = new DepartmentWorkspace();
        id.setWId(workspaceId);
        id.setDeptId(deptId);
        return id;
    }

    private Department lock(int workspaceId, String deptId) {
        return departmentRepo.findByIdForUpdate(id(workspaceId, deptId))
                .orElseThrow(() -> new DepartmentNotFoundException("Department not found"));
    }

    /** For a new Admin. The caller has checked the actor and holds the lock of the department. */
    void appoint(Employee actor, Department department, Employee head) {
        validateHodEligibility(head, department.getDepartmentwkspc().getWId());
        changeHead(actor, department, head);
    }

    private void changeHead(Employee actor, Department department, Employee head) {
        String from = department.getDepartmentHead() == null ? null : department.getDepartmentHead().getEmpId();
        String to = head == null ? null : head.getEmpId();
        if (!Objects.equals(from, to)) {
            department.setDepartmentHead(head);
            departmentRepo.save(department);
            record(actor, department, "DEPARTMENT_HEAD_CHANGED", head == null ? "removed the head of department " + name(department)
                    : "made " + to + " head of department " + name(department), from, to);
        }
    }

    private void record(Employee actor, Department department, String action, String description, String oldValue, String newValue) {
        DepartmentWorkspace id = department.getDepartmentwkspc();
        activity.recordInDepartment(id.getWId(), id.getDeptId(), ProjectActivity.DEPARTMENT, 0L, action, actor, description, oldValue, newValue);
    }

    private static String name(Department department) {
        return department.getDeptName() == null ? department.getDepartmentwkspc().getDeptId() : department.getDeptName();
    }

    /** 100 and 100.00 are the same budget. */
    static String money(BigDecimal amount) {
        return amount == null ? null : amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private void validateHodEligibility(Employee candidate, int workspaceId) {
        // Must be Active
        if (!"Active".equals(candidate.getEmployeeStatus())) {
            throw new DepartmentHeadInEligible(
                    "HOD candidate must be Active. Current status: " + candidate.getEmployeeStatus());
        }
        // Must have Admin role
        if (!"Admin".equals(candidate.getRole())) {
            throw new DepartmentHeadInEligible(
                    "HOD candidate must have Admin role. Current role: " + candidate.getRole());
        }
        // Must be assigned to the same workspace
        long workspaceAssignmentCount = employeeWorkspaceRepo
                .isAssignedToWorkspace(candidate.getEmpId(), workspaceId);
        if (workspaceAssignmentCount == 0) {
            throw new DepartmentHeadInEligible(
                    "HOD candidate is not assigned to workspace " + workspaceId);
        }
    }

    private DepartmentResponseDTO toDepartmentResponseDTO(Department dept) {
        Employee head = dept.getDepartmentHead();
        String headEmpId = head != null ? head.getEmpId() : null;
        return new DepartmentResponseDTO(
                dept.getDepartmentwkspc().getDeptId(),
                dept.getDepartmentwkspc().getWId(),
                dept.getDeptName(),
                dept.getStatus(),
                dept.getCapacity(),
                dept.getBudget(),
                headEmpId,
                null  // name lookup not needed here; keep response lean
        );
    }
}
