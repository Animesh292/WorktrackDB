package com.myapp.worktrack_backend.registration.service;

import org.springframework.web.bind.annotation.BindParam;
import com.myapp.worktrack_backend.registration.entity.WorkItem;
import com.myapp.worktrack_backend.registration.entity.WorkItemPriority;
import com.myapp.worktrack_backend.registration.entity.WorkItemStatus;
import com.myapp.worktrack_backend.registration.entity.WorkItemType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Optional criteria for work item lists. Null or blank means "any". */
public record WorkItemFilter(
        @BindParam("q") String text,
        String type,
        String status,
        String priority,
        String assigneeEmpId,
        Boolean unassigned,
        String reporterEmpId,
        Long sprintId,
        Long parentId,
        Boolean overdue,
        Boolean open,
        Boolean unplanned
) {
    private static final char ESCAPE = '!';

    public Specification<WorkItem> toSpecification() {
        // Parsed here, not inside the specification, so that an unknown value is reported as invalid input
        WorkItemType typeFilter = blank(type) ? null : WorkItemType.valueOf(type);
        WorkItemStatus statusFilter = blank(status) ? null : WorkItemStatus.valueOf(status);
        WorkItemPriority priorityFilter = blank(priority) ? null : WorkItemPriority.valueOf(priority);

        return (root, query, cb) -> {
            List<Predicate> all = new ArrayList<>();
            if (!blank(text)) {
                String pattern = "%" + text.trim().toLowerCase(Locale.ROOT)
                        .replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
                all.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern, ESCAPE),
                        cb.like(cb.lower(root.get("itemKey")), pattern, ESCAPE),
                        cb.like(cb.lower(root.get("description")), pattern, ESCAPE)));
            }
            if (typeFilter != null) {
                all.add(cb.equal(root.get("type"), typeFilter));
            }
            if (statusFilter != null) {
                all.add(cb.equal(root.get("status"), statusFilter));
            }
            if (priorityFilter != null) {
                all.add(cb.equal(root.get("priority"), priorityFilter));
            }
            if (!blank(assigneeEmpId)) {
                all.add(cb.equal(root.get("assignee").get("empId"), assigneeEmpId));
            }
            if (Boolean.TRUE.equals(unassigned)) {
                all.add(cb.isNull(root.get("assignee")));
            }
            if (!blank(reporterEmpId)) {
                all.add(cb.equal(root.get("reporterEmpId"), reporterEmpId));
            }
            if (sprintId != null) {
                all.add(cb.equal(root.get("sprintId"), sprintId));
            }
            if (parentId != null) {
                all.add(cb.equal(root.get("parent").get("id"), parentId));
            }
            if (Boolean.TRUE.equals(overdue)) {
                all.add(cb.lessThan(root.get("dueDate"), LocalDate.now()));
                all.add(cb.not(root.get("status").in(WorkItemStatus.COMPLETED, WorkItemStatus.CANCELLED)));
            }
            if (Boolean.TRUE.equals(open)) {
                all.add(cb.not(root.get("status").in(WorkItemStatus.COMPLETED, WorkItemStatus.CANCELLED)));
            }
            if (Boolean.TRUE.equals(unplanned)) {
                all.add(cb.isNull(root.get("sprintId")));
            }
            return cb.and(all.toArray(new Predicate[0]));
        };
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
