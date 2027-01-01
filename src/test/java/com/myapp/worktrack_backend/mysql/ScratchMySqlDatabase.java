package com.myapp.worktrack_backend.mysql;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

/**
 * Creates a new, randomly named database on the server given by WORKTRACK_TEST_MYSQL_URL
 * (for example jdbc:mysql://127.0.0.1:3306/) and drops that same database when the JVM exits.
 * It never opens an existing database. Use a throwaway server, never a shared or production one.
 */
final class ScratchMySqlDatabase {
    static final String ENV_URL = "WORKTRACK_TEST_MYSQL_URL";

    private final String name = "worktrack_it_" + UUID.randomUUID().toString().replace("-", "");

    private ScratchMySqlDatabase() {
    }

    static ScratchMySqlDatabase create() {
        ScratchMySqlDatabase db = new ScratchMySqlDatabase();
        db.onServer("CREATE DATABASE " + db.name);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> db.onServer("DROP DATABASE " + db.name)));
        return db;
    }

    String url() {
        return urlOf(name);
    }

    String urlOf(String database) {
        return serverUrl() + database + "?useSSL=false&allowPublicKeyRetrieval=true";
    }

    static String username() {
        return System.getenv().getOrDefault("WORKTRACK_TEST_MYSQL_USERNAME", "root");
    }

    static String password() {
        return System.getenv().getOrDefault("WORKTRACK_TEST_MYSQL_PASSWORD", "");
    }

    private static String serverUrl() {
        String url = System.getenv(ENV_URL);
        return url.endsWith("/") ? url : url + "/";
    }

    private void onServer(String sql) {
        try (Connection c = DriverManager.getConnection(serverUrl() + "?useSSL=false&allowPublicKeyRetrieval=true", username(), password());
             Statement s = c.createStatement()) {
            s.execute(sql);
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }
}
