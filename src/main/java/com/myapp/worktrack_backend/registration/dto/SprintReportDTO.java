package com.myapp.worktrack_backend.registration.dto;

import com.myapp.worktrack_backend.registration.entity.WorkItem;
import com.myapp.worktrack_backend.registration.entity.WorkItemStatus;

import java.util.List;
import java.util.function.Predicate;

/** Figures of a sprint. Cancelled items count as neither completed nor unfinished. */
public record SprintReportDTO(
        SprintResponseDTO sprint,
        /* true: stored when the sprint was closed. false: counted now. */
        boolean finalFigures,
        Figures figures
) {
    public record Figures(
            int totalItems, int completedItems, int cancelledItems, int unfinishedItems,
            int totalPoints, int completedPoints, int unfinishedPoints,
            /* Where the unfinished items went when the sprint was closed. Null is the backlog. */
            Long unfinishedMovedToSprintId
    ) {
        public static Figures of(List<WorkItem> items, Long movedToSprintId) {
            Predicate<WorkItem> completed = i -> i.getStatus() == WorkItemStatus.COMPLETED;
            Predicate<WorkItem> cancelled = i -> i.getStatus() == WorkItemStatus.CANCELLED;
            Predicate<WorkItem> unfinished = completed.or(cancelled).negate();
            return new Figures(items.size(), count(items, completed), count(items, cancelled), count(items, unfinished),
                    points(items, cancelled.negate()), points(items, completed), points(items, unfinished), movedToSprintId);
        }

        private static int count(List<WorkItem> items, Predicate<WorkItem> which) {
            return (int) items.stream().filter(which).count();
        }

        private static int points(List<WorkItem> items, Predicate<WorkItem> which) {
            return items.stream().filter(which).mapToInt(i -> i.getEstimationPoints() == null ? 0 : i.getEstimationPoints()).sum();
        }
    }
}
