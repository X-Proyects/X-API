package com.fabian.xapi.database;

import com.fabian.xapi.XAPI;
import com.fabian.xapi.scheduler.SchedulerUtil;
import org.bukkit.plugin.Plugin;

import javax.sql.DataSource;
import java.io.Closeable;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Unified high-performance database manager supporting HikariCP connection pooling
 * and automated schema migrations across SQLite, MySQL, and MariaDB.
 */
public class DatabaseManager implements Closeable {

    private final Plugin plugin;
    private final DatabaseConfig config;
    private volatile DataSource dataSource;
    private volatile SchemaMigrator migrator;

    public DatabaseManager(Plugin plugin, DatabaseConfig config) throws SQLException {
        this.plugin = plugin;
        this.config = config != null ? config : DatabaseConfig.builder().build();
        initDataSource();
    }

    /**
     * Downloads and loads database dependencies (HikariCP, SLF4J, and JDBC drivers)
     * at runtime via X-API's {@link net.byteflux.libby.BukkitLibraryManager}.
     */
    public static void loadDependencies(DatabaseType type) {
        XAPI.loadDatabaseLibraries(type);
    }

    private void initDataSource() throws SQLException {
        if (config.getType() == DatabaseType.SQLITE && config.getSqliteFile() != null) {
            java.io.File parent = config.getSqliteFile().getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
        }

        try {
            Class.forName("com.zaxxer.hikari.HikariConfig");
            Class.forName("com.zaxxer.hikari.HikariDataSource");
            this.dataSource = createHikariDataSource();
            if (plugin != null) {
                plugin.getLogger().info("[Database] HikariCP pool initialized (" + config.getType() + ")");
            }
            return;
        } catch (ClassNotFoundException ignored) {
            // HikariCP not on classpath yet
        }

        try {
            Class.forName(config.getType().getDriverClassName());
        } catch (ClassNotFoundException e) {
            throw new SQLException("Database driver not found: " + config.getType().getDriverClassName()
                    + ". Call DatabaseManager.loadDependencies(type) during onLoad().", e);
        }

        this.dataSource = new SimpleDriverDataSource(config);
        if (plugin != null) {
            plugin.getLogger().warning("[Database] HikariCP not found; using direct connection fallback (" + config.getType() + ")");
        }
    }

    private DataSource createHikariDataSource() throws SQLException {
        try {
            Class<?> configClass = Class.forName("com.zaxxer.hikari.HikariConfig");
            Object hikariConfig = configClass.getConstructor().newInstance();

            invoke(hikariConfig, "setJdbcUrl", String.class, config.toJdbcUrl());
            invoke(hikariConfig, "setDriverClassName", String.class, config.getType().getDriverClassName());

            if (config.getType() != DatabaseType.SQLITE) {
                invoke(hikariConfig, "setUsername", String.class, config.getUsername());
                invoke(hikariConfig, "setPassword", String.class, config.getPassword());
            }

            invoke(hikariConfig, "setMaximumPoolSize", int.class, config.getMaxPoolSize());
            invoke(hikariConfig, "setMinimumIdle", int.class, config.getMinIdle());
            invoke(hikariConfig, "setConnectionTimeout", long.class, config.getConnectionTimeoutMillis());
            invoke(hikariConfig, "setIdleTimeout", long.class, config.getIdleTimeoutMillis());
            invoke(hikariConfig, "setMaxLifetime", long.class, config.getMaxLifetimeMillis());

            String poolName = config.getPoolName() != null ? config.getPoolName() : (plugin != null ? plugin.getName() + "-Pool" : "XAPI-Pool");
            invoke(hikariConfig, "setPoolName", String.class, poolName);

            Method addProp = configClass.getMethod("addDataSourceProperty", String.class, Object.class);
            for (Map.Entry<String, String> entry : config.getProperties().entrySet()) {
                addProp.invoke(hikariConfig, entry.getKey(), entry.getValue());
            }

            Class<?> dsClass = Class.forName("com.zaxxer.hikari.HikariDataSource");
            Constructor<?> ctor = dsClass.getConstructor(configClass);
            return (DataSource) ctor.newInstance(hikariConfig);
        } catch (Throwable t) {
            throw new SQLException("Failed to initialize HikariDataSource: " + t.getMessage(), t);
        }
    }

