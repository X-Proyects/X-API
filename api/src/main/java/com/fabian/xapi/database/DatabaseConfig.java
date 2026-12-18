package com.fabian.xapi.database;

import org.bukkit.configuration.ConfigurationSection;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

/**
 * Configuration parameters for initializing a pooled {@link DatabaseManager}.
 */
public class DatabaseConfig {

    private final DatabaseType type;
    private final File sqliteFile;
    private final String host;
    private final int port;
    private final String database;
    private final String username;
    private final String password;
    private final boolean ssl;
    private final boolean allowPublicKeyRetrieval;
    private final int maxPoolSize;
    private final int minIdle;
    private final long connectionTimeoutMillis;
    private final long idleTimeoutMillis;
    private final long maxLifetimeMillis;
    private final String poolName;
    private final Map<String, String> properties;

    private DatabaseConfig(Builder builder) {
        this.type = builder.type != null ? builder.type : DatabaseType.SQLITE;
        this.sqliteFile = builder.sqliteFile;
        this.host = builder.host != null ? builder.host : "localhost";
        this.port = builder.port > 0 ? builder.port : 3306;
        this.database = builder.database != null ? builder.database : "minecraft";
        this.username = builder.username != null ? builder.username : "root";
        this.password = builder.password != null ? builder.password : "";
        this.ssl = builder.ssl;
        this.allowPublicKeyRetrieval = builder.allowPublicKeyRetrieval != null
                ? builder.allowPublicKeyRetrieval
                : !this.ssl;
        this.maxPoolSize = builder.maxPoolSize > 0 ? builder.maxPoolSize : 10;
        this.minIdle = builder.minIdle >= 0 ? builder.minIdle : 2;
        this.connectionTimeoutMillis = builder.connectionTimeoutMillis > 0 ? builder.connectionTimeoutMillis : 30000L;
        this.idleTimeoutMillis = builder.idleTimeoutMillis > 0 ? builder.idleTimeoutMillis : 600000L;
        this.maxLifetimeMillis = builder.maxLifetimeMillis > 0 ? builder.maxLifetimeMillis : 1800000L;
        this.poolName = builder.poolName;
        this.properties = new HashMap<>(builder.properties);
    }

    public static Builder builder() {
        return new Builder();
    }

    public static DatabaseConfig sqlite(File file) {
        return builder().type(DatabaseType.SQLITE).sqliteFile(file).build();
    }

    public static DatabaseConfig fromConfig(ConfigurationSection section, File defaultSqliteFile) {
        if (section == null) {
            return sqlite(defaultSqliteFile);
        }
        String typeStr = section.getString("type", section.getString("storage", "SQLITE"));
        DatabaseType type = DatabaseType.fromString(typeStr);

        Builder b = builder().type(type);
        if (type == DatabaseType.SQLITE) {
            String fileName = section.getString("file", section.getString("database", "database.db"));
            File file = defaultSqliteFile != null ? new File(defaultSqliteFile.getParentFile(), fileName) : new File(fileName);
            b.sqliteFile(file);
        } else {
            boolean ssl = section.getBoolean("ssl", false);
            b.host(section.getString("host", "localhost"))
             .port(section.getInt("port", 3306))
             .database(section.getString("database", "minecraft"))
             .username(section.getString("username", "root"))
             .password(section.getString("password", ""))
             .ssl(ssl);
            if (section.contains("allow-public-key-retrieval")) {
                b.allowPublicKeyRetrieval(section.getBoolean("allow-public-key-retrieval"));
            } else if (section.contains("allowPublicKeyRetrieval")) {
                b.allowPublicKeyRetrieval(section.getBoolean("allowPublicKeyRetrieval"));
            }
        }

        b.maxPoolSize(section.getInt("pool.max-size", section.getInt("max-pool-size", 10)))
         .minIdle(section.getInt("pool.min-idle", section.getInt("min-idle", 2)))
         .connectionTimeoutMillis(section.getLong("pool.connection-timeout", 30000L))
         .idleTimeoutMillis(section.getLong("pool.idle-timeout", 600000L))
         .maxLifetimeMillis(section.getLong("pool.max-lifetime", 1800000L))
         .poolName(section.getString("pool.name", null));

        return b.build();
    }

