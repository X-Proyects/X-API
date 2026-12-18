package com.fabian.xapi;

import com.fabian.xapi.config.ConfigManager;
import com.fabian.xapi.database.DatabaseConfig;
import com.fabian.xapi.database.DatabaseManager;
import com.fabian.xapi.database.DatabaseType;
import com.fabian.xapi.event.XEventBus;
import com.fabian.xapi.input.ChatInputManager;
import com.fabian.xapi.language.LanguageManager;
import com.fabian.xapi.menu.MenuListener;
import com.fabian.xapi.metrics.Metrics;
import com.fabian.xapi.update.UpdateChecker;
import com.fabian.xapi.utils.CooldownUtil;
import com.fabian.xapi.utils.DebugLogger;
import com.fabian.xapi.utils.LogUtil;
import java.sql.SQLException;
import java.util.EnumSet;
import java.util.Set;
import java.util.function.Function;
import net.byteflux.libby.BukkitLibraryManager;
import net.byteflux.libby.Library;
import org.bukkit.plugin.Plugin;

/**
 * X-API — Central provider and entry point for the X-Projects shared library.
 *
 * <p>This class acts as a facade for all common utilities and managers used across
 * the X-Projects plugin suite. It is designed to be shaded into each plugin JAR
 * or installed as a shared library plugin.</p>
 *
 * @author Fabian
 * @since 1.0.0
 */
public final class XAPI {

    /** The X-API library version. */
    public static final String VERSION = "1.8";

    private static volatile boolean initialized = false;
    private static volatile boolean adventureLoaded = false;
    private static volatile boolean baseDatabaseLibsLoaded = false;
    private static final Set<DatabaseType> loadedDatabaseDrivers = EnumSet.noneOf(DatabaseType.class);
    private static Plugin hostPlugin;
    private static BukkitLibraryManager libraryManager;

    private XAPI() {
        throw new UnsupportedOperationException("X-API is a static facade and cannot be instantiated.");
    }

    /**
     * Initializes the X-API library. Safe to call multiple times; subsequent calls are no-ops
     * when X-API is already initialized.
     *
     * @param plugin the plugin instance that is hosting X-API.
     */
    public static synchronized void init(Plugin plugin) {
        if (initialized || plugin == null) {
            return;
        }
        hostPlugin = plugin;
        libraryManager = new BukkitLibraryManager(plugin);
        libraryManager.addMavenCentral();
        libraryManager.addSonatype();
        libraryManager.addRepository("https://repo.papermc.io/repository/maven-public/");
        libraryManager.addJitPack();
        initialized = true;
    }

    // =========================================================================
    //  Factory Methods — Create manager instances for your plugin
    // =========================================================================

    public static ConfigManager createConfigManager(Plugin plugin) {
        return new ConfigManager(plugin);
    }

    public static ConfigManager createConfigManager(Plugin plugin, String versionKey) {
        return new ConfigManager(plugin, versionKey);
    }

    public static LanguageManager createLanguageManager(Plugin plugin, String language, String prefix,
                                                        String... defaultLanguages) {
        return new LanguageManager(plugin, language, prefix, defaultLanguages);
    }

    public static LanguageManager createLanguageManager(Plugin plugin, String language, String prefix,
                                                        boolean flatFileNames, String... defaultLanguages) {
        return new LanguageManager(plugin, language, prefix, flatFileNames, defaultLanguages);
    }

    public static UpdateChecker createUpdateChecker(Plugin plugin, int resourceId) {
        return new UpdateChecker(plugin, resourceId, null);
    }

    public static UpdateChecker createUpdateChecker(Plugin plugin, int resourceId, Function<String, String> messageResolver) {
        return new UpdateChecker(plugin, resourceId, messageResolver);
    }

    public static Metrics createMetrics(Plugin plugin, int serviceId) {
        return new Metrics(plugin, serviceId);
    }

    public static DebugLogger.Context createDebugLogger(Plugin plugin, String name) {
        return DebugLogger.forPlugin(plugin, name);
    }

    public static ChatInputManager createChatInputManager(Plugin plugin) {
        return new ChatInputManager(plugin);
    }

    public static CooldownUtil createCooldownManager() {
        return CooldownUtil.create();
    }

    public static DatabaseManager createDatabaseManager(Plugin plugin, DatabaseConfig config) throws SQLException {
        return new DatabaseManager(plugin, config);
    }

    public static XEventBus getEventBus() {
        return XEventBus.global();
    }

    public static XEventBus createEventBus() {
        return XEventBus.create();
    }

    public static void registerMenuListener(Plugin plugin) {
        MenuListener.register(plugin);
    }

    // =========================================================================
    //  Accessors
    // =========================================================================

