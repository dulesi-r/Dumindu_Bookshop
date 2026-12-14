
package lk.dumindu.bookshop.service;

import lk.dumindu.bookshop.config.AppConfig;
import lk.dumindu.bookshop.config.DBConnection;
import lk.dumindu.bookshop.model.Session;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class DatabaseBackupService {

    private static final String MYSQL_BIN =
            "/usr/local/mysql-26.7.0-macos15-arm64/bin/mysql";

    private static final String MYSQLDUMP_BIN =
            "/usr/local/mysql-26.7.0-macos15-arm64/bin/mysqldump";

    private String host() {
        return AppConfig.get("db.host", "localhost");
    }

    private String port() {
        return AppConfig.get("db.port", "3306");
    }

    private String user() {
        return AppConfig.get(
                "backup.db.username",
                AppConfig.get("db.username", "")
        );
    }

    private String password() {
        return AppConfig.get(
                "backup.db.password",
                AppConfig.get("db.password", "")
        );
    }

    private String sourceDatabase() {
        String url = AppConfig.get(
                "db.url",
                "jdbc:mysql://localhost:3306/dumindu_bookshop"
        );

        java.util.regex.Matcher matcher =
                java.util.regex.Pattern.compile(
                        "^jdbc:mysql://[^/]+/([A-Za-z0-9_]{1,64})(?:[?;].*)?$"
                ).matcher(url);

        if (!matcher.matches()) {
            throw new IllegalStateException(
                    "db.url must identify one MySQL database."
            );
        }

        return matcher.group(1);
    }

    private void requireDbCredentials() {
        if (user().isBlank()
                || password().isBlank()
                || password().contains("CHANGE_ME")
                || password().contains("REPLACE_WITH")) {

            throw new IllegalStateException(
                    "MySQL backup credentials are not configured. " +
                            "Check the existing db.properties settings."
            );
        }

        sourceDatabase();
    }

    private ProcessBuilder authenticated(List<String> command) {
        ProcessBuilder builder = new ProcessBuilder(command);

        builder.redirectError(ProcessBuilder.Redirect.INHERIT);

        builder.environment().put("MYSQL_PWD", password());

        return builder;
    }

    private String timestamp() {
        return LocalDateTime.now().format(
                DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
        );
    }

    private Path defaultBackupPath() throws IOException {
        Path directory = Path.of("backups").toAbsolutePath();

        Files.createDirectories(directory);

        return directory.resolve(
                sourceDatabase() + "_" + timestamp() + ".sql"
        );
    }

    private Path prepareOutputPath(Path requestedPath)
            throws IOException {

        Path output = requestedPath.toAbsolutePath().normalize();

        if (Files.exists(output) && Files.isDirectory(output)) {
            output = output.resolve(
                    sourceDatabase() + "_" + timestamp() + ".sql"
            );
        }

        String fileName = output.getFileName().toString();

        if (!fileName.toLowerCase(Locale.ROOT).endsWith(".sql")) {
            output = output.resolveSibling(fileName + ".sql");
        }

        Path parent = output.getParent();

        if (parent != null) {
            Files.createDirectories(parent);
        }

        if (Files.exists(output)) {
            throw new IOException(
                    "Backup file already exists. Choose another filename: "
                            + output
            );
        }

        return output;
    }

    public Path backup() throws Exception {
        return backup(defaultBackupPath());
    }

    public Path backup(Path requestedPath) throws Exception {

        requireDbCredentials();

        PermissionService.require(
                PermissionService.Permission.SETTINGS
        );

        if (requestedPath == null) {
            throw new IllegalArgumentException(
                    "Please provide a backup file path."
            );
        }

        Path output = prepareOutputPath(requestedPath);

        Path temporary = output.resolveSibling(
                output.getFileName() + ".part"
        );

        List<String> command = List.of(
                MYSQLDUMP_BIN,
                "--host=" + host(),
                "--port=" + port(),
                "--user=" + user(),
                "--default-character-set=utf8mb4",
                "--single-transaction",
                "--quick",
                "--hex-blob",
                "--no-tablespaces",
                "--masking_policies=0",
                "--set-gtid-purged=OFF",
                "--routines",
                "--triggers",
                "--events",
                "--column-statistics=0",
                sourceDatabase()
        );

        try {
            int exitCode = authenticated(command)
                    .redirectOutput(temporary.toFile())
                    .start()
                    .waitFor();

            if (exitCode != 0
                    || !Files.isRegularFile(temporary)
                    || Files.size(temporary) == 0) {

                throw new IOException(
                        "MySQL database backup failed. Exit code: "
                                + exitCode
                );
            }

            try {
                Files.move(
                        temporary,
                        output,
                        StandardCopyOption.ATOMIC_MOVE
                );
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, output);
            }

            String hash = sha256(output);

            Files.writeString(
                    Path.of(output + ".sha256"),
                    hash + "  " + output.getFileName()
                            + System.lineSeparator(),
                    StandardCharsets.UTF_8
            );

            try (Connection connection = DBConnection.getConnection();
                 PreparedStatement statement = connection.prepareStatement(
                         "INSERT INTO audit_logs " +
                                 "(user_id, action, table_name, description) " +
                                 "VALUES (?, ?, ?, ?)"
                 )) {

                statement.setInt(1, Session.current().id());
                statement.setString(2, "BACKUP");
                statement.setString(3, "database");
                statement.setString(
                        4,
                        "Database backup created: "
                                + output.getFileName()
                                + " SHA256 "
                                + hash
                );

                statement.executeUpdate();
            }

            return output;

        } catch (Exception exception) {
            Files.deleteIfExists(temporary);
            throw exception;
        }
    }


    public void restore(
            Path backup,
            String targetDatabase
    ) throws Exception {

        requireDbCredentials();

        PermissionService.require(
                PermissionService.Permission.SETTINGS
        );

        if (targetDatabase == null
                || !targetDatabase.matches(
                "dumindu_bookshop_test_[A-Za-z0-9_]+"
        )) {
            throw new IllegalArgumentException(
                    "Restore is allowed only to a new " +
                            "dumindu_bookshop_test_... database."
            );
        }

        if (backup == null
                || !Files.isRegularFile(backup)
                || Files.size(backup) == 0) {

            throw new IllegalArgumentException(
                    "Select a valid SQL backup file."
            );
        }

        backup = backup.toAbsolutePath().normalize();

        // Verify original backup SHA-256
        String expectedHash = sha256(backup);

        Path hashFile = Path.of(backup + ".sha256");

        if (Files.exists(hashFile)) {

            String[] parts = Files.readString(
                    hashFile,
                    StandardCharsets.UTF_8
            ).trim().split("\\s+");

            if (parts.length == 0
                    || !parts[0].equalsIgnoreCase(expectedHash)) {

                throw new IOException(
                        "Backup SHA-256 verification failed. Restore refused."
                );
            }
        }

        // Reject unsafe database commands
        try (var lines = Files.lines(
                backup,
                StandardCharsets.UTF_8
        )) {

            if (lines.anyMatch(line ->
                    line.trim().matches(
                            "(?i)^(USE\\s+|CREATE\\s+DATABASE|DROP\\s+DATABASE).*"
                    ))) {

                throw new IllegalArgumentException(
                        "SQL backup contains database-selection or " +
                                "database-drop commands. Restore refused."
                );
            }
        }

        // Never overwrite an existing database
        ensureSchemaAbsent(targetDatabase);

        // Create a temporary sanitized copy.
        // The original backup file remains unchanged.
        Path restoreSql = null;

        try {

            String originalSql = Files.readString(
                    backup,
                    StandardCharsets.UTF_8
            );

            // Remove explicit DEFINER account assignments.
            // MySQL will use the importing account as the new definer.
            String sanitizedSql = java.util.regex.Pattern.compile(
                    "(?i)DEFINER\\s*=\\s*`[^`]+`@`[^`]+`"
            ).matcher(originalSql).replaceAll("");

            restoreSql = Files.createTempFile(
                    "dumindu-restore-",
                    ".sql"
            );

            Files.writeString(
                    restoreSql,
                    sanitizedSql,
                    StandardCharsets.UTF_8
            );

            System.out.println(
                    "Original backup SHA-256 verified."
            );

            System.out.println(
                    "Temporary SQL copy prepared without explicit DEFINER accounts."
            );

            // Create new test database
            run(List.of(
                    MYSQL_BIN,
                    "--host=" + host(),
                    "--port=" + port(),
                    "--user=" + user(),
                    "-e",
                    "CREATE DATABASE `" + targetDatabase +
                            "` CHARACTER SET utf8mb4 " +
                            "COLLATE utf8mb4_unicode_ci"
            ));

            // Import sanitized SQL file
            ProcessBuilder builder = authenticated(List.of(
                    MYSQL_BIN,
                    "--host=" + host(),
                    "--port=" + port(),
                    "--user=" + user(),
                    "--default-character-set=utf8mb4",
                    targetDatabase
            ));

            builder.redirectInput(restoreSql.toFile());

            int exitCode = builder.start().waitFor();

            if (exitCode != 0) {
                throw new IOException(
                        "Restore import failed. Exit code: "
                                + exitCode
                                + ". The test database may be incomplete."
                );
            }

            // Verify restored schema
            verifyRestoredSchema(targetDatabase);

            // Record audit log in original application database
            try (Connection connection = DBConnection.getConnection();
                 PreparedStatement statement = connection.prepareStatement(
                         "INSERT INTO audit_logs " +
                                 "(user_id, action, table_name, record_id, description) " +
                                 "VALUES (?, ?, ?, ?, ?)"
                 )) {

                statement.setInt(1, Session.current().id());
                statement.setString(2, "RESTORE_TEST");
                statement.setString(3, "database");
                statement.setString(4, targetDatabase);

                statement.setString(
                        5,
                        "Backup restored and base-table verification passed."
                );

                statement.executeUpdate();
            }

            System.out.println(
                    "DATABASE RESTORE COMPLETED SUCCESSFULLY"
            );

        } finally {

            // Always remove temporary SQL copy
            if (restoreSql != null) {
                Files.deleteIfExists(restoreSql);
            }
        }
    }


    private void ensureSchemaAbsent(String schema)
            throws SQLException {

        String url =
                "jdbc:mysql://" + host() + ":" + port() +
                        "/?serverTimezone=Asia/Colombo" +
                        "&useUnicode=true&characterEncoding=UTF-8";

        try (Connection connection =
                     DriverManager.getConnection(
                             url,
                             user(),
                             password()
                     );

             PreparedStatement statement =
                     connection.prepareStatement(
                             "SELECT COUNT(*) FROM " +
                                     "information_schema.SCHEMATA " +
                                     "WHERE SCHEMA_NAME=?"
                     )) {

            statement.setString(1, schema);

            try (ResultSet result = statement.executeQuery()) {

                result.next();

                if (result.getInt(1) > 0) {
                    throw new SQLException(
                            "Test database already exists. " +
                                    "Choose a new dumindu_bookshop_test_ name."
                    );
                }
            }
        }
    }

    private void verifyRestoredSchema(String schema)
            throws SQLException {

        String url =
                "jdbc:mysql://" + host() + ":" + port() +
                        "/" + schema +
                        "?serverTimezone=Asia/Colombo" +
                        "&useUnicode=true&characterEncoding=UTF-8";

        try (Connection connection =
                     DriverManager.getConnection(
                             url,
                             user(),
                             password()
                     );

             PreparedStatement statement =
                     connection.prepareStatement(
                             "SELECT COUNT(*) FROM " +
                                     "information_schema.TABLES " +
                                     "WHERE TABLE_SCHEMA=? " +
                                     "AND TABLE_TYPE='BASE TABLE'"
                     )) {

            statement.setString(1, schema);

            try (ResultSet result = statement.executeQuery()) {

                result.next();

                if (result.getInt(1) < 5) {
                    throw new SQLException(
                            "Restore verification failed. " +
                                    "Fewer than five base tables were found."
                    );
                }
            }
        }
    }

    private void run(List<String> command)
            throws Exception {

        int exitCode = authenticated(command)
                .start()
                .waitFor();

        if (exitCode != 0) {
            throw new IOException(
                    "MySQL command failed. Exit code: " + exitCode
            );
        }
    }

    private static String sha256(Path file)
            throws Exception {

        MessageDigest digest =
                MessageDigest.getInstance("SHA-256");

        try (InputStream input = Files.newInputStream(file)) {

            byte[] buffer = new byte[1024 * 1024];

            for (int count;
                 (count = input.read(buffer)) > 0; ) {

                digest.update(buffer, 0, count);
            }
        }

        return HexFormat.of().formatHex(digest.digest());
    }
}
