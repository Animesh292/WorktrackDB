package com.myapp.worktrack_backend.registration.service;

import com.myapp.worktrack_backend.registration.auth.AuthenticatedEmployeeDetails;
import com.myapp.worktrack_backend.registration.dto.*;
import com.myapp.worktrack_backend.registration.entity.*;
import com.myapp.worktrack_backend.registration.repository.ActivityLogRepo;
import com.myapp.worktrack_backend.registration.repository.DepartmentRepo;
import com.myapp.worktrack_backend.registration.repository.EmployeeWorkspaceRepo;
import com.myapp.worktrack_backend.registration.repository.PortfolioRepo;
import com.myapp.worktrack_backend.registration.repository.ProjectRepo;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.*;
import org.hibernate.query.criteria.HibernateCriteriaBuilder;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Overviews across projects and the audit log. Everyone sees the projects they can open anyway ({@link ProjectScope}):
 * a Super-Admin all, an Admin those of their departments, everyone else those they are a member of.
 */
@Service
@Transactional(readOnly = true)
public class PortfolioService {
    private static final int WEEKS = 12;
    private static final int MAX_DAYS = 3650;
    private static final char ESCAPE = '!';
    private static final Pattern EMPLOYEE_ID = Pattern.compile("\\bEM\\d+\\b");

    private final ProjectRepo projectRepo;
    private final PortfolioRepo portfolioRepo;
    private final ActivityLogRepo activityLogRepo;
    private final DepartmentRepo departmentRepo;
    private final EmployeeWorkspaceRepo employeeWorkspaceRepo;
    private final AuthenticatedEmployeeDetails authEmpDetails;
    private final EntityManager em;

    public PortfolioService(ProjectRepo projectRepo, PortfolioRepo portfolioRepo, ActivityLogRepo activityLogRepo,
                            DepartmentRepo departmentRepo, EmployeeWorkspaceRepo employeeWorkspaceRepo,
                            AuthenticatedEmployeeDetails authEmpDetails, EntityManager em) {
        this.projectRepo = projectRepo;
        this.portfolioRepo = portfolioRepo;
        this.activityLogRepo = activityLogRepo;
        this.departmentRepo = departmentRepo;
        this.employeeWorkspaceRepo = employeeWorkspaceRepo;
        this.authEmpDetails = authEmpDetails;
        this.em = em;
    }

    // ── Projects ──────────────────────────────────────────────────────────────

    public Page<ProjectHealthDTO> getProjects(PortfolioFilter filter, PortfolioOrder order, Pageable pageable) {
        if (filter.dueWithinDays() != null && (filter.dueWithinDays() < 0 || filter.dueWithinDays() > MAX_DAYS)) {
            throw new IllegalArgumentException("dueWithinDays must be between 0 and " + MAX_DAYS);
        }
        LocalDate today = LocalDate.now();
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        ProjectScope scope = scope(filter.workspaceId(), filter.deptId());
        boolean byHealth = filter.health() != null && !filter.health().isEmpty();
        Map<Long, ProjectHealth> health = byHealth || order == PortfolioOrder.ATTENTION ? health(scope, today) : Map.of();

        // Only the numbers of the projects are read for all of them, everything else for one page
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Long> query = cb.createQuery(Long.class);
        Root<Project> p = query.from(Project.class);
        List<Predicate> all = new ArrayList<>();
        all.add((Boolean.TRUE.equals(filter.inUse()) ? scope.openOnly() : scope).matches(p, query, cb));
        if (Boolean.TRUE.equals(filter.mine())) {
            all.add(ProjectScope.memberOf(actor).matches(p, query, cb));
        }
        if (!blank(filter.text())) {
            all.add(named(p, filter.text(), cb));
        }
        if (!blank(filter.status())) {
            all.add(cb.equal(p.get("status"), filter.status()));
        }
        if (filter.dueWithinDays() != null) {
            all.add(cb.between(p.get("targetEndDate"), today, today.plusDays(filter.dueWithinDays())));
        }
        query.select(p.get("projectId")).where(all.toArray(Predicate[]::new)).orderBy(order == PortfolioOrder.NAME
                ? List.of(cb.asc(cb.lower(p.get("name"))), cb.asc(p.get("projectId")))
                : List.of(cb.asc(cb.<Integer>selectCase().when(cb.isNull(p.get("targetEndDate")), 1).otherwise(0)), cb.asc(p.get("targetEndDate")), cb.asc(p.get("projectId"))));
        Stream<Long> found = em.createQuery(query).getResultList().stream();
        if (byHealth) {
            found = found.filter(id -> filter.health().contains(health.get(id)));
        }
        if (order == PortfolioOrder.ATTENTION) { // keeps the order by date among equals
            found = found.sorted(Comparator.comparingInt(id -> health.containsKey(id) ? health.get(id).ordinal() : ProjectHealth.values().length));
        }
        List<Long> matching = found.toList();
        List<Long> ids = matching.stream().skip(pageable.getOffset()).limit(pageable.getPageSize()).toList();
        PageRequest page = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        if (ids.isEmpty()) {
            return new PageImpl<>(List.of(), page, matching.size());
        }
        Map<Long, Project> projects = byProject(projectRepo.findAllById(ids), Project::getProjectId);
        Map<Long, PortfolioRepo.Items> items = byProject(portfolioRepo.items(ids, today), PortfolioRepo.Items::getProjectId);
        Map<Long, PortfolioRepo.Team> teams = byProject(portfolioRepo.teams(ids), PortfolioRepo.Team::getProjectId);
        Map<Long, ProjectMemberRole> roles = portfolioRepo.roles(ids, actor.getEmployeeId()).stream()
                .collect(Collectors.toMap(PortfolioRepo.MyRole::getProjectId, PortfolioRepo.MyRole::getRole));
        return new PageImpl<>(ids.stream().map(id -> toDTO(projects.get(id), items.get(id), teams.get(id), roles.get(id), today)).toList(), page, matching.size());
    }

