package com.myapp.worktrack_backend.registration.dto;

/** Somebody who can be added to a project: active, in its department and not a member yet. */
public record ProjectCandidateDTO(String empId, String firstName, String lastName, long openItems) {}
