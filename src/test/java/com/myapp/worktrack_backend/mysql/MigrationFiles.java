package com.myapp.worktrack_backend.mysql;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Splits migration files into single statements. */
final class MigrationFiles {
    private static final Path DIRECTORY = Path.of("src/main/resources/db/migration");

    private MigrationFiles() {
    }

    static List<String> original(int version) throws IOException {
        return statements("V" + version + "__");
    }

    static List<String> corrected(int version) throws IOException {
        return original(version).stream().map(s -> s
                .replace("CREATE INDEX IF NOT EXISTS", "CREATE INDEX")
                .replaceFirst("^ALTER TABLE sprint\\s", "ALTER TABLE sprints ")).toList();
    }

    static List<String> completeSchema() throws IOException {
        return statements("B8__");
    }

    private static List<String> statements(String prefix) throws IOException {
        try (Stream<Path> files = Files.list(DIRECTORY)) {
            Path file = files.filter(f -> f.getFileName().toString().startsWith(prefix)).findFirst().orElseThrow();
            String sql = Files.readAllLines(file).stream().filter(l -> !l.strip().startsWith("--")).collect(Collectors.joining("\n"));
            return Arrays.stream(sql.split(";")).map(String::strip).filter(s -> !s.isEmpty()).toList();
        }
    }
}