    private static void invoke(Object target, String methodName, Class<?> paramType, Object arg) throws Exception {
        Method m = target.getClass().getMethod(methodName, paramType);
        m.invoke(target, arg);
    }

    public DataSource getDataSource() {
        return dataSource;
    }

    public Connection getConnection() throws SQLException {
        if (dataSource == null) {
            throw new SQLException("DataSource is closed or not initialized");
        }
        return dataSource.getConnection();
    }

    public boolean isConnected() {
        if (dataSource == null) return false;
        try (Connection conn = getConnection()) {
            if (conn == null || conn.isClosed()) {
                return false;
            }
            try {
                return conn.isValid(1);
            } catch (java.sql.SQLFeatureNotSupportedException | AbstractMethodError | UnsupportedOperationException ignored) {
                return true;
            }
        } catch (SQLException ignored) {
            return false;
        }
    }

    public int executeUpdate(String sql, Object... params) throws SQLException {
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            setParameters(ps, params);
            return ps.executeUpdate();
        }
    }

    public void executeQuery(String sql, ResultSetConsumer consumer, Object... params) throws SQLException {
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            setParameters(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                if (consumer != null) {
                    consumer.accept(rs);
                }
            }
        }
    }

    public void executeUpdateAsync(String sql, Object... params) {
        if (plugin == null || !plugin.isEnabled()) return;
        SchedulerUtil.runAsync(plugin, () -> {
            try {
                executeUpdate(sql, params);
            } catch (SQLException e) {
                plugin.getLogger().severe("[Database] Error in async executeUpdate: " + e.getMessage());
            }
        });
    }

    public void executeUpdateAsync(Consumer<Integer> callback, String sql, Object... params) {
        if (plugin == null || !plugin.isEnabled()) return;
        SchedulerUtil.runAsync(plugin, () -> {
            try {
                int affected = executeUpdate(sql, params);
                if (callback != null) {
                    SchedulerUtil.runTask(plugin, () -> callback.accept(affected));
                }
            } catch (SQLException e) {
                plugin.getLogger().severe("[Database] Error in async executeUpdate: " + e.getMessage());
            }
        });
    }

    public synchronized SchemaMigrator getMigrator() {
        if (migrator == null) {
            migrator = new SchemaMigrator(plugin, dataSource);
        }
        return migrator;
    }

    public int migrate(List<String> scriptNames, String resourceFolder) throws SQLException {
        return getMigrator().migrate(scriptNames, resourceFolder);
    }

    @Override
    public void close() {
        if (dataSource != null) {
            try {
                if (dataSource instanceof AutoCloseable) {
                    ((AutoCloseable) dataSource).close();
                } else {
                    Method closeMethod = dataSource.getClass().getMethod("close");
                    closeMethod.invoke(dataSource);
                }
            } catch (Throwable ignored) {
            } finally {
                dataSource = null;
            }
        }
    }

    private static void setParameters(PreparedStatement ps, Object... params) throws SQLException {
        if (params == null || params.length == 0) return;
        for (int i = 0; i < params.length; i++) {
            ps.setObject(i + 1, params[i]);
        }
    }

    @FunctionalInterface
    public interface ResultSetConsumer {
        void accept(ResultSet rs) throws SQLException;
    }

    private static final class SimpleDriverDataSource implements DataSource {
        private final DatabaseConfig config;

        private SimpleDriverDataSource(DatabaseConfig config) {
            this.config = config;
        }

        @Override
        public Connection getConnection() throws SQLException {
            if (config.getType() == DatabaseType.SQLITE) {
                return DriverManager.getConnection(config.toJdbcUrl());
            }
            return DriverManager.getConnection(config.toJdbcUrl(), config.getUsername(), config.getPassword());
        }

        @Override
        public Connection getConnection(String username, String password) throws SQLException {
            return DriverManager.getConnection(config.toJdbcUrl(), username, password);
        }

        @Override public <T> T unwrap(Class<T> iface) throws SQLException { throw new SQLException("Not a wrapper"); }
        @Override public boolean isWrapperFor(Class<?> iface) { return false; }
        @Override public java.io.PrintWriter getLogWriter() { return null; }
        @Override public void setLogWriter(java.io.PrintWriter out) {}
        @Override public void setLoginTimeout(int seconds) {}
        @Override public int getLoginTimeout() { return 0; }
        @Override public java.util.logging.Logger getParentLogger() { return java.util.logging.Logger.getLogger("XAPI-Database"); }
    }
}
