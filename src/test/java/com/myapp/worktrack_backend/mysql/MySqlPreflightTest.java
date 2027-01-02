package com.myapp.worktrack_backend.mysql;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.ColumnMapRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapperResultSetExtractor;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Proves that scripts/migration_preflight.sql recognizes untouched, migrated, half-migrated and altered databases. */
@EnabledIfEnvironmentVariable(named = ScratchMySqlDatabase.ENV_URL, matches = ".+")
class MySqlPreflightTest {
    private static final int LATEST = 11;

    private final ScratchMySqlDatabase db = ScratchMySqlDatabase.create();
    private final DriverManagerDataSource dataSource = new DriverManagerDataSource(
            db.url(), ScratchMySqlDatabase.username(), ScratchMySqlDatabase.password());
    private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);

    private void migrateTo(int version) {
        Flyway.configure().locations("classpath:db/migration").dataSource(dataSource).target(String.valueOf(version)).load().migrate();
    }

    /** Runs the script as a client would and returns its result sets by the first digit of their section. */
    private Map<Character, List<Map<String, Object>>> preflight() throws Exception {
        return preflight(dataSource);
    }

    private static List<String> statements() throws Exception {
        String sql = Files.readString(Path.of("scripts/migration_preflight.sql")).replace("\r", "").lines()
                .filter(line -> !line.startsWith("--")).collect(Collectors.joining("\n"));
        return Arrays.stream(sql.split(";\n")).filter(s -> !s.isBlank()).toList();
    }

    static Map<Character, List<Map<String, Object>>> preflight(DataSource dataSource) throws Exception {
        Map<Character, List<Map<String, Object>>> sections = new HashMap<>();
        try (Connection c = dataSource.getConnection(); Statement s = c.createStatement()) {
            for (String statement : statements()) {
                if (s.execute(statement)) {
                    try (ResultSet rs = s.getResultSet()) {
                        for (Map<String, Object> row : new RowMapperResultSetExtractor<>(new ColumnMapRowMapper()).extractData(rs)) {
                            sections.computeIfAbsent(row.get("section").toString().charAt(0), k -> new ArrayList<>()).add(row);
                        }
                    }
                }
            }
        }
        return sections;
    }

    private static String verdict(Map<Character, List<Map<String, Object>>> report) {
        return report.get('1').get(0).get("verdict").toString();
    }

    static List<String> states(Map<Character, List<Map<String, Object>>> report) {
        return report.get('2').stream().map(r -> r.get("state").toString()).toList();
    }

    static List<String> differences(Map<Character, List<Map<String, Object>>> report) {
        return report.getOrDefault('3', List.of()).stream()
                .map(r -> r.get("problem") + " " + r.get("kind") + " " + r.get("table_name") + " " + r.get("object_name")).toList();
    }

    @Test
    void emptyDatabaseIsReportedEmptyAndStaysEmpty() throws Exception {
        for (int run = 0; run < 2; run++) {
            var report = preflight();
            assertTrue(verdict(report).startsWith("EMPTY"), verdict(report));
            assertEquals(LATEST, states(report).stream().filter("NOT APPLIED"::equals).count());
        }
        assertEquals(0, jdbc.queryForObject("select count(*) from information_schema.tables where table_schema = database()", Integer.class));
    }

    /** V1 to V8 are frozen with their errors, so each step runs here with the two known corrections. */
    @Test
    void everyMigrationStepIsRecognizedExactly() throws Exception {
        for (int version = 1; version <= LATEST; version++) {
            for (String statement : MigrationFiles.corrected(version)) {
                jdbc.execute(statement);
            }
            int applied = version;
            var report = preflight();
            assertEquals(IntStream.rangeClosed(1, LATEST).mapToObj(v -> v <= applied ? "COMPLETE" : "NOT APPLIED").toList(), states(report), "after V" + version);
            assertEquals(List.of(), differences(report), "after V" + version);
            assertTrue(verdict(report).startsWith("BLOCKED: WorkTrack tables exist without"), verdict(report));
        }
    }

    @Test
    void failedFirstMigrationIsDetectedWithAndWithoutItsHistory(@TempDir Path original) throws Exception {
        String v1 = new String(getClass().getResourceAsStream("/db/migration/V1__initial_schema.sql").readAllBytes());
        Files.writeString(original.resolve("V1__initial_schema.sql"), // the original text, whether or not the correction was applied
                v1.replace("CREATE INDEX IF NOT EXISTS", "CREATE INDEX").replace("CREATE INDEX", "CREATE INDEX IF NOT EXISTS"));
        Flyway broken = Flyway.configure().locations("filesystem:" + original).dataSource(dataSource).load();
        assertThrows(FlywayException.class, broken::migrate);

        var report = preflight();
        assertTrue(verdict(report).startsWith("BLOCKED: Flyway history"), verdict(report));
        assertEquals(1, report.get('4').size());
        assertEquals("PARTIAL", states(report).get(0));

        jdbc.execute("DROP TABLE flyway_schema_history");
        report = preflight();
        assertTrue(verdict(report).startsWith("BLOCKED: WorkTrack tables exist without Flyway history"), verdict(report));
        assertEquals("PARTIAL", states(report).get(0));
        assertEquals(List.of("MISSING INDEX emp_workspace idx_emp_workspace_dept", "MISSING INDEX emp_workspace idx_emp_workspace_work_id",
                "MISSING INDEX registration idx_registration_email", "MISSING INDEX registration idx_registration_uuid"), differences(report));
    }

    @Test
    void alteredColumnsIndexesConstraintsAndTriggersAreReported() throws Exception {
        migrateTo(LATEST);
        jdbc.execute("DROP TABLE flyway_schema_history");
        jdbc.execute("ALTER TABLE project MODIFY name VARCHAR(100) NOT NULL, ADD COLUMN extra_note INT, ADD CONSTRAINT chk_extra CHECK (extra_note > 0)");
        jdbc.execute("ALTER TABLE emp_workspace DROP FOREIGN KEY fk_emp_workspace_department");
        jdbc.execute("ALTER TABLE sprints DROP INDEX uq_project_one_active_sprint, ADD INDEX uq_project_one_active_sprint (project_id, active_sprint_guard)");
        jdbc.execute("CREATE TRIGGER trg_extra BEFORE INSERT ON login FOR EACH ROW SET NEW.must_change_password = TRUE");
        jdbc.execute("CREATE TABLE unrelated (id INT)");

        var report = preflight();
        assertTrue(verdict(report).startsWith("BLOCKED: WorkTrack tables exist without Flyway history"), verdict(report));
        assertEquals(Set.of(
                "DIFFERENT COLUMN project name", "UNEXPECTED COLUMN project extra_note", "UNEXPECTED CHECK project chk_extra",
                "MISSING FOREIGN KEY emp_workspace fk_emp_workspace_department", "DIFFERENT INDEX sprints uq_project_one_active_sprint",
                "UNEXPECTED TRIGGER login trg_extra", "UNEXPECTED TABLE unrelated "), Set.copyOf(differences(report)));
    }

    @Test
    void databaseWithOnlyOtherTablesIsNotCalledEmpty() throws Exception {
        jdbc.execute("CREATE TABLE unrelated (id INT)");
        assertTrue(verdict(preflight()).startsWith("BLOCKED: the database holds other tables"));
    }

    /** In a grant "_" matches any character, so a grant on similar_a looks as if it covered similarxa. */
    @Test
    void privilegesOnASimilarlyNamedDatabaseNeverProveThatThisOneIsEmpty() throws Exception {
        String id = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String selected = "worktrackit" + id + "xdb", similar = "worktrackit" + id + "_db", user = "wt_" + id, password = UUID.randomUUID() + "-Aa1";
        try {
            jdbc.execute("CREATE DATABASE " + selected);
            jdbc.execute("CREATE DATABASE " + similar);
            jdbc.execute("CREATE TABLE " + selected + ".hidden (id INT)");
            jdbc.execute("CREATE USER '" + user + "'@'%' IDENTIFIED BY '" + password + "'");
            jdbc.execute("GRANT SELECT, TRIGGER ON `" + similar + "`.* TO '" + user + "'@'%'");
            jdbc.execute("GRANT EVENT ON `" + selected + "`.* TO '" + user + "'@'%'"); // may open the database but not see its tables

            var limited = new DriverManagerDataSource(db.urlOf(selected), user, password);
            assertEquals(0, new JdbcTemplate(limited).queryForObject("select count(*) from information_schema.tables where table_schema = database()", Integer.class), "the table is hidden");
            assertTrue(verdict(preflight(limited)).startsWith("CANNOT CONFIRM"), verdict(preflight(limited)));

            // the database that the grant names exactly is confirmed
            assertTrue(verdict(preflight(new DriverManagerDataSource(db.urlOf(similar), user, password))).startsWith("EMPTY"));

            // unless a more specific grant overrides that one and hides the tables again
            jdbc.execute("CREATE TABLE " + similar + ".hidden (id INT)");
            String escaped = "`" + similar.replace("_", "\\_") + "`.*";
            jdbc.execute("GRANT EVENT ON " + escaped + " TO '" + user + "'@'%'");
            assertTrue(verdict(preflight(new DriverManagerDataSource(db.urlOf(similar), user, password))).startsWith("CANNOT CONFIRM"));

            // and so is the selected one, once it is granted exactly: the table becomes visible
            jdbc.execute("GRANT SELECT, TRIGGER ON `" + selected + "`.* TO '" + user + "'@'%'");
            assertTrue(verdict(preflight(limited)).startsWith("BLOCKED: the database holds other tables"));
        } finally {
            jdbc.execute("DROP USER IF EXISTS '" + user + "'@'%'");
            jdbc.execute("DROP DATABASE IF EXISTS " + selected);
            jdbc.execute("DROP DATABASE IF EXISTS " + similar);
        }
    }

    /** One throwaway account. Each test creates and removes its own databases and accounts. */
    private final class Grants implements AutoCloseable {
        final String id = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        final String user = "wt_" + id;
        final String password = UUID.randomUUID() + "-Aa1";
        private final List<String> databases = new ArrayList<>(), accounts = new ArrayList<>();

        Grants() {
            account(user);
        }

        void account(String name) {
            jdbc.execute("CREATE USER '" + name + "'@'%' IDENTIFIED BY '" + password + "'");
            accounts.add(name);
        }

        String database(String name) {
            jdbc.execute("CREATE DATABASE `" + name + "`");
            databases.add(name);
            return name;
        }

        void grant(String privileges, String on, String to) {
            jdbc.execute("GRANT " + privileges + " ON " + on + " TO '" + to + "'@'%'");
        }

        String verdictFor(String database, String account) throws Exception {
            return verdict(preflight(new DriverManagerDataSource(db.urlOf(database), account, password)));
        }

        @Override
        public void close() {
            accounts.forEach(name -> jdbc.execute("DROP USER IF EXISTS '" + name + "'@'%'"));
            databases.forEach(name -> jdbc.execute("DROP DATABASE IF EXISTS `" + name + "`"));
        }
    }

    private static void startsWith(String expected, String actual) {
        assertTrue(actual.startsWith(expected), actual);
    }

    private void assumeCaseSensitiveNames() {
        assumeTrue(jdbc.queryForObject("select @@lower_case_table_names", Integer.class) == 0,
                "this server stores names in lower case, so two names that differ only in letter case cannot exist");
    }

    /** Two databases whose names differ only in letter case. The grant on one proves nothing about the other. */
    @ParameterizedTest
    @CsvSource({"WorkTrackIt, worktrackit", "worktrackit, WorkTrackIt", "worktrackit, WORKTRACKIT"})
    void aGrantOnTheSameNameInOtherLetterCaseProvesNothing(String selectedPrefix, String grantedPrefix) throws Exception {
        assumeCaseSensitiveNames();
        try (Grants g = new Grants()) {
            String selected = g.database(selectedPrefix + g.id), granted = g.database(grantedPrefix + g.id);
            g.grant("EVENT", "`" + selected + "`.*", g.user); // may open the database but not see its tables
            g.grant("SELECT, TRIGGER", "`" + granted + "`.*", g.user);

            startsWith("CANNOT CONFIRM: the account needs", g.verdictFor(selected, g.user));
            jdbc.execute("CREATE TABLE `" + selected + "`.hidden (id INT)");
            startsWith("CANNOT CONFIRM: the account needs", g.verdictFor(selected, g.user));
            startsWith("EMPTY", g.verdictFor(granted, g.user)); // named exactly, and the other table is not counted here

            g.grant("SELECT, TRIGGER", "`" + selected + "`.*", g.user);
            startsWith("BLOCKED: the database holds other tables", g.verdictFor(selected, g.user));
        }
    }

    /** {db} is the selected database, whose name contains "_", which is a wildcard in a grant unless it is escaped. */
    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', quoteCharacter = '"', value = {
            "exact grant                 | SELECT, TRIGGER on `{db}`.*                                         | EMPTY",
            "global grant                | SELECT, TRIGGER on *.*                                              | EMPTY",
            "global and exact combined   | SELECT on *.*; TRIGGER on `{db}`.*                                  | EMPTY",
            "similar name                | EVENT on `{db}`.*; SELECT, TRIGGER on `{db}2`.*                     | CANNOT CONFIRM",
            "percent wildcard            | SELECT, TRIGGER on `{prefix}%`.*                                    | CANNOT CONFIRM",
            "underscore wildcard         | SELECT, TRIGGER on `{wild}`.*                                       | CANNOT CONFIRM",
            "escaped name only           | SELECT, TRIGGER on `{escaped}`.*                                    | CANNOT CONFIRM",
            "exact plus a competing one  | SELECT, TRIGGER on `{db}`.*; EVENT on `{escaped}`.*                 | CANNOT CONFIRM",
            "SELECT only                 | SELECT on `{db}`.*                                                  | CANNOT CONFIRM",
            "TRIGGER only                | TRIGGER on `{db}`.*                                                 | CANNOT CONFIRM",
            "unrelated privilege         | EVENT on `{db}`.*                                                   | CANNOT CONFIRM",
            "grant on another table      | EVENT on `{db}`.*; SELECT, TRIGGER on `{db}`.later                  | CANNOT CONFIRM",
            "grant on a column           | EVENT on `{db}`.*; SELECT (id) on `{db}`.later                      | CANNOT CONFIRM"})
    void onlySufficientPrivilegesGiveAReliableEmpty(String name, String grants, String expected) throws Exception {
        try (Grants g = new Grants()) {
            String selected = g.database("worktrackit" + g.id + "_db");
            g.database(selected + "2");
            jdbc.execute("CREATE TABLE `" + selected + "`.later (id INT)"); // table and column grants need an existing table
            for (String grant : grants.split(";")) {
                String[] parts = grant.replace("{db}", selected).replace("{prefix}", "worktrackit" + g.id)
                        .replace("{wild}", "worktrackit" + g.id + "__b").replace("{escaped}", selected.replace("_", "\\_")).split(" on ");
                g.grant(parts[0].strip(), parts[1].strip(), g.user);
            }
            String occupied = g.verdictFor(selected, g.user);
            assertFalse(occupied.startsWith("EMPTY"), "a table exists: " + occupied);
            jdbc.execute("DROP TABLE `" + selected + "`.later");
            startsWith(expected, g.verdictFor(selected, g.user));
        }
    }

    @Test
    void privilegesReceivedThroughARoleDoNotCount() throws Exception {
        try (Grants g = new Grants()) {
            String selected = g.database("worktrackit" + g.id);
            String role = "wt_r" + g.id;
            g.account(role);
            g.grant("EVENT", "`" + selected + "`.*", g.user);
            g.grant("SELECT, TRIGGER", "`" + selected + "`.*", role);
            jdbc.execute("GRANT '" + role + "'@'%' TO '" + g.user + "'@'%'");
            jdbc.execute("SET DEFAULT ROLE ALL TO '" + g.user + "'@'%'");
            startsWith("CANNOT CONFIRM", g.verdictFor(selected, g.user));
        }
    }

    /** "name@x" must not be mistaken for the account "name", whose grants an account with access to mysql.* can see. */
    @Test
    void grantsOfAnotherAccountNeverCount() throws Exception {
        try (Grants g = new Grants()) {
            String selected = g.database("worktrackit" + g.id), tricky = g.user + "@x";
            g.account(tricky);
            g.grant("SELECT, TRIGGER", "`" + selected + "`.*", g.user);
            g.grant("EVENT", "`" + selected + "`.*", tricky);
            g.grant("SELECT", "mysql.*", tricky);
            jdbc.execute("CREATE TABLE `" + selected + "`.hidden (id INT)");
            startsWith("CANNOT CONFIRM: the account needs", g.verdictFor(selected, tricky));
        }
    }

    @Test
    void aTableNameInOtherLetterCaseIsNotTheWorkTrackTable() throws Exception {
        assumeCaseSensitiveNames();
        migrateTo(LATEST);
        jdbc.execute("RENAME TABLE in_app_notifications TO In_App_Notifications");
        List<String> differences = differences(preflight());
        assertTrue(differences.contains("UNEXPECTED TABLE In_App_Notifications "), differences.toString());
        assertTrue(differences.contains("MISSING TABLE in_app_notifications "), differences.toString());
    }

    private JdbcTemplate on(String database) {
        return new JdbcTemplate(new DriverManagerDataSource(db.urlOf(database), ScratchMySqlDatabase.username(), ScratchMySqlDatabase.password()));
    }

    private void createCompleteSchema(String database, String... changes) throws Exception {
        jdbc.execute("CREATE DATABASE IF NOT EXISTS `" + database + "`");
        for (String statement : MigrationFiles.completeSchema()) {
            on(database).execute(statement);
        }
        for (int version = 9; version <= LATEST; version++) { // B8 covers V1 to V8
            for (String statement : MigrationFiles.corrected(version)) {
                on(database).execute(statement);
            }
        }
        for (String change : changes) {
            on(database).execute(change);
        }
    }

    /** Everything that the script says about the selected database itself. Section 5 lists the whole server. */
    private Map<Character, List<Map<String, Object>>> ownSections(String database) throws Exception {
        var report = preflight(on(database).getDataSource());
        report.remove('5');
        return report;
    }

    private static Set<String> found(Map<Character, List<Map<String, Object>>> report) {
        return report.getOrDefault('3', List.of()).stream()
                .map(r -> r.get("problem") + " " + r.get("object_name") + ": " + r.get("found")).collect(Collectors.toSet());
    }

    /** Same tables, foreign keys and checks in two databases whose names differ only in letter case, with other definitions. */
    @ParameterizedTest
    @CsvSource({"WorkTrackIt, worktrackit", "worktrackit, WorkTrackIt", "worktrackit, WORKTRACKIT"})
    void aDatabaseWithTheSameNameInOtherLetterCaseChangesNothing(String onePrefix, String otherPrefix) throws Exception {
        assumeCaseSensitiveNames();
        try (Grants g = new Grants()) {
            String one = g.database(onePrefix + g.id), other = g.database(otherPrefix + g.id);
            String[] oneChanges = {"ALTER TABLE project ADD CONSTRAINT chk_case CHECK (workspace_id > 1)"};
            String[] otherChanges = {"ALTER TABLE project ADD CONSTRAINT chk_case CHECK (workspace_id > 2)",
                    "ALTER TABLE login DROP FOREIGN KEY fk_login_employee",
                    "ALTER TABLE login ADD CONSTRAINT fk_login_employee FOREIGN KEY (employee_id) REFERENCES employee (employee_id) ON DELETE CASCADE",
                    "ALTER TABLE work_items DROP FOREIGN KEY fk_work_item_parent",
                    "ALTER TABLE work_items ADD CONSTRAINT fk_work_item_parent FOREIGN KEY (assignee_id) REFERENCES employee (employee_id)",
                    "ALTER TABLE sprints DROP FOREIGN KEY fk_sprint_project"};

            // each database while the other one does not exist
            jdbc.execute("DROP DATABASE `" + one + "`");
            createCompleteSchema(other, otherChanges);
            var otherAlone = ownSections(other);
            jdbc.execute("DROP DATABASE `" + other + "`");
            createCompleteSchema(one, oneChanges);
            var oneAlone = ownSections(one);

            assertEquals(Set.of("UNEXPECTED chk_case: (`workspace_id` > 1)"), found(oneAlone));
            assertEquals(Collections.nCopies(LATEST, "COMPLETE"), states(oneAlone));
            assertEquals(Set.of("UNEXPECTED chk_case: (`workspace_id` > 2)", "MISSING fk_sprint_project: null",
                    "DIFFERENT fk_login_employee: (employee_id) -> employee (employee_id) ON DELETE CASCADE ON UPDATE NO ACTION",
                    "DIFFERENT fk_work_item_parent: (assignee_id) -> employee (employee_id) ON DELETE NO ACTION ON UPDATE NO ACTION"), found(otherAlone));

            // both together
            createCompleteSchema(other, otherChanges);
            assertEquals(oneAlone, ownSections(one));
            assertEquals(otherAlone, ownSections(other));
            var servers = preflight(on(one).getDataSource()).get('5').stream().map(r -> r.get("database_name").toString()).toList();
            assertTrue(servers.containsAll(List.of(one, other)), servers.toString());

            // whatever happens to the other one: a history, no foreign keys and checks, no tables, no database
            on(other).execute("CREATE TABLE flyway_schema_history (installed_rank INT, version INT, script INT, checksum INT, installed_on INT, success INT)");
            startsWith("BLOCKED: Flyway history", verdict(ownSections(other)));
            assertEquals(oneAlone, ownSections(one));
            on(other).execute("ALTER TABLE project DROP CHECK chk_case");
            on(other).execute("ALTER TABLE login DROP FOREIGN KEY fk_login_employee");
            assertEquals(oneAlone, ownSections(one));
            jdbc.execute("DROP DATABASE `" + other + "`");
            jdbc.execute("CREATE DATABASE `" + other + "`");
            assertEquals(oneAlone, ownSections(one));
            startsWith("EMPTY", verdict(ownSections(other)));
            jdbc.execute("DROP DATABASE `" + other + "`");
            assertEquals(oneAlone, ownSections(one));
        }
    }

    /** The definition matches in every other respect, so only the name of the referenced database gives it away. */
    @Test
    void aForeignKeyIntoADatabaseWithTheSameNameInOtherLetterCaseIsReported() throws Exception {
        assumeCaseSensitiveNames();
        try (Grants g = new Grants()) {
            String other = "worktrackit" + g.id, selected = "WorkTrackIt" + g.id;
            g.database(selected); // removed first, because its foreign key needs the other one
            g.database(other);
            createCompleteSchema(other);
            createCompleteSchema(selected, "ALTER TABLE login DROP FOREIGN KEY fk_login_employee",
                    "ALTER TABLE login ADD CONSTRAINT fk_login_employee FOREIGN KEY (employee_id) REFERENCES `" + other + "`.employee (employee_id)");
            assertEquals(Set.of("DIFFERENT fk_login_employee: (employee_id) -> " + other + ".employee (employee_id) ON DELETE NO ACTION ON UPDATE NO ACTION"),
                    found(ownSections(selected)));
            assertEquals(Set.of(), found(ownSections(other)));
        }
    }

    @Test
    void tablesInOneDatabaseThatDifferOnlyInLetterCaseAreKeptApart() throws Exception {
        assumeCaseSensitiveNames();
        for (String statement : MigrationFiles.completeSchema()) {
            jdbc.execute(statement);
        }
        jdbc.execute("CREATE TABLE Login (employee_id BIGINT, UNIQUE KEY work_email (employee_id), "
                + "CONSTRAINT fk_upper FOREIGN KEY (employee_id) REFERENCES employee (employee_id), CONSTRAINT chk_upper CHECK (employee_id > 0))");
        assertEquals(List.of("UNEXPECTED TABLE Login "), differences(preflight()));
    }

    @Test
    void aTableNamedLikeTheHistoryInOtherLetterCaseIsReported() throws Exception {
        assumeCaseSensitiveNames();
        migrateTo(LATEST);
        jdbc.execute("CREATE TABLE Flyway_Schema_History (id INT)");
        assertEquals(List.of("UNEXPECTED TABLE Flyway_Schema_History "), differences(preflight()));
    }

    /** KEY_COLUMN_USAGE also lists unique indexes, and an index may have the name of a foreign key. */
    @Test
    void aUniqueIndexNamedLikeAForeignKeyDoesNotChangeTheForeignKey() throws Exception {
        for (String statement : MigrationFiles.completeSchema()) {
            jdbc.execute(statement);
        }
        jdbc.execute("ALTER TABLE login ADD UNIQUE INDEX fk_login_employee (work_email)");
        assertEquals(List.of("UNEXPECTED INDEX login fk_login_employee"), differences(preflight()));
    }

    @Test
    void scriptContainsOnlyReadingStatements() throws Exception {
        for (String statement : statements()) {
            assertTrue(statement.strip().matches("(?s)(SELECT |SET NAMES |SET SESSION group_concat_max_len |SET SESSION sql_mode |SET @(?!@)|START TRANSACTION READ ONLY|PREPARE |EXECUTE |DEALLOCATE |COMMIT).*"), statement);
        }
        assertEquals("START TRANSACTION READ ONLY", statements().get(1).strip());
    }

    @Test
    void everyHistoryTableIsListed() throws Exception {
        migrateTo(LATEST);
        jdbc.execute("CREATE TABLE second_history LIKE flyway_schema_history");
        jdbc.execute("INSERT INTO second_history SELECT * FROM flyway_schema_history");
        var report = preflight();
        assertEquals(2 * 4, report.get('4').size()); // B8 and V9 to V11 in each
        assertEquals(List.of(), differences(report));
    }
}
