package com.myapp.worktrack_backend.registration.controller;

import com.myapp.worktrack_backend.registration.dto.MyProfileDTO;
import com.myapp.worktrack_backend.registration.service.ProfileService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ProfileController {
    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping("/me")
    public ResponseEntity<MyProfileDTO> getMyProfile() {
        return ResponseEntity.ok(profileService.getMyProfile());
    }
}
