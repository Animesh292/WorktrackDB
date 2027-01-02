package com.myapp.worktrack_backend.registration.dto;

/** Where to put a work item in the order of its project: directly before or directly after another one. Exactly one is given. */
public record PlaceWorkItemRequestDTO(
        Long beforeItemId,
        Long afterItemId
) {}
