package com.fabian.xapi.utils;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

/**
 * X-Proyects Unified Debug System.
 * <p>
 * Supports isolated per-plugin debug contexts via {@link #forPlugin(Plugin, String)}
 * so multiple plugins sharing X-API do not overwrite each other's state, while
 * preserving the static facade methods for backward compatibility.
 */
public final class DebugLogger {

    private static final Map<String, Context> CONTEXTS = new ConcurrentHashMap<>();
    private static volatile Context defaultContext = new Context(null, "X-Plugin");

    private DebugLogger() {
        // Static utility class — no instances
    }

    /**
     * Returns an isolated {@link Context} for the given plugin.
     */
    public static Context forPlugin(Plugin owningPlugin, String name) {
        if (owningPlugin == null) {
            if (name != null && !name.isEmpty()) {
                defaultContext.setPluginName(name);
            }
            return defaultContext;
        }
        String key = owningPlugin.getName();
        Context ctx = CONTEXTS.computeIfAbsent(key, k -> new Context(owningPlugin, name != null ? name : k));
        ctx.setPlugin(owningPlugin);
        if (name != null && !name.isEmpty()) {
            ctx.setPluginName(name);
        }
        return ctx;
    }

    /**
     * Returns an isolated {@link Context} for the given plugin using its plugin name.
     */
    public static Context forPlugin(Plugin owningPlugin) {
        return forPlugin(owningPlugin, owningPlugin != null ? owningPlugin.getName() : null);
    }

    /**
     * Unregisters a plugin's debug context (optional cleanup on disable).
     */
    public static void unregister(Plugin owningPlugin) {
        if (owningPlugin != null) {
            CONTEXTS.remove(owningPlugin.getName());
        }
    }

    /**
     * Initializes the default debug context. Call once from onEnable().
     *
     * @param owningPlugin the plugin instance
     * @param name         display name, e.g. "X-Chat"
     */
    public static void init(Plugin owningPlugin, String name) {
        defaultContext = forPlugin(owningPlugin, name);
    }

    public static void setDebug(boolean enabled) {
        defaultContext.setDebug(enabled);
    }

    public static void setDebugPlayer(UUID playerId) {
        defaultContext.setDebugPlayer(playerId);
    }

    public static UUID getDebugPlayer() {
        return defaultContext.getDebugPlayer();
    }

    public static boolean isDebugEnabled() {
        return defaultContext.isDebugEnabled();
    }

    public static boolean isConfigDebug() {
        return defaultContext.isConfigDebug();
    }

    public static void debug(String message) {
        defaultContext.debug(message);
    }

    public static void debug(String category, String message) {
        defaultContext.debug(category, message);
    }

    public static void debug(String category, String message, Throwable throwable) {
        defaultContext.debug(category, message, throwable);
    }

    /**
     * Isolated debug logger context for a single plugin.
     */
    public static final class Context {

        private volatile Plugin plugin;
        private volatile String pluginName;
        private volatile boolean configDebug = false;
        private volatile UUID debugPlayerId = null;

        private Context(Plugin plugin, String pluginName) {
            this.plugin = plugin;
            this.pluginName = pluginName != null ? pluginName : "X-Plugin";
        }

        private void setPlugin(Plugin plugin) {
            this.plugin = plugin;
        }

        private void setPluginName(String name) {
            if (name != null) {
                this.pluginName = name;
            }
        }

        public void setDebug(boolean enabled) {
            this.configDebug = enabled;
        }

        public void setDebugPlayer(UUID playerId) {
            this.debugPlayerId = playerId;
        }

        public UUID getDebugPlayer() {
            return debugPlayerId;
        }

        public boolean isDebugEnabled() {
            return configDebug || debugPlayerId != null;
        }

        public boolean isConfigDebug() {
            return configDebug;
        }

        public void debug(String message) {
            if (!isDebugEnabled()) return;
            send(message);
        }

        public void debug(String category, String message) {
            if (!isDebugEnabled()) return;
            send("[" + category + "] " + message);
        }

        public void debug(String category, String message, Throwable throwable) {
            if (!isDebugEnabled()) return;
            send("[" + category + "] " + message);
            if (throwable != null) {
                Logger logger = plugin != null ? plugin.getLogger() : Bukkit.getLogger();
                logger.log(java.util.logging.Level.WARNING, "[" + pluginName + "] Debug exception", throwable);
            }
        }

        private void send(String message) {
            String prefix = "&8[&bDEBUG&8] &f[" + pluginName + "&f]&r &7";
            String formatted = com.fabian.xapi.colors.TextUtil.translateColors(prefix + message);

            UUID id = debugPlayerId;
            if (id != null) {
                org.bukkit.entity.Player debugPlayer = Bukkit.getPlayer(id);
                if (debugPlayer != null && debugPlayer.isOnline()) {
                    if (plugin != null && plugin.isEnabled()) {
                        com.fabian.xapi.scheduler.SchedulerUtil.runEntity(plugin, debugPlayer, () -> {
                            if (debugPlayer.isOnline()) {
                                debugPlayer.sendMessage(formatted);
                            }
                        });
                    } else if (Bukkit.isPrimaryThread()) {
                        debugPlayer.sendMessage(formatted);
                    }
                    if (configDebug) {
                        Bukkit.getConsoleSender().sendMessage(formatted);
                    }
                    return;
                } else {
                    debugPlayerId = null;
                }
            }

            if (configDebug) {
                Bukkit.getConsoleSender().sendMessage(formatted);
            }
        }
    }
}

