package com.myapp.worktrack_backend.mysql;

import com.myapp.worktrack_backend.WorktrackBackendApplication;
import jakarta.persistence.EntityManagerFactory;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Rehearses the six cases of "Migration strategy" in HANDOFF.md with V1 to V8 exactly as published. Each start is a
 * real start of the application with the documented environment variables.
 */
@EnabledIfEnvironmentVariable(named = ScratchMySqlDatabase.ENV_URL, matches = ".+")
class MySqlAdoptionTest {
    private static final String HISTORY = "flyway_schema_history", NEW_HISTORY = "worktrack_schema_history";
    private static final Path MIGRATIONS = Path.of("src/main/resources/db/migration");
    private static final String V9 = "V9__one_pending_registration_per_email.sql";
    private static final String V10 = "V10__audit_log_origin_and_rollback.sql";
    private static final String V11 = "V11__work_item_board_position.sql";
    private static final int LATEST = 11;
    /** Table, column, index or foreign key already exists. */
    private static final Set<Integer> ALREADY_EXISTS = Set.of(1050, 1060, 1061, 1826);
    /** Listed in HANDOFF.md to tell case 1 from case 2. */
    private static final Map<String, Integer> PUBLISHED_CHECKSUMS = publishedChecksums();

    private final ScratchMySqlDatabase db = ScratchMySqlDatabase.create();
    private final DriverManagerDataSource dataSource = new DriverManagerDataSource(
            db.url(), ScratchMySqlDatabase.username(), ScratchMySqlDatabase.password());
    private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);

    // ── Starting the application ──────────────────────────────────────────────

    /** Starts and stops the application with its real configuration. Hibernate validates the schema as in production. */
    private void startApplication(String... variables) {
        List<String> args = new ArrayList<>(List.of(
                "--spring.config.location=file:src/main/resources/application.properties",
                "--WORKTRACK_DB_URL=" + db.url(),
                "--WORKTRACK_DB_USERNAME=" + ScratchMySqlDatabase.username(),
                "--WORKTRACK_DB_PASSWORD=" + ScratchMySqlDatabase.password(),
                "--WORKTRACK_JWT_SECRET=test-only-secret-test-only-secret-test-only",
                "--WORKTRACK_FLYWAY_ENABLED=true", "--server.port=0",
                "--spring.main.lazy-initialization=true", "--spring.main.banner-mode=off"));
        Arrays.stream(variables).map(v -> "--" + v).forEach(args::add);
        try (ConfigurableApplicationContext app = new SpringApplicationBuilder(WorktrackBackendApplication.class).run(args.toArray(String[]::new))) {
            app.getBean(EntityManagerFactory.class);
        }
    }

    private String startFails(String... variables) {
        Map<String, List<Map<String, Object>>> before = allRows();
        Exception e = assertThrows(Exception.class, () -> startApplication(variables));
        assertEquals(before, allRows(), "a refused start must change nothing");
        return NestedExceptionUtils.getMostSpecificCause(e).getMessage();
    }

    private static String table(String name) {
        return "WORKTRACK_FLYWAY_TABLE=" + name;
    }

    /** The adoption start, then two ordinary ones. Only the first may migrate. */
    private void adoptWithBaseline8(String history) throws Exception {
        assertSchemaCompleteUpTo(8);
        startApplication(table(history), "WORKTRACK_FLYWAY_BASELINE_ON_MIGRATE=true", "WORKTRACK_FLYWAY_BASELINE_VERSION=8");
        assertEquals(List.of("8 BASELINE << Flyway Baseline >>", "9 SQL " + V9, "10 SQL " + V10, "11 SQL " + V11), executed(history));
        assertSchemaCompleteUpTo(LATEST);
        laterStartsChangeNothing(table(history));
    }

    private void laterStartsChangeNothing(String... variables) {
        Map<String, List<Map<String, Object>>> before = allRows();
        startApplication(variables);
        startApplication(variables);
        assertEquals(before, allRows());
    }

    // ── Observing the database ────────────────────────────────────────────────

    private FluentConfiguration flyway() {
        return Flyway.configure().locations("classpath:db/migration").dataSource(dataSource);
    }

    private List<String> executed(String history) {
        return jdbc.queryForList("select concat(version, ' ', type, ' ', script) from " + history + " where success order by installed_rank", String.class);
    }

    private List<Map<String, Object>> history(String table) {
        return jdbc.queryForList("select * from " + table + " order by installed_rank");
    }

    private Map<String, List<Map<String, Object>>> allRows() {
        Map<String, List<Map<String, Object>>> rows = new TreeMap<>();
        for (String table : jdbc.queryForList("select table_name from information_schema.tables where table_schema = database()", String.class)) {
            rows.put(table, jdbc.queryForList("select * from `" + table + "` order by 1, 2"));
        }
        return rows;
    }

    /** Every row and column that existed before is still there unchanged. New columns, tables and history rows are allowed. */
    private void assertKept(Map<String, List<Map<String, Object>>> before) {
        Map<String, List<Map<String, Object>>> after = allRows();
        before.forEach((table, rows) -> {
            List<Map<String, Object>> now = after.get(table);
            assertTrue(table.equals(HISTORY) ? now.size() >= rows.size() : now.size() == rows.size(), table);
            for (int i = 0; i < rows.size(); i++) {
                Map<String, Object> current = now.get(i);
                rows.get(i).forEach((column, value) -> assertEquals(value, current.get(column), table + "." + column));
            }
        });
    }

    private void assertSchemaCompleteUpTo(int version) throws Exception {
        var report = MySqlPreflightTest.preflight(dataSource);
        assertEquals(List.of(), MySqlPreflightTest.differences(report));
        List<String> states = MySqlPreflightTest.states(report);
        assertTrue(states.subList(0, version).stream().allMatch("COMPLETE"::equals), states.toString());
        assertTrue(states.subList(version, states.size()).stream().allMatch("NOT APPLIED"::equals), states.toString());
    }

    private List<String> preflightDifferences() throws Exception {
        return MySqlPreflightTest.differences(MySqlPreflightTest.preflight(dataSource));
    }

    // ── Preparing old databases ───────────────────────────────────────────────

    private static Map<String, Integer> publishedChecksums() {
        Map<String, Integer> checksums = new TreeMap<>();
        checksums.put("1", -1515878267);
        checksums.put("2", -327732699);
        checksums.put("3", 1530437778);
        checksums.put("4", 325203223);
        checksums.put("5", -1740141468);
        checksums.put("6", 1756322736);
        checksums.put("7", -803865410);
        checksums.put("8", -941443252);
        return checksums;
    }

    /** Runs statements one by one and returns the error codes, like the mysql client with --force. */
    private List<Integer> force(List<String> statements) throws SQLException {
        List<Integer> errors = new ArrayList<>();
        try (Connection c = dataSource.getConnection(); Statement s = c.createStatement()) {
            for (String statement : statements) {
                try {
                    s.execute(statement);
                } catch (SQLException e) {
                    errors.add(e.getErrorCode());
                }
            }
        }
        return errors;
    }

    private void completePartialSchema() throws Exception {
        List<Integer> errors = force(MigrationFiles.completeSchema());
        assertTrue(ALREADY_EXISTS.containsAll(errors), "only 'already exists' is acceptable: " + errors);
    }

    private static Path publishedFile(int version) throws IOException {
        try (Stream<Path> files = Files.list(MIGRATIONS)) {
            return files.filter(f -> f.getFileName().toString().startsWith("V" + version + "__")).findFirst().orElseThrow();
        }
    }

    /** What someone who repaired the files by hand would have had: the same names, working contents. */
    private static void writeCorrectedFiles(Path directory, int from, int to) throws IOException {
        for (int version = from; version <= to; version++) {
            Files.writeString(directory.resolve(publishedFile(version).getFileName()), String.join(";\n", MigrationFiles.corrected(version)) + ";\n");
        }
    }

    private void insertSampleData() {
        jdbc.update("insert into workspace(w_id, workspace_name, status) values (1, 'W', 'Active')");
        jdbc.update("insert into department(dept_id, w_id, status, capacity) values ('D1', 1, 'Active', 5)");
        jdbc.update("insert into employee(employee_id, emp_id, reg_id, role, employee_status) values (1, 'EM000001', 1, 'Admin', 'Active')");
        jdbc.update("insert into login(employee_id, work_email, password_hash) values (1, 'admin@example.com', 'x')");
        jdbc.update("insert into emp_workspace(emp_id, work_id, dept_id) values ('EM000001', 1, 'D1')");
        jdbc.update("insert into registration(work_email, application_status, workspace_id, department_id) values ('a@example.com', 'Pending', 1, 'D1'), ('a@example.com', 'Rejected', 1, 'D1')");
    }

    private void insertProject() {
        jdbc.update("insert into project(project_id, project_key, name, workspace_id, dept_id, created_by_emp_id, created_at, updated_at) values (1, 'P', 'P', 1, 'D1', 'EM000001', now(), now())");
    }

    private void insertActiveSprint() {
        jdbc.update("insert into sprints(project_id, name, start_date, end_date, state, created_by_emp_id, created_at, updated_at) values (1, 's', now(), now(), 'ACTIVE', 'EM000001', now(), now())");
    }

    // ── Case 1: successful V1 to V8, checksums equal to the published files ───

    @Test
    void publishedChecksumsAreTheOnesInTheHandoff() throws Exception {
        Map<String, Integer> resolved = new TreeMap<>();
        for (MigrationInfo info : flyway().load().info().all()) {
            if (info.getVersion() != null && !info.getType().isBaseline() && Integer.parseInt(info.getVersion().getVersion()) <= 8) {
                resolved.put(info.getVersion().getVersion(), info.getChecksum());
            }
        }
        assertEquals(PUBLISHED_CHECKSUMS, resolved);
        String handoff = Files.readString(Path.of("HANDOFF.md"));
        PUBLISHED_CHECKSUMS.forEach((version, checksum) -> assertTrue(handoff.contains("| V" + version + " | `" + checksum + "` |"), "V" + version));
    }

    /**
     * MySQL can never produce this history from the published files. It can only come from rewritten checksums, which
     * is what this test constructs.
     */
    private void successfulHistoryWithPublishedChecksums(Path used) throws Exception {
        writeCorrectedFiles(used, 1, 8);
        flyway().locations("filesystem:" + used).load().migrate();
        PUBLISHED_CHECKSUMS.forEach((version, checksum) -> jdbc.update("update flyway_schema_history set checksum = ? where version = ?", checksum, version));
    }

    @Test
    void case1_matchingHistoryContinuesWithTheNewMigrationsOnly(@TempDir Path used) throws Exception {
        successfulHistoryWithPublishedChecksums(used);
        insertSampleData();
        assertSchemaCompleteUpTo(8);
        var before = allRows();

        startApplication();

        assertKept(before);
        List<String> executed = executed(HISTORY);
        assertEquals(11, executed.size(), executed.toString());
        assertEquals(List.of("9 SQL " + V9, "10 SQL " + V10, "11 SQL " + V11), executed.subList(8, 11));
        assertFalse(executed.toString().contains("B8__"), "the baseline migration is ignored");
        assertSchemaCompleteUpTo(LATEST);
        laterStartsChangeNothing();
    }

    @Test
    void case1_matchingChecksumsDoNotProveTheSchema(@TempDir Path used) throws Exception {
        successfulHistoryWithPublishedChecksums(used);
        jdbc.execute("ALTER TABLE sprints DROP INDEX uq_project_one_active_sprint");
        assertEquals(List.of("MISSING INDEX sprints uq_project_one_active_sprint"), preflightDifferences());
        startApplication(); // neither Flyway nor Hibernate notices, which is why the preflight comes first
        assertEquals(List.of("MISSING INDEX sprints uq_project_one_active_sprint"), preflightDifferences());
    }

    // ── Case 2: successful V1 to V8 from files that were corrected by hand ────

    private Map<String, List<Map<String, Object>>> successfulHistoryFromCorrectedFiles(Path used) throws Exception {
        writeCorrectedFiles(used, 1, 8);
        flyway().locations("filesystem:" + used).load().migrate();
        insertSampleData();
        assertSchemaCompleteUpTo(8);
        String refused = startFails();
        assertTrue(refused.contains("checksum mismatch"), refused);
        return allRows();
    }

    @Test
    void case2a_theFilesThatWereUsedKeepTheHistory(@TempDir Path used) throws Exception {
        var before = successfulHistoryFromCorrectedFiles(used);
        String files = "WORKTRACK_FLYWAY_LOCATIONS=filesystem:" + used;
        String both = startFails("WORKTRACK_FLYWAY_LOCATIONS=classpath:db/migration,filesystem:" + used);
        assertTrue(both.contains("more than one migration with version"), both);
        String forgotten = startFails(files); // V9 to V11 were not copied. Hibernate misses a column of V10, Flyway says nothing
        assertTrue(forgotten.contains("missing column"), forgotten);
        assertEquals(8, executed(HISTORY).size());
        Files.copy(MIGRATIONS.resolve(V9), used.resolve(V9));
        Files.copy(MIGRATIONS.resolve(V10), used.resolve(V10));
        Files.copy(MIGRATIONS.resolve(V11), used.resolve(V11));

        startApplication(files);

        assertKept(before);
        assertEquals(List.of("9 SQL " + V9, "10 SQL " + V10, "11 SQL " + V11), executed(HISTORY).subList(8, 11));
        assertSchemaCompleteUpTo(LATEST);
        laterStartsChangeNothing(files);
        assertTrue(startFails().contains("checksum mismatch"), "forgetting WORKTRACK_FLYWAY_LOCATIONS is refused");
    }

    @Test
    void case2b_aNewHistoryLeavesTheOldOneUntouched(@TempDir Path used) throws Exception {
        var before = successfulHistoryFromCorrectedFiles(used);
        var oldHistory = history(HISTORY);
        adoptWithBaseline8(NEW_HISTORY);
        assertKept(before);
        assertEquals(oldHistory, history(HISTORY));
        assertTrue(startFails().contains("checksum mismatch"), "forgetting WORKTRACK_FLYWAY_TABLE is refused");
    }

    // ── Case 3: failed history ────────────────────────────────────────────────

    /** V1 to V(n-1) succeeded with corrected files and Vn failed as published. */
    @ParameterizedTest
    @ValueSource(ints = {1, 4, 8})
    void case3_failedHistoryIsKeptAndANewOneStarts(int failing, @TempDir Path used) throws Exception {
        writeCorrectedFiles(used, 1, failing - 1);
        Files.copy(publishedFile(failing), used.resolve(publishedFile(failing).getFileName()));
        assertThrows(FlywayException.class, () -> flyway().locations("filesystem:" + used).load().migrate());
        insertSampleData();
        if (failing > 2) {
            insertProject();
        }
        var oldHistory = history(HISTORY);
        assertEquals(false, oldHistory.get(failing - 1).get("success"));
        for (String refused : List.of(startFails(), startFails("WORKTRACK_FLYWAY_BASELINE_ON_MIGRATE=true", "WORKTRACK_FLYWAY_BASELINE_VERSION=8"))) {
            assertTrue(refused.contains("Detected failed migration to version " + failing), refused);
        }

        var before = allRows();
        completePartialSchema();
        adoptWithBaseline8(NEW_HISTORY);

        assertKept(before);
        assertEquals(oldHistory, history(HISTORY));
        assertTrue(startFails().contains("Detected failed migration"), "forgetting WORKTRACK_FLYWAY_TABLE is refused");
    }

    /** Baselined at 1 and never finished. Nothing in it is wrong enough for Flyway to refuse, so it tries V2. */
    @Test
    void case3_historyThatEndsEarlyIsNotProtected() throws Exception {
        for (int version = 1; version <= 8; version++) {
            force(MigrationFiles.corrected(version));
        }
        insertSampleData();
        flyway().baselineVersion("1").load().baseline();
        var oldHistory = history(HISTORY);
        adoptWithBaseline8(NEW_HISTORY);
        assertEquals(oldHistory, history(HISTORY));

        assertThrows(Exception.class, () -> startApplication()); // WORKTRACK_FLYWAY_TABLE forgotten
        assertEquals(oldHistory.size() + 1, history(HISTORY).size(), "Flyway tried V2 and recorded the failure in the old table");
        assertSchemaCompleteUpTo(LATEST);
        laterStartsChangeNothing(table(NEW_HISTORY));
    }

    /** V9 is one statement, so it changes nothing when it fails. The failed row stays as evidence. */
    @Test
    void case3_aFailedV9IsAdoptedTheSameWayAfterTheDataIsCorrected() throws Exception {
        flyway().target("8").load().migrate();
        insertSampleData();
        jdbc.update("insert into registration(work_email, application_status, workspace_id, department_id) values ('a@example.com', 'Pending', 1, 'D1')");
        assertEquals(1, jdbc.queryForList("SELECT work_email, COUNT(*) FROM registration WHERE application_status = 'Pending' GROUP BY work_email HAVING COUNT(*) > 1").size());

        assertThrows(Exception.class, () -> startApplication());
        assertEquals(3, jdbc.queryForObject("select count(*) from registration", Integer.class));
        assertSchemaCompleteUpTo(8);
        assertTrue(startFails().contains("Detected failed migration to version 9"));

        jdbc.update("update registration set application_status = 'Rejected' where reg_id = 3"); // the owner decides which one stays
        var oldHistory = history(HISTORY);
        adoptWithBaseline8(NEW_HISTORY);
        assertEquals(oldHistory, history(HISTORY));
    }

    // ── Case 4: partial schema without history ────────────────────────────────

    @Test
    void case4_partialSchemaIsCompletedFirst() throws Exception {
        for (int version = 1; version <= 8; version++) {
            force(MigrationFiles.original(version)); // all published files, past their errors
        }
        insertSampleData();
        insertProject();
        assertFalse(preflightDifferences().isEmpty());
        var before = allRows();
        completePartialSchema();
        adoptWithBaseline8(HISTORY);
        assertKept(before);
    }

    @Test
    void case4_baselineOnMigrateAloneAcceptsAnIncompleteSchema() throws Exception {
        for (int version = 1; version <= 8; version++) {
            force(MigrationFiles.original(version));
        }
        flyway().baselineOnMigrate(true).baselineVersion("8").load().migrate();
        flyway().load().validate();
        assertFalse(preflightDifferences().isEmpty(), "Flyway is satisfied although objects are missing");
    }

    @Test
    void case4_differencesAreReportedAndNeverFixedAutomatically() throws Exception {
        force(MigrationFiles.original(1));
        jdbc.execute("ALTER TABLE registration MODIFY phn_num VARCHAR(10)");
        completePartialSchema();
        assertEquals(List.of("DIFFERENT COLUMN registration phn_num"), preflightDifferences());
    }

    /** 1062 is duplicate data and 1452 a missing parent row. Both are outside the accepted codes, so the procedure stops. */
    @ParameterizedTest
    @CsvSource({"two active sprints, 1062", "employee in an unknown department, 1452"})
    void case4_conflictingDataStopsTheCompletion(String conflict, int expectedError) throws Exception {
        for (int version = 1; version <= 6; version++) {
            force(MigrationFiles.corrected(version));
        }
        insertSampleData();
        insertProject();
        if (expectedError == 1062) {
            insertActiveSprint();
            insertActiveSprint();
        } else {
            jdbc.update("update emp_workspace set dept_id = 'D9'");
        }
        var before = allRows();
        List<Integer> errors = new ArrayList<>(force(MigrationFiles.completeSchema()));
        errors.removeAll(ALREADY_EXISTS);
        assertEquals(List.of(expectedError), errors, conflict);
        assertFalse(preflightDifferences().isEmpty());
        assertKept(before);
    }

    // ── Case 5: complete schema without history ───────────────────────────────

    @Test
    void case5_completeSchemaIsBaselinedAt8() throws Exception {
        for (int version = 1; version <= 8; version++) {
            assertEquals(List.of(), force(MigrationFiles.corrected(version)));
        }
        insertSampleData();
        var before = allRows();
        String refused = startFails();
        assertTrue(refused.contains("no schema history table"), refused);
        adoptWithBaseline8(HISTORY);
        assertKept(before);
    }

    @Test
    void case5_completeSchemaThatAlreadyHasV9IsBaselinedAt9() throws Exception {
        for (int version = 1; version <= 9; version++) {
            assertEquals(List.of(), force(MigrationFiles.corrected(version)));
        }
        insertSampleData();
        var before = allRows();
        startApplication("WORKTRACK_FLYWAY_BASELINE_ON_MIGRATE=true", "WORKTRACK_FLYWAY_BASELINE_VERSION=9");
        assertEquals(List.of("9 BASELINE << Flyway Baseline >>", "10 SQL " + V10, "11 SQL " + V11), executed(HISTORY));
        assertKept(before);
        assertSchemaCompleteUpTo(LATEST);
        laterStartsChangeNothing();
    }

    // ── Case 6: new, empty database ───────────────────────────────────────────

    @Test
    void case6_emptyDatabaseRunsB8AndTheLaterMigrations() throws Exception {
        startApplication();
        assertEquals(List.of("8 SQL_BASELINE B8__complete_schema.sql", "9 SQL " + V9, "10 SQL " + V10, "11 SQL " + V11), executed(HISTORY));
        assertSchemaCompleteUpTo(LATEST);
        insertSampleData();
        laterStartsChangeNothing();
    }

    /** B8 is exactly V1 to V8: nothing missing, different or unexpected, and V9 not yet there. */
    @Test
    void case6_b8EqualsV1ToV8() throws Exception {
        flyway().target("8").load().migrate();
        assertEquals(List.of("8 SQL_BASELINE B8__complete_schema.sql"), executed(HISTORY));
        assertSchemaCompleteUpTo(8);
    }
}
