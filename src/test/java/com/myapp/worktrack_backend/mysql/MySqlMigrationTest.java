package com.myapp.worktrack_backend.mysql;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.junit.jupiter.api.Assertions.*;

/** Runs the committed migrations on real MySQL. H2 accepts SQL that MySQL rejects. */
@EnabledIfEnvironmentVariable(named = ScratchMySqlDatabase.ENV_URL, matches = ".+")
class MySqlMigrationTest {

    private final ScratchMySqlDatabase db = ScratchMySqlDatabase.create();
    private final JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(
            db.url(), ScratchMySqlDatabase.username(), ScratchMySqlDatabase.password()));

    private FluentConfiguration flyway() {
        return Flyway.configure().locations("classpath:db/migration")
                .dataSource(db.url(), ScratchMySqlDatabase.username(), ScratchMySqlDatabase.password());
    }

    private int count(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }

    @Test
    void emptyDatabaseMigratesToTheLatestVersion() {
        assertEquals(9, flyway().load().migrate().migrationsExecuted);
        assertEquals(14, count("select count(*) from information_schema.tables where table_schema = database() and table_name <> 'flyway_schema_history'"));
        assertEquals(19, count("select count(*) from information_schema.referential_constraints where constraint_schema = database()"));
        assertEquals(0, flyway().load().migrate().migrationsExecuted, "a second run must do nothing");
    }

    @Test
    void schemaContainingOnlyV1IsUpgradedFromABaseline() {
        flyway().target("1").load().migrate();
        jdbc.execute("DROP TABLE flyway_schema_history"); // a schema that was created without Flyway
        jdbc.update("insert into workspace(w_id, workspace_name, status) values (1, 'W', 'Active')");

        assertEquals(8, flyway().baselineOnMigrate(true).baselineVersion("1").load().migrate().migrationsExecuted);
        assertEquals(1, count("select count(*) from workspace"));
    }

    @Test
    void v9KeepsRegistrationHistoryAndAllowsOnePendingPerEmail() {
        flyway().target("8").load().migrate();
        jdbc.update("insert into workspace(w_id, status) values (1, 'Active')");
        jdbc.update("insert into department(dept_id, w_id, status) values ('D1', 1, 'Active')");
        String insert = "insert into registration(work_email, application_status, workspace_id, department_id) values ('a@example.com', ?, 1, 'D1')";
        jdbc.update(insert, "Rejected");
        jdbc.update(insert, "Rejected");
        jdbc.update(insert, "Pending");

        flyway().load().migrate();

        assertEquals(3, count("select count(*) from registration"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(insert, "Pending"));
        assertDoesNotThrow(() -> jdbc.update(insert, "Rejected"));
    }

    @Test
    void databaseAllowsOnlyOneActiveSprintPerProject() {
        flyway().load().migrate();
        jdbc.update("insert into workspace(w_id, status) values (1, 'Active')");
        jdbc.update("insert into department(dept_id, w_id, status) values ('D1', 1, 'Active')");
        jdbc.update("insert into project(project_id, project_key, name, workspace_id, dept_id, created_by_emp_id, created_at, updated_at) values (1, 'P', 'P', 1, 'D1', 'EM1', now(), now())");
        String insert = "insert into sprints(project_id, name, start_date, end_date, state, created_by_emp_id, created_at, updated_at) values (1, 's', now(), now(), ?, 'EM1', now(), now())";
        jdbc.update(insert, "PLANNED");
        jdbc.update(insert, "PLANNED");
        jdbc.update(insert, "ACTIVE");
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(insert, "ACTIVE"));
    }
}
