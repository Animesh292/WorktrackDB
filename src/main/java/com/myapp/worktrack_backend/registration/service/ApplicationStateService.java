package com.myapp.worktrack_backend.registration.service;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;
import com.myapp.worktrack_backend.registration.dto.RegistrationSummaryDTO;
import com.myapp.worktrack_backend.registration.auth.AuthenticatedEmployeeDetails;
import com.myapp.worktrack_backend.registration.auth.Action;
import com.myapp.worktrack_backend.registration.auth.AuthorizationService;
import com.myapp.worktrack_backend.registration.auth.RegistrationApprovalContext;
import com.myapp.worktrack_backend.registration.dto.ApprovalRequestDTO;
import com.myapp.worktrack_backend.registration.dto.FirstAdminRequestDTO;
import com.myapp.worktrack_backend.registration.dto.EmployeeCreationDTO;
import com.myapp.worktrack_backend.registration.entity.*;
import com.myapp.worktrack_backend.registration.exceptionhandler.*;
import com.myapp.worktrack_backend.registration.repository.*;
import com.myapp.worktrack_backend.registration.security.TemporaryPasswordGenerator;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class ApplicationStateService {
    private final EmployeeRepo emprepo;
    private final RegistrationRepo registrepo;
    private final PasswordEncoder passwordEncoder;
    private final LoginRepo loginRepo;
    private final AuthorizationService authorizationService;
    private final DepartmentRepo departmentRepo;
    private final WorkspaceRepo workspaceRepo;
    private final EmployeeWorkspaceRepo employeeWorkspaceRepo;
    private final AuthenticatedEmployeeDetails authenticatedEmployeeDetails;
    private final ProjectActivity activity;
    private final DepartmentAdminService departmentAdminService;

    public ApplicationStateService(EmployeeRepo emprepo, RegistrationRepo registRepo, PasswordEncoder passwordEncoder, LoginRepo loginRepo, AuthorizationService authorizationService, DepartmentRepo departmentRepo, WorkspaceRepo workspaceRepo, EmployeeWorkspaceRepo empWorkspaceRepo, AuthenticatedEmployeeDetails authenticatedEmployeeDetails, ProjectActivity activity, DepartmentAdminService departmentAdminService) {
        this.emprepo=emprepo;
        this.registrepo=registRepo;
        this.passwordEncoder=passwordEncoder;
        this.loginRepo=loginRepo;
        this.authorizationService=authorizationService;
        this.departmentRepo=departmentRepo;
        this.workspaceRepo=workspaceRepo;
        this.employeeWorkspaceRepo=empWorkspaceRepo;
        this.authenticatedEmployeeDetails=authenticatedEmployeeDetails;
        this.activity=activity;
        this.departmentAdminService=departmentAdminService;
    }

    // READ_COMMITTED: the capacity count must see employees committed while this transaction waited for the
    // department lock. MySQL's default REPEATABLE_READ would count from an older snapshot and overfill it.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public EmployeeCreationDTO employeeApproval(ApprovalRequestDTO approvalRequestDTO, String registUUID) {
        //get the registration by registration UUID
        Registration regisRec = registrepo.findByRegistrationUUIDForUpdate(registUUID)
                .orElseThrow(() -> new RegistrationNumberNotFoundException("Registration Not found!"));

        //change the DTO to record to pass for authorization.
        RegistrationApprovalContext regAppCont = new RegistrationApprovalContext(approvalRequestDTO.getRole(), approvalRequestDTO.getDepartmentId(), approvalRequestDTO.getWorkspaceId());

        //perform the authorization, then the state check
        authorizationService.authorize(Action.approve_registration, regisRec, null, regAppCont);

        //Before employee creation and authorization successfully check for other validation.
        //1- check and department and workspace are valid and are in Active state
        //check workspace amd status
        //the lock keeps two requests from both adding the first Admin of a workspace
        boolean asAdmin = "Admin".equals(approvalRequestDTO.getRole());
        Department department = openDepartment(approvalRequestDTO.getWorkspaceId(), approvalRequestDTO.getDepartmentId(), asAdmin);
        Workspace verifiedWorkspace = department.getWorkspace();
        //a head must be an Admin of the workspace, so the first Admin is approved without one and becomes the head
        boolean firstAdmin = asAdmin && employeeWorkspaceRepo.countActiveAdmins(verifiedWorkspace.getWId()) == 0;
        if(!firstAdmin) {
            assertHeadCanLead(department);
        }

        EmployeeCreationDTO created = createEmployee(regisRec, approvalRequestDTO.getRole(), department, "EMPLOYEE_APPROVED", "approved");
        if(firstAdmin) {
            appointFirstAdmin(department, created.getEmpId());
        }
        return created;
    }

    /**
     * Opens an account for the first Admin of a workspace, who becomes the head of the department. Nobody can be
     * approved without a head, and a head must be an Admin of the workspace, so a new workspace could not start otherwise.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public EmployeeCreationDTO addFirstAdmin(int workspaceId, String deptId, FirstAdminRequestDTO request) {
        if(!"Super-Admin".equals(authenticatedEmployeeDetails.getAuthEmployeeDetails().getRole())) {
            throw new AccessDeniedException("Only a Super-Admin can add the first Admin of a workspace");
        }
        Department department = openDepartment(workspaceId, deptId, true);
        if(employeeWorkspaceRepo.countActiveAdmins(workspaceId) > 0) {
            throw new WorkspaceHasAdminException("This workspace already has an Admin. Choose the head among its Admins");
        }
        String email = request.workEmail().trim();
        if(registrepo.existsByWorkEmailAndApplicationStatusIn(email, List.of("Pending"))) {
            throw new DuplicateRegistrationException("This person has already applied. Approve the application as Admin under People");
        }
        Registration registration = new Registration();
        registration.setFirstName(request.firstName().trim());
        registration.setLastName(request.lastName().trim());
        registration.setWorkEmail(email);
        registration.setSex('X'); //not asked
        registration.setWorkspaceId(workspaceId);
        registration.setDepartmentId(department.getDepartmentwkspc().getDeptId());
        registration.setApplicationStatus("Approved");
        registration.setRole("Admin");
        registration.setRegistrationUUID(UUID.randomUUID().toString());
        registrepo.saveAndFlush(registration);
        EmployeeCreationDTO created = createEmployee(registration, "Admin", department, "EMPLOYEE_ADDED", "added");
        appointFirstAdmin(department, created.getEmpId());
        return created;
    }

    private void appointFirstAdmin(Department department, String empId) {
        employeeWorkspaceRepo.flush(); //the check of the assignment is a native query
        departmentAdminService.appoint(authenticatedEmployeeDetails.getAuthEmployeeDetails(), department, emprepo.findByEmpId(empId).orElseThrow());
    }

    /** An active department with a free place, locked so that it cannot be overfilled. */
    private Department openDepartment(int workspaceId, String deptId, boolean lockWorkspace) {
        Workspace workspace = (lockWorkspace ? workspaceRepo.findByIdForUpdate(workspaceId) : workspaceRepo.findById(workspaceId))
                .orElseThrow(() -> new WorkspaceNotFound("Workspace Not Found"));
        if(!"Active".equalsIgnoreCase(workspace.getStatus())) {
            throw new WorkspaceIsInactiveException("Workspace is InActive");
        }
        DepartmentWorkspace id = new DepartmentWorkspace();
        id.setWId(workspaceId);
        id.setDeptId(deptId);
        Department department = departmentRepo.findByIdForUpdate(id)
                .orElseThrow(() -> new DepartmentNotFoundException("Department Not Found"));
        if(!"Active".equalsIgnoreCase(department.getStatus())) {
            throw new DepartmentIsInactiveException("Department is InActive");
        }
        if(department.getCapacity() == null || department.getCapacity() <= 0) {
            throw new IllegalArgumentException("Department capacity not configured");
        }
        if(employeeWorkspaceRepo.countWorkDeptEmployees(deptId, workspaceId) >= department.getCapacity()) {
            throw new DepartmentCapacityExceeded("Department capacity is full");
        }
        return department;
    }

    private void assertHeadCanLead(Department department) {
        if(department.getDepartmentHead() == null) {
            throw new DepartmentHeadNotDefined("This department has no head yet. A Super-Admin chooses one first");
        }
        Employee deptHead = department.getDepartmentHead();
        if(!"Active".equalsIgnoreCase(deptHead.getEmployeeStatus())) {
            throw new DepartmentHeadInEligible("Department Head is not Active. A Super-Admin must appoint an eligible replacement");
        }
        if(!"Admin".equalsIgnoreCase(deptHead.getRole()) || employeeWorkspaceRepo.getCountOfDeptHeadWorkspaces(deptHead.getEmpId(), department.getDepartmentwkspc().getWId()) == 0) {
            throw new DepartmentHeadInEligible("Department Head is ineligible to perform the action");
        }
    }

    /** The account with a temporary password, which is only in the answer. */
    private EmployeeCreationDTO createEmployee(Registration regisRec, String role, Department department, String action, String verb) {

        //an email can own only one employee account
        if(loginRepo.existsByWorkEmail(regisRec.getWorkEmail())) {
            throw new DuplicateRegistrationException("An employee account already exists for this email");
        }

        //create employee and set role to active employee
        Employee e = new Employee();
        e.setRegId(regisRec.getRegID());
        e.setRole(role);
        e.setEmployeeStatus("Active");

        //Now an active employee registration also approved
        regisRec.setApplicationStatus("Approved");
        regisRec.setRole(role);
        //create temp empID before save
        String tmpID = UUID.randomUUID().toString();
        e.setEmpId("TMP"+ tmpID); //temporarily
        Employee savedEmp = emprepo.save(e);
        String empId = String.format("EM%06d", savedEmp.getEmployeeId());
        savedEmp.setEmpId(empId);
        Employee finalEmp = emprepo.saveAndFlush(savedEmp); //flush: emp_workspace has a foreign key to the final emp_id

        //once employee is created also add them to their respective workspace
        EmpWorkspaceId empWorkspaceId = new EmpWorkspaceId();
         empWorkspaceId.setEmpId(finalEmp.getEmpId());
         empWorkspaceId.setWorkSpaceId(department.getDepartmentwkspc().getWId());
        EmpWorkspace empWorkspace = new EmpWorkspace();
        empWorkspace.setEmpWorkspaceId(empWorkspaceId);
        empWorkspace.setDeptId(department.getDepartmentwkspc().getDeptId());
        employeeWorkspaceRepo.save(empWorkspace);


        //create login credentials
        Login newUser = new Login();
        newUser.setEmployee(finalEmp);
        newUser.setWorkEmail(regisRec.getWorkEmail());
        //encode the password generate the hash and store hash in db
        //raw password
        String tempPassword = TemporaryPasswordGenerator.generate(12);
        String hashedPassword = passwordEncoder.encode(tempPassword);
        newUser.setPasswordHash(hashedPassword);
        newUser.setMustChangePassword(true);

        loginRepo.save(newUser);
        registrepo.save(regisRec);
        activity.recordInDepartment(department.getDepartmentwkspc().getWId(), department.getDepartmentwkspc().getDeptId(), ProjectActivity.EMPLOYEE, finalEmp.getEmployeeId(),
                action, authenticatedEmployeeDetails.getAuthEmployeeDetails(), verb + " " + empId + " as " + finalEmp.getRole(), null, finalEmp.getRole());
        //Structure response in DTO
        EmployeeCreationDTO ecdto = new EmployeeCreationDTO();
        ecdto.setEmpId(finalEmp.getEmpId());
        ecdto.setWorkEmail(newUser.getWorkEmail());
        ecdto.setPassword(tempPassword);
        ecdto.setEmpId(empId);
        ecdto.setMessage("Employee created successfully");
        return ecdto;
    }

    /** An Admin sees applications for their own workspace and department, a Super-Admin sees all. */
    @Transactional(readOnly = true)
    public Page<RegistrationSummaryDTO> registrations(String status, Integer workspaceId, String departmentId, Pageable pageable) {
        Employee actor = authenticatedEmployeeDetails.getAuthEmployeeDetails();
        boolean superAdmin = "Super-Admin".equals(actor.getRole());
        if(!superAdmin && !"Admin".equals(actor.getRole())) {
            throw new AccessDeniedException("Insufficient permission to view registrations");
        }
        if(!List.of("Pending", "Approved", "Rejected").contains(status)) {
            throw new IllegalArgumentException("Status must be one of: Pending, Approved, Rejected");
        }
        return registrepo.findForApprover(status, workspaceId, departmentId, superAdmin ? null : actor.getEmpId(), pageable)
                .map(RegistrationSummaryDTO::fromEntity);
    }

    @Transactional
    public String registrationRejection(String registrationUUID) {
        Registration regRec = registrepo.findByRegistrationUUIDForUpdate(registrationUUID)
                .orElseThrow(() -> new RegistrationNumberNotFoundException("Registration Not found."));

        //authorization first, then the state check
        authorizationService.authorize(Action.reject_registration, regRec, null, null);
        regRec.setApplicationStatus("Rejected");
        registrepo.save(regRec);
        activity.recordInDepartment(regRec.getWorkspaceId(), regRec.getDepartmentId(), ProjectActivity.REGISTRATION, (long) regRec.getRegID(),
                "REGISTRATION_REJECTED", authenticatedEmployeeDetails.getAuthEmployeeDetails(), "rejected the application of " + regRec.getFirstName() + " " + regRec.getLastName(), "Pending", "Rejected");
        return "Application Rejected successfully";
    }
}
