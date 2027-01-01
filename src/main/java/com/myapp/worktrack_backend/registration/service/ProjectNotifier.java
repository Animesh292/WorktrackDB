package com.myapp.worktrack_backend.registration.service;

import com.myapp.worktrack_backend.registration.entity.Employee;
import com.myapp.worktrack_backend.registration.entity.Project;
import com.myapp.worktrack_backend.registration.entity.ProjectMember;
import com.myapp.worktrack_backend.registration.entity.ProjectMemberRole;
import com.myapp.worktrack_backend.registration.entity.ProjectPermission;
import com.myapp.worktrack_backend.registration.entity.WorkItem;
import com.myapp.worktrack_backend.registration.entity.WorkItemStatus;
import com.myapp.worktrack_backend.registration.event.ProjectActivityEvent;
import com.myapp.worktrack_backend.registration.repository.EmployeeRepo;
import com.myapp.worktrack_backend.registration.repository.ProjectMemberRepo;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Notifies people about changes in a project, in the transaction of the change. Nobody is told about their own
 * actions, and only people who can open the project at that moment receive anything.
 */
@Component
public class ProjectNotifier {
    private static final Pattern MENTION = Pattern.compile("(?<![A-Za-z0-9._%+-])@(EM\\d{6,12})\\b", Pattern.CASE_INSENSITIVE);
    private static final int MAX_MENTIONS = 20;

    private final ProjectMemberRepo projectMemberRepo;
    private final EmployeeRepo employeeRepo;
    private final ProjectPermissionService projectPermissionService;
    private final ApplicationEventPublisher events;

    public ProjectNotifier(ProjectMemberRepo projectMemberRepo,
                           EmployeeRepo employeeRepo,
                           ProjectPermissionService projectPermissionService,
                           ApplicationEventPublisher events) {
        this.projectMemberRepo = projectMemberRepo;
        this.employeeRepo = employeeRepo;
        this.projectPermissionService = projectPermissionService;
        this.events = events;
    }

    public void assigned(Employee actor, WorkItem item, Employee from, Employee to) {
        send(actor, item, to, item.getItemKey() + " was assigned to you");
        send(actor, item, from, item.getItemKey() + " is no longer assigned to you");
    }

    /** The assignee learns about every step, the reviewers about a review request. */
    public void statusChanged(Employee actor, WorkItem item) {
        send(actor, item, item.getAssignee(), item.getItemKey() + " is now " + item.getStatus());
        if (item.getStatus() == WorkItemStatus.IN_REVIEW) {
            List<Employee> reviewers = members(item.getProject(), Set.of(ProjectMemberRole.OWNER, ProjectMemberRole.MANAGER));
            reviewers.removeIf(r -> same(r, item.getAssignee()));
            send(actor, item.getProject(), reviewers, item.getItemKey() + " is waiting for review", about(actor, item), link(item));
        }
    }

    /** One message per person, also for an assignee who is mentioned. On an edit only newly mentioned people are told. */
    public void commented(Employee actor, WorkItem item, String oldText, String newText) {
        Set<String> mentioned = mentions(newText);
        mentioned.removeAll(mentions(oldText));
        List<Employee> people = mentioned.stream().limit(MAX_MENTIONS).flatMap(id -> employeeRepo.findByEmpId(id).stream()).toList();
        send(actor, item.getProject(), people, "You were mentioned on " + item.getItemKey(), about(actor, item), link(item));
        if (oldText == null && people.stream().noneMatch(p -> same(p, item.getAssignee()))) {
            send(actor, item, item.getAssignee(), "New comment on " + item.getItemKey());
        }
    }

    public void sprintChanged(Employee actor, Project project, String sprintName, String verb) {
        send(actor, project, members(project, Set.of(ProjectMemberRole.values())), "Sprint " + sprintName + " was " + verb,
                actor.getEmpId() + " in project " + project.getName(), "/projects/" + project.getProjectId());
    }

    public void memberChanged(Employee actor, ProjectMember member, String title) {
        Project project = member.getProject();
        send(actor, project, List.of(member.getEmployee()), title, actor.getEmpId() + " in project " + project.getName(), "/projects/" + project.getProjectId());
    }

    private void send(Employee actor, WorkItem item, Employee recipient, String title) {
        if (recipient != null) {
            send(actor, item.getProject(), List.of(recipient), title, about(actor, item), link(item));
        }
    }

    private void send(Employee actor, Project project, Collection<Employee> recipients, String title, String message, String link) {
        Map<Long, Employee> distinct = new LinkedHashMap<>();
        recipients.forEach(r -> distinct.put(r.getEmployeeId(), r));
        distinct.remove(actor.getEmployeeId());
        distinct.values().stream()
                .filter(r -> projectPermissionService.hasPermission(r, project, ProjectPermission.VIEW_PROJECT))
                .forEach(r -> events.publishEvent(ProjectActivityEvent.forNotificationOnly(actor.getEmpId(), r.getEmployeeId(), title, message, link)));
    }

    private List<Employee> members(Project project, Set<ProjectMemberRole> roles) {
        return projectMemberRepo.findActiveEmployees(project.getProjectId(), roles);
    }

    private static Set<String> mentions(String text) {
        Matcher matcher = MENTION.matcher(text == null ? "" : text);
        return Stream.iterate(matcher.find(), found -> found, found -> matcher.find())
                .map(found -> matcher.group(1).toUpperCase(Locale.ROOT)).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static boolean same(Employee a, Employee b) {
        return a != null && b != null && a.getEmployeeId() == b.getEmployeeId();
    }

    private static String about(Employee actor, WorkItem item) {
        return actor.getEmpId() + ": " + item.getTitle();
    }

    private static String link(WorkItem item) {
        return "/projects/" + item.getProject().getProjectId() + "/work-items/" + item.getId();
    }
}
