package com.myapp.worktrack_backend.registration.service;

import com.myapp.worktrack_backend.registration.auth.AuthenticatedEmployeeDetails;
import com.myapp.worktrack_backend.registration.dto.MyProfileDTO;
import com.myapp.worktrack_backend.registration.entity.Employee;
import com.myapp.worktrack_backend.registration.repository.EmployeeWorkspaceRepo;
import com.myapp.worktrack_backend.registration.repository.RegistrationRepo;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class ProfileService {
    private final AuthenticatedEmployeeDetails authEmpDetails;
    private final RegistrationRepo registrationRepo;
    private final EmployeeWorkspaceRepo employeeWorkspaceRepo;

    public ProfileService(AuthenticatedEmployeeDetails authEmpDetails, RegistrationRepo registrationRepo, EmployeeWorkspaceRepo employeeWorkspaceRepo) {
        this.authEmpDetails = authEmpDetails;
        this.registrationRepo = registrationRepo;
        this.employeeWorkspaceRepo = employeeWorkspaceRepo;
    }

    @Transactional(readOnly = true)
    public MyProfileDTO getMyProfile() {
        Employee me = authEmpDetails.getAuthEmployeeDetails();
        Optional<RegistrationRepo.PersonName> name = registrationRepo.findName(me.getRegId()); // the first Super-Admin may have none
        return new MyProfileDTO(me.getEmpId(), me.getRole(),
                name.map(RegistrationRepo.PersonName::getFirstName).orElse(null), name.map(RegistrationRepo.PersonName::getLastName).orElse(null),
                employeeWorkspaceRepo.findDepartmentsOf(me.getEmpId()));
    }
}