    private static ProjectHealthDTO toDTO(Project p, PortfolioRepo.Items items, PortfolioRepo.Team team, ProjectMemberRole myRole, LocalDate today) {
        long total = items == null ? 0 : items.getTotal();
        long completed = items == null ? 0 : items.getCompleted();
        long blocked = items == null ? 0 : items.getBlocked();
        long overdue = items == null ? 0 : items.getOverdue();
        boolean measured = "ACTIVE".equals(p.getStatus()) && "Active".equalsIgnoreCase(team.getDepartmentStatus()) && "Active".equalsIgnoreCase(team.getWorkspaceStatus());
        return new ProjectHealthDTO(p.getProjectId(), p.getProjectKey(), p.getName(), p.getStatus(),
                measured ? ProjectHealth.of(p.getStartDate(), p.getTargetEndDate(), today, total, completed, blocked + overdue).name() : null,
                team.getWorkspaceId(), team.getWorkspaceName(), p.getDeptId(), team.getDepartmentName(),
                team.getLeadEmpId(), team.getLeadFirstName(), team.getLeadLastName(), team.getMembers(),
                total, completed, blocked, overdue, p.getStartDate(), p.getTargetEndDate(), myRole == null ? null : myRole.name());
    }

    /** Health of every running project in the scope, from two queries whatever their number. */
    private Map<Long, ProjectHealth> health(ProjectScope scope, LocalDate today) {
        ProjectScope running = (p, query, cb) -> cb.and(cb.equal(p.get("status"), "ACTIVE"), scope.openOnly().matches(p, query, cb));
        CriteriaBuilder cb = em.getCriteriaBuilder();

        CriteriaQuery<Tuple> counting = cb.createTupleQuery();
        Root<WorkItem> w = counting.from(WorkItem.class);
        Expression<Long> id = w.get("project").get("projectId");
        counting.multiselect(id, cb.count(w), countIf(cb.equal(w.get("status"), WorkItemStatus.COMPLETED), cb),
                countIf(cb.or(cb.equal(w.get("status"), WorkItemStatus.BLOCKED), overdue(w, cb, today)), cb))
                .where(cb.notEqual(w.get("status"), WorkItemStatus.CANCELLED), running.contains(id, counting, cb)).groupBy(id);
        Map<Long, Tuple> items = em.createQuery(counting).getResultList().stream().collect(Collectors.toMap(t -> t.get(0, Long.class), Function.identity()));

        CriteriaQuery<Tuple> dates = cb.createTupleQuery();
        Root<Project> p = dates.from(Project.class);
        dates.multiselect(p.get("projectId"), p.get("startDate"), p.get("targetEndDate")).where(running.matches(p, dates, cb));
        Map<Long, ProjectHealth> health = new HashMap<>();
        for (Tuple project : em.createQuery(dates).getResultList()) {
            Tuple n = items.get(project.get(0, Long.class));
            health.put(project.get(0, Long.class), ProjectHealth.of(project.get(1, LocalDate.class), project.get(2, LocalDate.class), today,
                    n == null ? 0 : n.get(1, Long.class), n == null ? 0 : n.get(2, Long.class), n == null ? 0 : n.get(3, Long.class)));
        }
        return health;
    }