    public DatabaseType getType() {
        return type;
    }

    public File getSqliteFile() {
        return sqliteFile;
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    public String getDatabase() {
        return database;
    }

    public String getUsername() {
        return username;
    }

    public String getPassword() {
        return password;
    }

    public boolean isSsl() {
        return ssl;
    }

    public boolean isAllowPublicKeyRetrieval() {
        return allowPublicKeyRetrieval;
    }

    public int getMaxPoolSize() {
        return maxPoolSize;
    }

    public int getMinIdle() {
        return minIdle;
    }

    public long getConnectionTimeoutMillis() {
        return connectionTimeoutMillis;
    }

    public long getIdleTimeoutMillis() {
        return idleTimeoutMillis;
    }

    public long getMaxLifetimeMillis() {
        return maxLifetimeMillis;
    }

    public String getPoolName() {
        return poolName;
    }

    public Map<String, String> getProperties() {
        return properties;
    }

    public String toJdbcUrl() {
        if (type == DatabaseType.SQLITE) {
            String path = sqliteFile != null ? sqliteFile.getAbsolutePath() : "database.db";
            return String.format(java.util.Locale.ROOT, type.getUrlPattern(), path);
        }
        String url = String.format(java.util.Locale.ROOT, type.getUrlPattern(), host, port, database, ssl);
        if (type == DatabaseType.MYSQL && allowPublicKeyRetrieval) {
            url += "&allowPublicKeyRetrieval=true";
        }
        return url;
    }

    public static final class Builder {
        private DatabaseType type = DatabaseType.SQLITE;
        private File sqliteFile;
        private String host = "localhost";
        private int port = 3306;
        private String database = "minecraft";
        private String username = "root";
        private String password = "";
        private boolean ssl = false;
        private Boolean allowPublicKeyRetrieval;
        private int maxPoolSize = 10;
        private int minIdle = 2;
        private long connectionTimeoutMillis = 30000L;
        private long idleTimeoutMillis = 600000L;
        private long maxLifetimeMillis = 1800000L;
        private String poolName;
        private final Map<String, String> properties = new HashMap<>();

        public Builder type(DatabaseType type) {
            this.type = type;
            return this;
        }

        public Builder sqliteFile(File sqliteFile) {
            this.sqliteFile = sqliteFile;
            return this;
        }

        public Builder host(String host) {
            this.host = host;
            return this;
        }

        public Builder port(int port) {
            this.port = port;
            return this;
        }

        public Builder database(String database) {
            this.database = database;
            return this;
        }

        public Builder username(String username) {
            this.username = username;
            return this;
        }

        public Builder password(String password) {
            this.password = password;
            return this;
        }

        public Builder ssl(boolean ssl) {
            this.ssl = ssl;
            return this;
        }

        public Builder allowPublicKeyRetrieval(boolean allowPublicKeyRetrieval) {
            this.allowPublicKeyRetrieval = allowPublicKeyRetrieval;
            return this;
        }

        public Builder maxPoolSize(int maxPoolSize) {
            this.maxPoolSize = maxPoolSize;
            return this;
        }

        public Builder minIdle(int minIdle) {
            this.minIdle = minIdle;
            return this;
        }

        public Builder connectionTimeoutMillis(long timeout) {
            this.connectionTimeoutMillis = timeout;
            return this;
        }

        public Builder idleTimeoutMillis(long timeout) {
            this.idleTimeoutMillis = timeout;
            return this;
        }

        public Builder maxLifetimeMillis(long maxLifetime) {
            this.maxLifetimeMillis = maxLifetime;
            return this;
        }

        public Builder poolName(String poolName) {
            this.poolName = poolName;
            return this;
        }

        public Builder property(String key, String value) {
            if (key != null && value != null) {
                this.properties.put(key, value);
            }
            return this;
        }

        public DatabaseConfig build() {
            return new DatabaseConfig(this);
        }
    }
}
