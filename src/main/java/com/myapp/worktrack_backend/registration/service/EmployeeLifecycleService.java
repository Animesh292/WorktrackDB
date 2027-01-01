package com.myapp.worktrack_backend.registration.service;

import com.myapp.worktrack_backend.registration.auth.Action;
import com.myapp.worktrack_backend.registration.auth.AuthenticatedEmployeeDetails;
import com.myapp.worktrack_backend.registration.auth.AuthorizationService;
import com.myapp.worktrack_backend.registration.dto.TemporaryPasswordDTO;
import com.myapp.worktrack_backend.registration.entity.Employee;
import com.myapp.worktrack_backend.registration.entity.Login;
import com.myapp.worktrack_backend.registration.event.ProjectActivityEvent;
import com.myapp.worktrack_backend.registration.exceptionhandler.EmployeeNotFoundException;
import com.myapp.worktrack_backend.registration.repository.EmployeeRepo;
import com.myapp.worktrack_backend.registration.repository.EmployeeWorkspaceRepo;
import com.myapp.worktrack_backend.registration.dto.MyDepartmentDTO;
import com.myapp.worktrack_backend.registration.repository.LoginRepo;
import com.myapp.worktrack_backend.registration.repository.RegistrationRepo;
import com.myapp.worktrack_backend.registration.security.TemporaryPasswordGenerator;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EmployeeLifecycleService {
    private final AuthorizationService authorizationService;
    private final EmployeeRepo employeeRepo;
    private final LoginRepo loginRepo;
    private final RegistrationRepo registrationRepo;
    private final PasswordEncoder passwordEncoder;
    private final LoginAttemptLimiter attemptLimiter;
    private final AuthenticatedEmployeeDetails authEmpDetails;
    private final ApplicationEventPublisher events;
    private final ProjectActivity activity;
    private final EmployeeWorkspaceRepo employeeWorkspaceRepo;

    public EmployeeLifecycleService(AuthorizationService authorizationService, EmployeeRepo employeeRepo, LoginRepo loginRepo,
                                    RegistrationRepo registrationRepo, PasswordEncoder passwordEncoder, LoginAttemptLimiter attemptLimiter,
                                    AuthenticatedEmployeeDetails authEmpDetails, ApplicationEventPublisher events,
                                    ProjectActivity activity, EmployeeWorkspaceRepo employeeWorkspaceRepo) {
        this.authorizationService = authorizationService;
        this.employeeRepo = employeeRepo;
        this.loginRepo = loginRepo;
        this.registrationRepo = registrationRepo;
        this.passwordEncoder = passwordEncoder;
        this.attemptLimiter = attemptLimiter;
        this.authEmpDetails = authEmpDetails;
        this.events = events;
        this.activity = activity;
        this.employeeWorkspaceRepo = employeeWorkspaceRepo;
    }

    /**
     * Gives an employee a new temporary password. Every token issued for the old password stops working, and the
     * employee must choose an own password at the next sign-in and is told who did it.
     */
    @Transactional
    public TemporaryPasswordDTO resetPassword(String empId) {
        Employee targetEmployee = employeeRepo.findByEmpIdForUpdate(empId)
                .orElseThrow(() -> new EmployeeNotFoundException("Employee doesn't exist"));
        authorizationService.authorize(Action.reset_password, targetEmployee, null, null);
        Login login = loginRepo.findByEmployeeIdForUpdate(targetEmployee.getEmployeeId())
                .orElseThrow(() -> new EmployeeNotFoundException("Employee has no login"));
        String temporaryPassword = TemporaryPasswordGenerator.generate(12);
        login.setPasswordHash(passwordEncoder.encode(temporaryPassword));
        login.setMustChangePassword(true);
        loginRepo.save(login);
        attemptLimiter.reset(login.getWorkEmail()); // whoever forgot a password has often used up the attempts

        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        String actorName = registrationRepo.findName(actor.getRegId())
                .map(n -> n.getFirstName() + " " + n.getLastName() + " (" + actor.getEmpId() + ")").orElse(actor.getEmpId());
        events.publishEvent(ProjectActivityEvent.forNotificationOnly(actor.getEmpId(), targetEmployee.getEmployeeId(), "Your password was reset",
                "Done by " + actorName + ". If you did not ask for this, tell your administrator.", null));
        record(targetEmployee, "PASSWORD_RESET", "reset the password of", null, null);
        return new TemporaryPasswordDTO(targetEmployee.getEmpId(), login.getWorkEmail(), temporaryPassword);
    }

    @Transactional
    public void employeeSuspensionService(String empId) {
        Employee targetEmployee = employeeRepo.findByEmpIdForUpdate(empId)
                .orElseThrow(() -> new EmployeeNotFoundException("Employee not found"));
        authorizationService.authorize(Action.suspend_employee, targetEmployee, null, null);
        record(targetEmployee, "EMPLOYEE_SUSPENDED", "suspended", targetEmployee.getEmployeeStatus(), "Suspended");
        targetEmployee.setEmployeeStatus("Suspended");
        employeeRepo.save(targetEmployee);
    }

    @Transactional
    public void employeeActivation(String empId) {
        Employee targetEmployee = employeeRepo.findByEmpIdForUpdate(empId)
                .orElseThrow(() -> new EmployeeNotFoundException("Employee doesn't exist"));
        authorizationService.authorize(Action.activate_employee, targetEmployee, null, null);
        record(targetEmployee, "EMPLOYEE_ACTIVATED", "activated", targetEmployee.getEmployeeStatus(), "Active");
        targetEmployee.setEmployeeStatus("Active");
        employeeRepo.save(targetEmployee); // explicit save — do not rely solely on dirty-checking
    }

    @Transactional
    public void employeeTermination(String empId) {
        Employee targetEmployee = employeeRepo.findByEmpIdForUpdate(empId)
                .orElseThrow(() -> new EmployeeNotFoundException("Employee doesn't exist"));
        authorizationService.authorize(Action.terminate_employee, targetEmployee, null, null);
        record(targetEmployee, "EMPLOYEE_TERMINATED", "terminated", targetEmployee.getEmployeeStatus(), "Terminated");
        targetEmployee.setEmployeeStatus("Terminated");
        employeeRepo.save(targetEmployee);
        // EmpWorkspace rows are intentionally preserved — termination must not delete assignment history
    }

    /**
     * Changes the role of a target employee.
     * Actor must be authenticated (JWT). Authorization is fully delegated to
     * AuthorizationService -> EmployeeLifecyclePolicies.changeRole().
     *
     * @param targetEmpId   business string ID of the employee whose role is being changed
     * @param requestedRole the new role proposed by the actor (Staff | Admin | Super-Admin)
     */
    @Transactional
    public void changeRole(String targetEmpId, String requestedRole) {
        Employee targetEmployee = employeeRepo.findByEmpIdForUpdate(targetEmpId)
                .orElseThrow(() -> new EmployeeNotFoundException("Target employee not found"));
        authorizationService.authorize(Action.change_role, targetEmployee, requestedRole, null);
        record(targetEmployee, "EMPLOYEE_ROLE_CHANGED", "changed the role of", targetEmployee.getRole(), requestedRole);
        targetEmployee.setRole(requestedRole);
        employeeRepo.save(targetEmployee);
    }

    /** In the audit log of the department the employee works in. */
    private void record(Employee target, String action, String verb, String oldValue, String newValue) {
        var department = employeeWorkspaceRepo.findDepartmentsOf(target.getEmpId()).stream().findFirst();
        activity.recordInDepartment(department.map(MyDepartmentDTO::workspaceId).orElse(null), department.map(MyDepartmentDTO::deptId).orElse(null),
                ProjectActivity.EMPLOYEE, target.getEmployeeId(), action, authEmpDetails.getAuthEmployeeDetails(), verb + " " + target.getEmpId(), oldValue, newValue);
    }
}
