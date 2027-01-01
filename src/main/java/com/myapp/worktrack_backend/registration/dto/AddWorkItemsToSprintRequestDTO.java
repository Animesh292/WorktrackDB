package com.myapp.worktrack_backend.registration.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record AddWorkItemsToSprintRequestDTO(
        @NotEmpty(message = "Work item IDs list must not be empty")
        @Size(max = 200, message = "At most 200 work items can be added at once")
        List<@NotNull(message = "Work item IDs must not be null") Long> workItemIds
) {}
