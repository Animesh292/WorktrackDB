package com.myapp.worktrack_backend.registration.dto;

import java.util.List;
import java.util.Map;

/**
 * Figures over all projects the caller may open. Except for projectsByStatus and weeks they count only projects in use:
 * not closed, not retired, and in an active department.
 */
public record PortfolioSummaryDTO(
        Map<String, Long> projectsByStatus,
        Map<String, Long> projectsByHealth,
        Map<String, Long> workItemsByStatus,
        long overdueItems,
        long teamMembers,
        List<WeekFiguresDTO> weeks
) {}
