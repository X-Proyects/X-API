package com.fabian.xapi.database;

import org.bukkit.plugin.Plugin;

import javax.sql.DataSource;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lightweight automated schema migrator (similar to Flyway).
 * Applies SQL migration scripts (e.g. {@code V1__init.sql}, {@code V2__add_column.sql})
 * in numerical order within transactions, tracking applied migrations in {@code xapi_schema_history}.
 */
public class SchemaMigrator {

    private static final Pattern MIGRATION_NAME_PATTERN = Pattern.compile("^V(\\d+)__(.+)\\.sql$", Pattern.CASE_INSENSITIVE);

    private final Plugin plugin;
    private final DataSource dataSource;
    private final String tableName;

    public SchemaMigrator(Plugin plugin, DataSource dataSource) {
        this(plugin, dataSource, "xapi_schema_history");
    }

    public SchemaMigrator(Plugin plugin, DataSource dataSource, String tableName) {
        this.plugin = plugin;
        this.dataSource = dataSource;
        this.tableName = (tableName != null && !tableName.isEmpty()) ? tableName : "xapi_schema_history";
    }

    /**
     * Runs migration scripts matching {@code V{version}__{description}.sql} found in
     * the plugin's JAR under {@code resourceFolder}.
     *
     * @param scriptNames list of migration file names inside the jar resource folder (e.g. "V1__init.sql", "V2__add_index.sql")
     * @param resourceFolder folder inside the plugin jar (e.g. "migrations" or "db/migrations")
     * @return number of newly applied migrations
     */
    public synchronized int migrate(List<String> scriptNames, String resourceFolder) throws SQLException {
        if (dataSource == null) {
            throw new IllegalStateException("DataSource is null");
        }
        if (scriptNames == null || scriptNames.isEmpty()) {
            return 0;
        }

        ensureHistoryTable();
        Set<Integer> appliedVersions = getAppliedVersions();

        List<MigrationScript> pending = new ArrayList<>();
        for (String name : scriptNames) {
            if (name == null) continue;
            String cleanName = name.trim();
            Matcher matcher = MIGRATION_NAME_PATTERN.matcher(cleanName);
            if (matcher.matches()) {
                int version = Integer.parseInt(matcher.group(1));
                String desc = matcher.group(2).replace('_', ' ');
                if (!appliedVersions.contains(version)) {
                    String path = resourceFolder != null && !resourceFolder.isEmpty()
                            ? resourceFolder.replaceAll("/+$", "") + "/" + cleanName
                            : cleanName;
                    pending.add(new MigrationScript(version, desc, cleanName, path));
                }
            }
        }

        Collections.sort(pending, new Comparator<MigrationScript>() {
            @Override
            public int compare(MigrationScript a, MigrationScript b) {
                return Integer.compare(a.version, b.version);
            }
        });

        if (pending.isEmpty()) {
            return 0;
        }

        int executed = 0;
        for (MigrationScript script : pending) {
            applyMigration(script);
            executed++;
        }
        return executed;
    }