    private static Expression<Long> countIf(Predicate which, CriteriaBuilder cb) {
        return cb.sum(cb.<Long>selectCase().when(which, 1L).otherwise(0L));
    }

    private static Predicate overdue(Root<WorkItem> w, CriteriaBuilder cb, LocalDate today) {
        return cb.and(cb.lessThan(w.get("dueDate"), today), cb.not(w.get("status").in(WorkItemStatus.COMPLETED, WorkItemStatus.CANCELLED)));
    }

    // ── Figures ───────────────────────────────────────────────────────────────

    public PortfolioSummaryDTO getSummary(Integer workspaceId, String deptId) {
        LocalDate today = LocalDate.now();
        ProjectScope scope = scope(workspaceId, deptId);
        ProjectScope open = scope.openOnly();

        Map<String, Long> health = new TreeMap<>();
        for (ProjectHealth state : ProjectHealth.values()) {
            health.put(state.name(), 0L);
        }
        health(scope, today).values().forEach(state -> health.merge(state.name(), 1L, Long::sum));

        long overdue = count(WorkItem.class, (w, query, cb) -> cb.and(overdue(w, cb, today), open.contains(w.get("project").get("projectId"), query, cb)), (w, cb) -> cb.count(w));
        long people = count(ProjectMember.class, (m, query, cb) -> cb.and(cb.equal(m.get("status"), "ACTIVE"),
                open.contains(m.get("project").get("projectId"), query, cb)), (m, cb) -> cb.countDistinct(m.get("employee").get("employeeId")));

        return new PortfolioSummaryDTO(
                names(counts(Project.class, (p, query, cb) -> p.get("status"), (p, query, cb) -> scope.matches(p, query, cb))),
                health,
                names(counts(WorkItem.class, (w, query, cb) -> w.get("status"), (w, query, cb) -> open.contains(w.get("project").get("projectId"), query, cb))),
                overdue, people, weeks(scope, today));
    }

    /** An item that is completed twice in one week counts once, and not at all if completing it was rolled back. */
    private List<WeekFiguresDTO> weeks(ProjectScope scope, LocalDate today) {
        LocalDate first = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(WEEKS - 1L);
        Map<LocalDate, Long> created = new HashMap<>();
        counts(WorkItem.class, (w, query, cb) -> day(w.get("createdAt"), cb), (w, query, cb) -> cb.and(
                cb.greaterThanOrEqualTo(w.get("createdAt"), first.atStartOfDay()), scope.contains(w.get("project").get("projectId"), query, cb)))
                .forEach((day, n) -> created.merge(monday(day), n, Long::sum));

        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Tuple> query = cb.createTupleQuery();
        Root<ActivityLog> log = query.from(ActivityLog.class);
        Expression<LocalDate> day = day(log.get("timestamp"), cb);
        Subquery<Integer> undone = query.subquery(Integer.class);
        Root<ActivityLog> rollback = undone.from(ActivityLog.class);
        undone.select(cb.literal(1)).where(cb.equal(rollback.get("rollbackOf"), log.get("id")));
        query.multiselect(log.get("entityId"), day).distinct(true).where(cb.not(cb.exists(undone)),
                cb.equal(log.get("action"), "ITEM_STATUS_CHANGED"), cb.equal(log.get("newValue"), WorkItemStatus.COMPLETED.name()),
                cb.greaterThanOrEqualTo(log.get("timestamp"), first.atStartOfDay()), scope.contains(log.get("projectId"), query, cb));
        Map<LocalDate, Set<Object>> completed = new HashMap<>();
        em.createQuery(query).getResultList().forEach(t -> completed.computeIfAbsent(monday(t.get(1)), k -> new HashSet<>()).add(t.get(0)));

        return java.util.stream.IntStream.range(0, WEEKS).mapToObj(first::plusWeeks)
                .map(week -> new WeekFiguresDTO(week, created.getOrDefault(week, 0L), completed.getOrDefault(week, Set.of()).size())).toList();
    }

    private static Expression<LocalDate> day(Expression<LocalDateTime> time, CriteriaBuilder cb) {
        return ((HibernateCriteriaBuilder) cb).cast((org.hibernate.query.criteria.JpaExpression<LocalDateTime>) time, LocalDate.class);
    }

