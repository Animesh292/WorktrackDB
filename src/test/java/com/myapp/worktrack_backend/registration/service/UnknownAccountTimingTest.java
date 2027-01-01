package com.myapp.worktrack_backend.registration.service;

import com.myapp.worktrack_backend.registration.dto.LoginRequestDTO;
import com.myapp.worktrack_backend.registration.exceptionhandler.LoginNotFound;
import com.myapp.worktrack_backend.registration.repository.LoginRepo;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UnknownAccountTimingTest {

    /** Checks the work done, not the time, which would make the test unreliable. */
    @Test
    void unknownEmailCostsOnePasswordCheckOfTheSameStrength() {
        LoginRepo repo = mock(LoginRepo.class);
        when(repo.findByWorkEmail(any())).thenReturn(Optional.empty());
        BCryptPasswordEncoder encoder = spy(new BCryptPasswordEncoder());
        LoginService service = new LoginService(repo, encoder, null, null, new LoginAttemptLimiter(5, Duration.ofMinutes(1), Clock.systemUTC()));
        LoginRequestDTO request = new LoginRequestDTO();
        request.setWork_email("nobody@example.com");
        request.setPassword("secret");

        assertThrows(LoginNotFound.class, () -> service.loginUser(request));

        verify(encoder).matches("secret", LoginService.UNKNOWN_ACCOUNT_HASH);
        assertEquals(new BCryptPasswordEncoder().encode("x").substring(0, 7), LoginService.UNKNOWN_ACCOUNT_HASH.substring(0, 7));
    }
}
