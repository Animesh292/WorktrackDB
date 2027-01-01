package com.myapp.worktrack_backend.registration.service;

import com.myapp.worktrack_backend.registration.entity.ProjectHealth;
import org.springframework.web.bind.annotation.BindParam;

import java.util.List;

/** Optional criteria for project overviews. Null or blank means "any". inUse leaves out closed, retired and resting projects,
 * mine leaves out projects the caller is not a member of. */
public record PortfolioFilter(
        @BindParam("q") String text,
        Integer workspaceId,
        String deptId,
        String status,
        List<ProjectHealth> health,
        Boolean inUse,
        Boolean mine,
        Integer dueWithinDays
) {}
