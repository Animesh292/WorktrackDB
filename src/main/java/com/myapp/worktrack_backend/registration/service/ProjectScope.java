package com.myapp.worktrack_backend.registration.service;

import com.myapp.worktrack_backend.registration.entity.EmpWorkspace;
import com.myapp.worktrack_backend.registration.entity.Employee;
import com.myapp.worktrack_backend.registration.entity.Project;
import com.myapp.worktrack_backend.registration.entity.ProjectMember;
import com.myapp.worktrack_backend.registration.entity.ProjectMemberRole;
import jakarta.persistence.criteria.AbstractQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

import java.util.EnumSet;
import java.util.Set;

/**
 * A set of projects as a condition for database queries, so that lists over many projects are filtered and paged by
 * the database. The rules are those of {@link ProjectPermissionService}.
 */
@FunctionalInterface
interface ProjectScope {

    Predicate matches(Root<Project> project, Subquery<Long> query, CriteriaBuilder cb);

    /** Projects the employee can open. */
    static ProjectScope visibleTo(Employee actor) {
        return oversightOrRole(actor, EnumSet.allOf(ProjectMemberRole.class));
    }

    /** Projects in which the employee may review work. */
    static ProjectScope reviewableBy(Employee actor) {
        return oversightOrRole(actor, EnumSet.of(ProjectMemberRole.OWNER, ProjectMemberRole.MANAGER));
    }

    static ProjectScope department(int workspaceId, String deptId) {
        return (project, query, cb) -> cb.and(
                cb.equal(project.get("workspace").get("wId"), workspaceId), cb.equal(project.get("deptId"), deptId));
    }

    /** Leaves out COMPLETED and CANCELLED projects, in which nothing can be changed any more. */
    default ProjectScope openOnly() {
        return (project, query, cb) -> cb.and(matches(project, query, cb), cb.not(project.get("status").in("COMPLETED", "CANCELLED")));
    }

    default Predicate contains(Expression<Long> projectId, AbstractQuery<?> outer, CriteriaBuilder cb) {
        Subquery<Long> ids = outer.subquery(Long.class);
        Root<Project> project = ids.from(Project.class);
        return projectId.in(ids.select(project.get("projectId")).where(matches(project, ids, cb)));
    }

    private static ProjectScope oversightOrRole(Employee actor, Set<ProjectMemberRole> roles) {
        if ("Super-Admin".equalsIgnoreCase(actor.getRole())) {
            return (project, query, cb) -> cb.conjunction();
        }
        boolean admin = "Admin".equalsIgnoreCase(actor.getRole());
        return (project, query, cb) -> {
            Subquery<Long> membership = query.subquery(Long.class);
            Root<ProjectMember> m = membership.from(ProjectMember.class);
            membership.select(m.get("id")).where(cb.equal(m.get("project"), project), cb.equal(m.get("status"), "ACTIVE"),
                    cb.equal(m.get("employee").get("employeeId"), actor.getEmployeeId()), m.get("role").in(roles));
            if (!admin) {
                return cb.exists(membership);
            }
            Subquery<String> assignment = query.subquery(String.class);
            Root<EmpWorkspace> a = assignment.from(EmpWorkspace.class);
            assignment.select(a.get("deptId")).where(cb.equal(a.get("empWorkspaceId").get("empId"), actor.getEmpId()),
                    cb.equal(a.get("empWorkspaceId").get("workSpaceId"), project.get("workspace").get("wId")), cb.equal(a.get("deptId"), project.get("deptId")));
            return cb.or(cb.exists(membership), cb.exists(assignment));
        };
    }
}
