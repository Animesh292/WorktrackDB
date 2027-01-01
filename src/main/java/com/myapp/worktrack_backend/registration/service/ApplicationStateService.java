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

    public ApplicationStateService(EmployeeRepo emprepo, RegistrationRepo registRepo, PasswordEncoder passwordEncoder, LoginRepo loginRepo, AuthorizationService authorizationService, DepartmentRepo departmentRepo, WorkspaceRepo workspaceRepo, EmployeeWorkspaceRepo empWorkspaceRepo, AuthenticatedEmployeeDetails authenticatedEmployeeDetails, ProjectActivity activity) {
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
        Workspace verifiedWorkspace = workspaceRepo.findById(approvalRequestDTO.getWorkspaceId())
                .orElseThrow(() -> new WorkspaceNotFound("Workspace Not Found"));
        if(!"Active".equalsIgnoreCase(verifiedWorkspace.getStatus())) {
            throw new WorkspaceIsInactiveException("Workspace is InActive");
        }
        DepartmentWorkspace departmentWorkspace = new DepartmentWorkspace();
        departmentWorkspace.setWId(verifiedWorkspace.getWId());
        departmentWorkspace.setDeptId(approvalRequestDTO.getDepartmentId());
        Department department = departmentRepo.findByIdForUpdate(departmentWorkspace)
                .orElseThrow(() -> new DepartmentNotFoundException("Department Not Found"));

        if(!"Active".equalsIgnoreCase(department.getStatus())) {
            throw new DepartmentIsInactiveException("Department is InActive");
        }
        //2- seat capacity in department at the time of approval
        //get count of employees in the department
        long currentDeptCount = employeeWorkspaceRepo.countWorkDeptEmployees(department.getDepartmentwkspc().getDeptId(), verifiedWorkspace.getWId());

        if(department.getCapacity() == null || department.getCapacity() <= 0) {
            throw new IllegalArgumentException("Department capacity not configured");
        }
        if(currentDeptCount >= department.getCapacity()) {
            throw new DepartmentCapacityExceeded("Department capacity is full");
        }
        if(department.getDepartmentHead() == null) {
            throw new DepartmentHeadNotDefined("Department currently unoperational");
        }
        Employee deptHead = department.getDepartmentHead();
        if(!"Active".equalsIgnoreCase(deptHead.getEmployeeStatus())) {
            throw new DepartmentHeadInEligible("Department Head is not Active. A Super-Admin must appoint an eligible replacement");
        }
//        //check if the workspace is same and they are admin
//        List<Integer> deptHeadWorkspaces = emprepo.getEmpWorkspaceByEmpId(deptHead.getEmpId())
//                .orElseThrow(() -> new WorkspaceNotFound("Workspace not found!"));
//        Boolean eligibleDepartmentHead=false;
//        for(Integer w: deptHeadWorkspaces) {
//            if("Admin".equals(deptHead.getRole()) && w == verifiedWorkspace.getWId()) {
//               eligibleDepartmentHead=true;
//            }
//        }
//        if(!eligibleDepartmentHead) {
//            throw new DeptHeadOutOfScope("Department Head out of scope");
//        }

        if(!"Admin".equalsIgnoreCase(deptHead.getRole()) || employeeWorkspaceRepo.getCountOfDeptHeadWorkspaces(deptHead.getEmpId(), verifiedWorkspace.getWId()) == 0) {
            throw new DepartmentHeadInEligible("Department Head is ineligible to perform the action");
        }


        //an email can own only one employee account
        if(loginRepo.existsByWorkEmail(regisRec.getWorkEmail())) {
            throw new DuplicateRegistrationException("An employee account already exists for this email");
        }

        //create employee and set role to active employee
        Employee e = new Employee();
        e.setRegId(regisRec.getRegID());
        e.setRole(approvalRequestDTO.getRole());
        e.setEmployeeStatus("Active");

        //Now an active employee registration also approved
        regisRec.setApplicationStatus("Approved");
        regisRec.setRole(approvalRequestDTO.getRole());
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
         empWorkspaceId.setWorkSpaceId(verifiedWorkspace.getWId());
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
        activity.recordInDepartment(verifiedWorkspace.getWId(), department.getDepartmentwkspc().getDeptId(), ProjectActivity.EMPLOYEE, finalEmp.getEmployeeId(),
                "EMPLOYEE_APPROVED", authenticatedEmployeeDetails.getAuthEmployeeDetails(), "approved " + empId + " as " + finalEmp.getRole(), null, finalEmp.getRole());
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
