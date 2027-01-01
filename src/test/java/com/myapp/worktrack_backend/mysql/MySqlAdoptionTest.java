package com.myapp.worktrack_backend.mysql;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Rehearses every route of "Migration strategy" in HANDOFF.md with V1 to V8 exactly as published. */
@EnabledIfEnvironmentVariable(named = ScratchMySqlDatabase.ENV_URL, matches = ".+")
class MySqlAdoptionTest {
    private static final String NEW_HISTORY = "worktrack_schema_history";
    /** Table, column, index or foreign key already exists. */
    private static final Set<Integer> ALREADY_EXISTS = Set.of(1050, 1060, 1061, 1826);

    private final ScratchMySqlDatabase db = ScratchMySqlDatabase.create();
    private final DriverManagerDataSource dataSource = new DriverManagerDataSource(
            db.url(), ScratchMySqlDatabase.username(), ScratchMySqlDatabase.password());
    private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);

    private FluentConfiguration flyway() {
        return Flyway.configure().locations("classpath:db/migration").dataSource(dataSource);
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

    private void assertSchemaCompleteUpTo(int version) throws Exception {
        var report = MySqlPreflightTest.preflight(dataSource);
        assertEquals(List.of(), MySqlPreflightTest.differences(report));
        List<String> states = MySqlPreflightTest.states(report);
        assertTrue(states.subList(0, version).stream().allMatch("COMPLETE"::equals), states.toString());
        assertTrue(states.subList(version, states.size()).stream().allMatch("NOT APPLIED"::equals), states.toString());
    }

    private void insertSampleData() {
        jdbc.update("insert into workspace(w_id, workspace_name, status) values (1, 'W', 'Active')");
        jdbc.update("insert into department(dept_id, w_id, status) values ('D1', 1, 'Active')");
        jdbc.update("insert into registration(work_email, application_status, workspace_id, department_id) values ('a@example.com', 'Pending', 1, 'D1')");
    }

    private void assertSampleDataKept() {
        assertEquals("a@example.com", jdbc.queryForObject("select work_email from registration", String.class));
        assertEquals(1, jdbc.queryForObject("select count(*) from department", Integer.class));
    }

    private void adoptWithBaseline8(String historyTable) throws Exception {
        assertSchemaCompleteUpTo(8);
        assertEquals(1, flyway().table(historyTable).baselineOnMigrate(true).baselineVersion("8").load().migrate().migrationsExecuted, "only V9");
        assertSchemaCompleteUpTo(9);
        flyway().table(historyTable).load().validate();
        assertEquals(0, flyway().table(historyTable).load().migrate().migrationsExecuted);
    }

    @Test
    void newInstallationRunsTheCompleteSchemaInsteadOfV1ToV8() throws Exception {
        flyway().target("8").load().migrate();
        assertEquals(List.of("B8__complete_schema.sql"), jdbc.queryForList("select script from flyway_schema_history", String.class));
        assertSchemaCompleteUpTo(8);
        flyway().load().migrate();
        assertSchemaCompleteUpTo(9);
        flyway().load().validate();
    }

    @Test
    void completeSchemaWithoutHistoryIsBaselinedAt8() throws Exception {
        for (int version = 1; version <= 8; version++) {
            assertEquals(List.of(), force(MigrationFiles.corrected(version)));
        }
        insertSampleData();
        adoptWithBaseline8("flyway_schema_history");
        assertSampleDataKept();
    }

    @Test
    void failedV1WithHistoryIsCompletedAndKeepsItsOldHistory(@TempDir Path published) throws Exception {
        // what the published files leave behind on MySQL: the tables of V1 and one failed history row
        String v1 = "V1__initial_schema.sql";
        Files.copy(Path.of("src/main/resources/db/migration", v1), published.resolve(v1));
        assertThrows(FlywayException.class, () -> flyway().locations("filesystem:" + published).load().migrate());
        insertSampleData();
        List<Map<String, Object>> oldHistory = jdbc.queryForList("select * from flyway_schema_history order by installed_rank");
        assertEquals(false, oldHistory.get(0).get("success"));
        assertThrows(FlywayException.class, () -> flyway().load().migrate(), "the old history can never continue");

        completePartialSchema();
        adoptWithBaseline8(NEW_HISTORY);

        assertSampleDataKept();
        assertEquals(oldHistory, jdbc.queryForList("select * from flyway_schema_history order by installed_rank"));
    }

    @Test
    void historyBaselinedAt1CannotContinueAndIsAdoptedTheSameWay() throws Exception {
        assertEquals(List.of(), force(MigrationFiles.corrected(1)));
        assertThrows(FlywayException.class, () -> flyway().baselineOnMigrate(true).baselineVersion("1").load().migrate());
        insertSampleData();
        completePartialSchema();
        adoptWithBaseline8(NEW_HISTORY);
        assertSampleDataKept();
    }

    @Test
    void schemaLeftByRunningAllPublishedFilesPastTheirErrorsIsCompleted() throws Exception {
        for (int version = 1; version <= 8; version++) {
            force(MigrationFiles.original(version));
        }
        insertSampleData();
        assertFalse(MySqlPreflightTest.differences(MySqlPreflightTest.preflight(dataSource)).isEmpty());
        completePartialSchema();
        adoptWithBaseline8("flyway_schema_history");
        assertSampleDataKept();
    }

    @Test
    void differentColumnIsNotHiddenByCompletingTheSchema() throws Exception {
        force(MigrationFiles.original(1));
        jdbc.execute("ALTER TABLE registration MODIFY phn_num VARCHAR(10)");
        completePartialSchema();
        assertEquals(List.of("DIFFERENT COLUMN registration phn_num"), MySqlPreflightTest.differences(MySqlPreflightTest.preflight(dataSource)));
    }
}