    private void ensureHistoryTable() throws SQLException {
        String createSql = "CREATE TABLE IF NOT EXISTS " + tableName + " ("
                + "version INT NOT NULL PRIMARY KEY, "
                + "description VARCHAR(200) NOT NULL, "
                + "script VARCHAR(100) NOT NULL, "
                + "installed_on TIMESTAMP DEFAULT CURRENT_TIMESTAMP, "
                + "success BOOLEAN NOT NULL"
                + ")";

        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute(createSql);
        }
    }

    private Set<Integer> getAppliedVersions() throws SQLException {
        Set<Integer> versions = new HashSet<>();
        String query = "SELECT version FROM " + tableName + " WHERE success = 1";
        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(query)) {
            while (rs.next()) {
                versions.add(rs.getInt(1));
            }
        }
        return versions;
    }

    private void applyMigration(MigrationScript script) throws SQLException {
        String sql = loadResourceSql(script.resourcePath);
        if (sql == null || sql.trim().isEmpty()) {
            throw new SQLException("Migration script not found or empty: " + script.resourcePath);
        }

        List<String> statements = splitStatements(sql);
        if (plugin != null) {
            plugin.getLogger().info("[Database] Applying migration V" + script.version + ": " + script.description);
        }

        try (Connection conn = dataSource.getConnection()) {
            boolean originalAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try (Statement stmt = conn.createStatement()) {
                for (String singleSql : statements) {
                    if (!singleSql.trim().isEmpty()) {
                        stmt.execute(singleSql);
                    }
                }

                String recordSql = "INSERT INTO " + tableName + " (version, description, script, success) VALUES (?, ?, ?, 1)";
                try (PreparedStatement ps = conn.prepareStatement(recordSql)) {
                    ps.setInt(1, script.version);
                    ps.setString(2, script.description);
                    ps.setString(3, script.scriptName);
                    ps.executeUpdate();
                }

                conn.commit();
            } catch (SQLException ex) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackEx) {
                    ex.addSuppressed(rollbackEx);
                }
                if (plugin != null) {
                    plugin.getLogger().severe("[Database] Failed to apply migration V" + script.version + " (" + script.scriptName + "): " + ex.getMessage());
                }
                throw ex;
            } finally {
                try {
                    conn.setAutoCommit(originalAutoCommit);
                } catch (SQLException ignored) {
                }
            }
        }
    }

    private String loadResourceSql(String resourcePath) {
        if (plugin == null || resourcePath == null) return null;
        InputStream in = plugin.getResource(resourcePath);
        if (in == null) {
            in = getClass().getClassLoader().getResourceAsStream(resourcePath);
        }
        if (in == null) return null;

        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
            return sb.toString();
        } catch (Exception ignored) {
            return null;
        }
    }

    private static List<String> splitStatements(String script) {
        List<String> list = new ArrayList<>();
        if (script == null || script.isEmpty()) {
            return list;
        }
        StringBuilder current = new StringBuilder();
        int len = script.length();
        boolean inSingleQuote = false;
        boolean inDoubleQuote = false;
        boolean inBacktick = false;
        boolean inLineComment = false;
        boolean inBlockComment = false;

        for (int i = 0; i < len; i++) {
            char c = script.charAt(i);
            char next = (i + 1 < len) ? script.charAt(i + 1) : '\0';

            if (inLineComment) {
                if (c == '\n') {
                    inLineComment = false;
                    current.append('\n');
                }
                continue;
            }

            if (inBlockComment) {
                if (c == '*' && next == '/') {
                    inBlockComment = false;
                    current.append(' ');
                    i++;
                }
                continue;
            }

            if (inSingleQuote) {
                current.append(c);
                if (c == '\\' && next != '\0') {
                    current.append(next);
                    i++;
                } else if (c == '\'') {
                    if (next == '\'') {
                        current.append(next);
                        i++;
                    } else {
                        inSingleQuote = false;
                    }
                }
                continue;
            }

            if (inDoubleQuote) {
                current.append(c);
                if (c == '\\' && next != '\0') {
                    current.append(next);
                    i++;
                } else if (c == '"') {
                    if (next == '"') {
                        current.append(next);
                        i++;
                    } else {
                        inDoubleQuote = false;
                    }
                }
                continue;
            }

            if (inBacktick) {
                current.append(c);
                if (c == '`') {
                    if (next == '`') {
                        current.append(next);
                        i++;
                    } else {
                        inBacktick = false;
                    }
                }
                continue;
            }

            if (c == '-' && next == '-') {
                inLineComment = true;
                i++;
                continue;
            }
            if (c == '#') {
                inLineComment = true;
                continue;
            }
            if (c == '/' && next == '*') {
                inBlockComment = true;
                i++;
                continue;
            }
            if (c == '\'') {
                inSingleQuote = true;
                current.append(c);
                continue;
            }
            if (c == '"') {
                inDoubleQuote = true;
                current.append(c);
                continue;
            }
            if (c == '`') {
                inBacktick = true;
                current.append(c);
                continue;
            }
            if (c == ';') {
                String stmt = current.toString().trim();
                if (!stmt.isEmpty()) {
                    list.add(stmt);
                }
                current.setLength(0);
                continue;
            }

            if (c != '\r') {
                current.append(c);
            }
        }

        String remaining = current.toString().trim();
        if (!remaining.isEmpty()) {
            list.add(remaining);
        }
        return list;
    }

    private static final class MigrationScript {
        private final int version;
        private final String description;
        private final String scriptName;
        private final String resourcePath;

        private MigrationScript(int version, String description, String scriptName, String resourcePath) {
            this.version = version;
            this.description = description;
            this.scriptName = scriptName;
            this.resourcePath = resourcePath;
        }
    }
}
