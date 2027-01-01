package com.myapp.worktrack_backend.registration.controller;


import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;
import com.myapp.worktrack_backend.registration.dto.RegistrationSummaryDTO;
import com.myapp.worktrack_backend.registration.dto.ApprovalRequestDTO;
import com.myapp.worktrack_backend.registration.dto.EmployeeCreationDTO;
import com.myapp.worktrack_backend.registration.service.ApplicationStateService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin")
public class ApplicationStateController {
    private final ApplicationStateService empApproval;

    public ApplicationStateController(ApplicationStateService empApproval) {
        this.empApproval=empApproval;
    }

    @GetMapping("/registrations")
    public ResponseEntity<Page<RegistrationSummaryDTO>> getRegistrations(
            @RequestParam(defaultValue = "Pending") String status,
            @RequestParam(required = false) Integer workspaceId,
            @RequestParam(required = false) String departmentId,
            @PageableDefault(size = 20, sort = "regId") Pageable pageable) {
        return ResponseEntity.ok(empApproval.registrations(status, workspaceId, departmentId, pageable));
    }

    @PostMapping("/approve/{registrationUUID}")
    public ResponseEntity<?> approveEmployee(@jakarta.validation.Valid @RequestBody ApprovalRequestDTO approvalRequest, @PathVariable String registrationUUID) {
        EmployeeCreationDTO ecrdto = empApproval.employeeApproval(approvalRequest, registrationUUID);
        return new ResponseEntity<>(ecrdto, HttpStatus.ACCEPTED);
    }

    @PostMapping("/reject/{registrationUUID}")
    public ResponseEntity<?> rejectEmployee(@PathVariable String registrationUUID) {
        String rejection = empApproval.registrationRejection(registrationUUID);
        return new ResponseEntity<>(rejection, HttpStatus.ACCEPTED);
    }
}