    /**
     * Returns the internal {@code BukkitLibraryManager} instance.
     *
     * <p>Note: in the shaded {@code X-API} JAR, {@code net.byteflux.libby} is relocated to
     * {@code com.fabian.xapi.libby}. Prefer {@link #addRepository(String)} and
     * {@link #loadLibrary(String, String, String)} in dependent plugins to avoid
     * package-relocation coupling.</p>
     */
    public static BukkitLibraryManager getLibraryManager() {
        ensureInitialized();
        return libraryManager;
    }

    public static void addRepository(String url) {
        ensureInitialized();
        if (url != null && !url.isEmpty()) {
            libraryManager.addRepository(url);
        }
    }

    public static void loadLibrary(String groupId, String artifactId, String version) {
        ensureInitialized();
        Library lib = Library.builder()
                .groupId(groupId)
                .artifactId(artifactId)
                .version(version)
                .build();
        libraryManager.loadLibrary(lib);
    }

    /**
     * Loads the shared Adventure API libraries via X-API's library manager once,
     * skipping download if the server (e.g. Paper 1.19+) already bundles Adventure natively.
     */
    public static synchronized void loadAdventureLibraries() {
        ensureInitialized();
        if (adventureLoaded) {
            return;
        }
        try {
            Class.forName("net.kyori.adventure.text.Component");
            Class.forName("net.kyori.adventure.text.minimessage.MiniMessage");
            Class.forName("net.kyori.adventure.text.serializer.gson.GsonComponentSerializer");
            adventureLoaded = true;
            return;
        } catch (ClassNotFoundException ignored) {
        }

        loadLibrary("net.kyori", "adventure-api", "4.17.0");
        loadLibrary("net.kyori", "adventure-key", "4.17.0");
        loadLibrary("net.kyori", "adventure-text-minimessage", "4.17.0");
        loadLibrary("net.kyori", "adventure-text-serializer-legacy", "4.17.0");
        loadLibrary("net.kyori", "adventure-text-serializer-plain", "4.17.0");
        loadLibrary("net.kyori", "adventure-text-serializer-gson", "4.17.0");
        loadLibrary("net.kyori", "adventure-text-serializer-json", "4.17.0");
        loadLibrary("net.kyori", "examination-api", "1.3.0");
        loadLibrary("net.kyori", "examination-string", "1.3.0");
        loadLibrary("net.kyori", "option", "1.0.0");
        adventureLoaded = true;
    }

    /**
     * Downloads and loads database dependencies (SLF4J, HikariCP, and JDBC driver)
     * at runtime via X-API's library manager. Already-loaded base libraries and
     * drivers per {@link DatabaseType} are cached and skipped on subsequent calls.
     */
    public static synchronized void loadDatabaseLibraries(DatabaseType type) {
        ensureInitialized();
        if (!baseDatabaseLibsLoaded) {
            boolean hikariPresent = false;
            try {
                Class.forName("com.zaxxer.hikari.HikariConfig");
                hikariPresent = true;
            } catch (ClassNotFoundException ignored) {
            }
            if (!hikariPresent) {
                loadLibrary("org.slf4j", "slf4j-api", "1.7.36");
                loadLibrary("org.slf4j", "slf4j-nop", "1.7.36");
                loadLibrary("com.zaxxer", "HikariCP", "4.0.3");
            }
            baseDatabaseLibsLoaded = true;
        }
        if (type == null || loadedDatabaseDrivers.contains(type)) {
            return;
        }
        if (type == DatabaseType.SQLITE) {
            loadLibrary("org.xerial", "sqlite-jdbc", "3.45.1.0");
        } else if (type == DatabaseType.MYSQL) {
            loadLibrary("mysql", "mysql-connector-java", "8.0.33");
        } else if (type == DatabaseType.MARIADB) {
            loadLibrary("org.mariadb.jdbc", "mariadb-java-client", "2.7.10");
        }
        loadedDatabaseDrivers.add(type);
    }

    public static Plugin getHostPlugin() {
        ensureInitialized();
        return hostPlugin;
    }

    public static boolean isInitialized() {
        return initialized;
    }

    public static void log(Plugin plugin, String message) {
        LogUtil.info(plugin, message);
    }

    public static void logWarning(Plugin plugin, String message) {
        LogUtil.warn(plugin, message);
    }

    public static void logError(Plugin plugin, String message) {
        LogUtil.error(plugin, message);
    }

    public static String getVersion() {
        return VERSION;
    }

    private static void ensureInitialized() {
        if (!initialized) {
            throw new IllegalStateException("X-API has not been initialized. Call XAPI.init(plugin) first.");
        }
    }
}