    private static LocalDate monday(Object day) {
        return ((LocalDate) day).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    @FunctionalInterface
    private interface Part<E, R> {
        R of(Root<E> root, CriteriaQuery<?> query, CriteriaBuilder cb);
    }

    private <E> Map<Object, Long> counts(Class<E> type, Part<E, Expression<?>> by, Part<E, Predicate> where) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Tuple> query = cb.createTupleQuery();
        Root<E> root = query.from(type);
        Expression<?> group = by.of(root, query, cb);
        query.multiselect(group, cb.count(root)).where(where.of(root, query, cb)).groupBy(group);
        return em.createQuery(query).getResultList().stream().collect(Collectors.toMap(t -> t.get(0), t -> t.get(1, Long.class)));
    }

    private <E> long count(Class<E> type, Part<E, Predicate> where, BiFunction<Root<E>, CriteriaBuilder, Expression<Long>> what) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Long> query = cb.createQuery(Long.class);
        Root<E> root = query.from(type);
        return em.createQuery(query.select(what.apply(root, cb)).where(where.of(root, query, cb))).getSingleResult();
    }

    private static Map<String, Long> names(Map<Object, Long> counts) {
        return counts.entrySet().stream().collect(Collectors.toMap(e -> e.getKey().toString(), Map.Entry::getValue));
    }

    // ── Audit log ─────────────────────────────────────────────────────────────

    public Page<AuditEntryDTO> getAuditLog(AuditFilter filter, Pageable pageable) {
        Employee actor = authEmpDetails.getAuthEmployeeDetails();
        ProjectScope visible = scope(filter.workspaceId(), filter.deptId());
        ProjectScope scope = blank(filter.project()) ? visible
                : (p, query, cb) -> cb.and(visible.matches(p, query, cb), named(p, filter.project(), cb));
        Specification<ActivityLog> which = (log, query, cb) -> {
            List<Predicate> all = new ArrayList<>();
            Predicate inProjects = scope.contains(log.get("projectId"), query, cb);
            all.add(blank(filter.project()) ? cb.or(inProjects, aboutDepartment(log, filter, actor, query, cb)) : inProjects);
            if (filter.projectId() != null) {
                all.add(cb.equal(log.get("projectId"), filter.projectId()));
            }
            if (!blank(filter.entityType())) {
                all.add(cb.equal(log.get("entityType"), filter.entityType()));
            }
            if (filter.from() != null) {
                all.add(cb.greaterThanOrEqualTo(log.get("timestamp"), filter.from()));
            }
            if (filter.before() != null) {
                all.add(cb.lessThan(log.get("timestamp"), filter.before()));
            }
            return cb.and(all.toArray(Predicate[]::new));
        };
        Page<ActivityLog> page = activityLogRepo.findAll(which, PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by("id").descending()));
        Map<Long, Project> projects = projectRepo.findAllById(page.map(ActivityLog::getProjectId).toSet()).stream()
                .collect(Collectors.toMap(Project::getProjectId, Function.identity()));
        Map<Long, ActivityLog> undone = page.isEmpty() ? Map.of() : activityLogRepo.findByRollbackOfIn(page.map(ActivityLog::getId).toList()).stream()
                .collect(Collectors.toMap(ActivityLog::getRollbackOf, Function.identity()));
        Set<String> ids = page.stream().flatMap(log -> employeesIn(log).stream()).collect(Collectors.toSet());
        undone.values().forEach(log -> ids.add(log.getActorEmpId()));
        Map<String, ProjectPersonDTO> people = ids.isEmpty() ? Map.of() : portfolioRepo.people(ids).stream().collect(Collectors.toMap(ProjectPersonDTO::empId, Function.identity()));
        Map<DepartmentWorkspace, String> departments = departmentRepo.findAllById(page.stream().flatMap(log -> departmentOf(log, projects).stream()).filter(d -> d.getDeptId() != null).toList()).stream()
                .collect(Collectors.toMap(Department::getDepartmentwkspc, d -> d.getDeptName() == null ? d.getDepartmentwkspc().getDeptId() : d.getDeptName()));
        boolean superAdmin = "Super-Admin".equals(actor.getRole());
        Set<DepartmentWorkspace> own = !"Admin".equals(actor.getRole()) ? Set.of() : employeeWorkspaceRepo.findDepartmentsOf(actor.getEmpId()).stream()
                .map(d -> department(d.workspaceId(), d.deptId())).collect(Collectors.toSet());
        LocalDateTime now = LocalDateTime.now();
        return page.map(log -> {
            Project project = projects.get(log.getProjectId());
            DepartmentWorkspace department = departmentOf(log, projects).orElse(null);
            boolean oversight = superAdmin || own.contains(department);
            return new AuditEntryDTO(ActivityLogResponseDTO.fromEntity(log),
                    project == null ? null : project.getProjectKey(), project == null ? null : project.getName(),
                    department == null ? null : department.getWId(), department == null ? null : department.getDeptId(), departments.get(department),
                    oversight ? log.getIpAddress() : null, log.getRollbackOf(), RollbackService.state(log, undone.get(log.getId()), superAdmin || oversight && !RollbackService.needsSuperAdmin(log), now),
                    Stream.concat(employeesIn(log).stream(), Stream.ofNullable(undone.get(log.getId())).map(ActivityLog::getActorEmpId)).distinct()
                            .map(people::get).filter(Objects::nonNull).toList());
        });
    }

    /** Entries about departments and people: all for a Super-Admin, those of their departments for an Admin. */
    private static Predicate aboutDepartment(Root<ActivityLog> log, AuditFilter filter, Employee actor, CriteriaQuery<?> query, CriteriaBuilder cb) {
        List<Predicate> all = new ArrayList<>();
        all.add(cb.equal(log.get("projectId"), 0L));
        if (filter.workspaceId() != null) {
            all.add(cb.equal(log.get("workspaceId"), filter.workspaceId()));
        }
        if (!blank(filter.deptId())) {
            all.add(cb.equal(log.get("deptId"), filter.deptId()));
        }
        if ("Admin".equals(actor.getRole())) {
            Subquery<Integer> assignment = query.subquery(Integer.class);
            Root<EmpWorkspace> a = assignment.from(EmpWorkspace.class);
            all.add(cb.exists(assignment.select(cb.literal(1)).where(cb.equal(a.get("empWorkspaceId").get("empId"), actor.getEmpId()),
                    cb.equal(a.get("empWorkspaceId").get("workSpaceId"), log.get("workspaceId")), cb.equal(a.get("deptId"), log.get("deptId")))));
        } else if (!"Super-Admin".equals(actor.getRole())) {
            return cb.disjunction();
        }
        return cb.and(all.toArray(Predicate[]::new));
    }

    private static Optional<DepartmentWorkspace> departmentOf(ActivityLog log, Map<Long, Project> projects) {
        Project project = projects.get(log.getProjectId());
        return project != null ? Optional.of(department(project.getWorkspace().getWId(), project.getDeptId()))
                : log.getWorkspaceId() == null ? Optional.empty() : Optional.of(department(log.getWorkspaceId(), log.getDeptId()));
    }

    private static DepartmentWorkspace department(int workspaceId, String deptId) {
        DepartmentWorkspace id = new DepartmentWorkspace();
        id.setWId(workspaceId);
        id.setDeptId(deptId);
        return id;
    }

    private static Set<String> employeesIn(ActivityLog log) {
        Set<String> ids = new TreeSet<>();
        ids.add(log.getActorEmpId());
        for (String text : new String[]{log.getDescription(), log.getOldValue(), log.getNewValue()}) {
            EMPLOYEE_ID.matcher(text == null ? "" : text).results().forEach(m -> ids.add(m.group()));
        }
        return ids;
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    /** The projects the caller can open, limited to a workspace or department if one is given. */
    private ProjectScope scope(Integer workspaceId, String deptId) {
        ProjectScope visible = ProjectScope.visibleTo(authEmpDetails.getAuthEmployeeDetails());
        return (p, query, cb) -> cb.and(visible.matches(p, query, cb),
                workspaceId == null ? cb.conjunction() : cb.equal(p.get("workspace").get("wId"), workspaceId),
                blank(deptId) ? cb.conjunction() : cb.equal(p.get("deptId"), deptId));
    }

    private static Predicate named(Root<Project> p, String text, CriteriaBuilder cb) {
        String pattern = "%" + text.trim().toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        return cb.or(cb.like(cb.lower(p.get("name")), pattern, ESCAPE), cb.like(cb.lower(p.get("projectKey")), pattern, ESCAPE));
    }

    private static <T> Map<Long, T> byProject(List<T> rows, Function<T, Long> id) {
        return rows.stream().collect(Collectors.toMap(id, Function.identity()));
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
