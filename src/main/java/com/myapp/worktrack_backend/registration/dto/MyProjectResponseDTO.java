package com.myapp.worktrack_backend.registration.dto;

/** A project the caller is an active member of, with the caller's role in it. */
public record MyProjectResponseDTO(ProjectResponseDTO project, String myRole) {
}
