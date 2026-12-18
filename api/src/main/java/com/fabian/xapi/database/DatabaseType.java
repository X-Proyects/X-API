package com.fabian.xapi.database;

/**
 * Supported database storage engines for {@link DatabaseManager}.
 */
public enum DatabaseType {
    SQLITE("org.sqlite.JDBC", "jdbc:sqlite:%s"),
    MYSQL("com.mysql.cj.jdbc.Driver", "jdbc:mysql://%s:%d/%s?useSSL=%b&characterEncoding=utf8"),
    MARIADB("org.mariadb.jdbc.Driver", "jdbc:mariadb://%s:%d/%s?useSSL=%b&characterEncoding=utf8");

    private final String driverClassName;
    private final String urlPattern;

    DatabaseType(String driverClassName, String urlPattern) {
        this.driverClassName = driverClassName;
        this.urlPattern = urlPattern;
    }

    public String getDriverClassName() {
        return driverClassName;
    }

    public String getUrlPattern() {
        return urlPattern;
    }

    public static DatabaseType fromString(String type) {
        if (type == null) return SQLITE;
        String upper = type.trim().toUpperCase(java.util.Locale.ROOT);
        if (upper.contains("MYSQL")) return MYSQL;
        if (upper.contains("MARIA")) return MARIADB;
        return SQLITE;
    }
}
