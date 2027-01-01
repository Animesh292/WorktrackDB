package com.myapp.worktrack_backend.registration.service;

import com.myapp.worktrack_backend.registration.auth.JWTService;
import com.myapp.worktrack_backend.registration.dto.LoginRequestDTO;
import com.myapp.worktrack_backend.registration.dto.LoginResponseDTO;
import com.myapp.worktrack_backend.registration.dto.ChangePasswordRequestDTO;
import com.myapp.worktrack_backend.registration.auth.AuthenticatedEmployeeDetails;
import com.myapp.worktrack_backend.registration.entity.Employee;
import com.myapp.worktrack_backend.registration.entity.Login;
import com.myapp.worktrack_backend.registration.exceptionhandler.AccountDeactivated;
import com.myapp.worktrack_backend.registration.exceptionhandler.IncorrectPassword;
import com.myapp.worktrack_backend.registration.exceptionhandler.LoginNotFound;
import com.myapp.worktrack_backend.registration.repository.LoginRepo;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class LoginService {
    /** Hash of a random value nobody knows, with the cost of the real ones. */
    static final String UNKNOWN_ACCOUNT_HASH = "$2a$10$tC.rGTfhTq89jz842sw.7.jIrirZXycHr2lS39Y1tyOtZH9jT1xSu";

    private final LoginRepo loginRepo;
    private final PasswordEncoder passwordEncoder;
    private final JWTService jwtService;
    private final AuthenticatedEmployeeDetails authenticatedEmployeeDetails;
    private final LoginAttemptLimiter attemptLimiter;

    public LoginService(LoginRepo loginRepo, PasswordEncoder passwordEncoder, JWTService jwtService, AuthenticatedEmployeeDetails authenticatedEmployeeDetails, LoginAttemptLimiter attemptLimiter) {
        this.loginRepo=loginRepo;
        this.passwordEncoder=passwordEncoder;
        this.jwtService=jwtService;
        this.authenticatedEmployeeDetails=authenticatedEmployeeDetails;
        this.attemptLimiter=attemptLimiter;
    }

    @Transactional
    public void changePassword(ChangePasswordRequestDTO request) {
        Employee employee = authenticatedEmployeeDetails.getAuthEmployeeDetails();
        Login login = loginRepo.findByEmployeeIdForUpdate(employee.getEmployeeId())
                .orElseThrow(() -> new LoginNotFound("Login not found."));
        attemptLimiter.registerAttempt(login.getWorkEmail());
        if (!passwordEncoder.matches(request.currentPassword(), login.getPasswordHash())) {
            throw new IncorrectPassword("Current password is incorrect.");
        }
        attemptLimiter.reset(login.getWorkEmail());
        login.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        login.setMustChangePassword(false);
        loginRepo.save(login);
    }

    public LoginResponseDTO loginUser(LoginRequestDTO loginRequestDTO) {
        Optional<Login> account = loginRepo.findByWorkEmail(loginRequestDTO.getWork_email());
        //MySQL also matches other spellings of an email, so a known account is always counted under its stored email.
        //Unknown emails are counted too, otherwise the limit would reveal which accounts exist
        String attemptKey = account.map(Login::getWorkEmail).orElse(loginRequestDTO.getWork_email());
        attemptLimiter.registerAttempt(attemptKey);
        if (account.isEmpty()) {
            //takes as long as a wrong password, so the response time does not reveal which emails have accounts
            passwordEncoder.matches(loginRequestDTO.getPassword(), UNKNOWN_ACCOUNT_HASH);
            throw new LoginNotFound("Invalid username or Password.");
        }
        Login loggedIn = account.get();
        Employee e = loggedIn.getEmployee();
        //check if password is valid
        if(!passwordEncoder.matches(loginRequestDTO.getPassword(), loggedIn.getPasswordHash())) {
            throw new IncorrectPassword("Invalid username or Password.");
        }
        attemptLimiter.reset(attemptKey);
        //only someone who knows the password may learn that the account is deactivated
        if(!"Active".equals(e.getEmployeeStatus())) {
            throw new AccountDeactivated("Your account has been deactivated.");
        }
        //User is authenticated generate token
        String token = jwtService.generateToken(e.getEmployeeId(), loggedIn.getPasswordHash());
        LoginResponseDTO loginResponseDTO = new LoginResponseDTO();
        loginResponseDTO.setRole(e.getRole());
        loginResponseDTO.setMustChangePassword(loggedIn.getMustChangePassword()); //1 temp login password
        loginResponseDTO.setToken(token);
        return loginResponseDTO;
    }

}
