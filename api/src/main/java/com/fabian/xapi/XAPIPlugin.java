package com.fabian.xapi;

import com.fabian.xapi.commands.XAPICommand;
import com.fabian.xapi.metrics.Metrics;
import com.fabian.xapi.scheduler.SchedulerUtil;
import com.fabian.xapi.scheduler.ServerSupport;
import com.fabian.xapi.update.UpdateChecker;
import com.fabian.xapi.utils.DebugLogger;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * X-API Plugin entry point.
 *
 * <p>Initializes the shared X-API library during {@link #onLoad()} so that all
 * dependent X-Projects plugins (declaring {@code softdepend: [X-API]}) can
 * access {@link XAPI} immediately when they load and enable.</p>
 */
public final class XAPIPlugin extends JavaPlugin {

    private static final int SPIGOT_RESOURCE_ID = 140963;
    private static final int BSTATS_SERVICE_ID = 35719;

    private static XAPIPlugin instance;
    private UpdateChecker updateChecker;
    private Metrics metrics;

    public static XAPIPlugin getInstance() {
        return instance;
    }

    @Override
    public void onLoad() {
        instance = this;
        XAPI.init(this);
        XAPI.loadAdventureLibraries();
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        DebugLogger.init(this, "X-API");
        DebugLogger.setDebug(getConfig().getBoolean("debug", false));

        // Check for updates
        if (getConfig().getBoolean("updates.check", true) && SPIGOT_RESOURCE_ID > 0) {
            DebugLogger.debug("Update", "Update checker enabled, scheduling check");
            this.updateChecker = XAPI.createUpdateChecker(this, SPIGOT_RESOURCE_ID);
            SchedulerUtil.runAsyncDelayed(this, () -> updateChecker.checkForUpdates(), 100L);
        }

        // Register /xapi (alias /xpi) command
        PluginCommand xapiCmd = getCommand("xapi");
        if (xapiCmd != null) {
            XAPICommand executor = new XAPICommand(this);
            xapiCmd.setExecutor(executor);
            xapiCmd.setTabCompleter(executor);
        }

        // Start bStats Metrics if enabled in config.yml
        if (getConfig().getBoolean("metrics", true) && BSTATS_SERVICE_ID > 0) {
            this.metrics = XAPI.createMetrics(this, BSTATS_SERVICE_ID);
            DebugLogger.debug("Metrics", "bStats Metrics enabled (serviceId=" + BSTATS_SERVICE_ID + ")");
        }

        // Register update notification listener
        getServer().getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void onPlayerJoin(PlayerJoinEvent event) {
                Player player = event.getPlayer();
                if (!player.isOp() && !player.hasPermission("xapi.admin")) return;
                if (!getConfig().getBoolean("updates.notify-on-join", true)) return;
                if (updateChecker == null) return;
                if (updateChecker.isUpdateAvailable()) {
                    DebugLogger.debug("UpdateListener", "Notifying admin " + player.getName() + " about update");
                    String current = getDescription().getVersion();
                    String latest = updateChecker.getLatestVersion();
                    player.sendMessage(ChatColor.translateAlternateColorCodes('&',
                            "&8[&bX-API&8] &eA new version is available: &a" + latest + " &e(current: &c" + current + "&e)"));
                    player.sendMessage(ChatColor.translateAlternateColorCodes('&',
                            "&8[&bX-API&8] &7Download it at: &f" + updateChecker.getDownloadUrl()));
                }
            }
        }, this);

        Bukkit.getConsoleSender().sendMessage(ChatColor.translateAlternateColorCodes('&',
                "&8[&bX-API&8] &7----------------------------------------------"));
        Bukkit.getConsoleSender().sendMessage(ChatColor.translateAlternateColorCodes('&',
                "&8[&bX-API&8]   &aEnabled v" + getDescription().getVersion() + "! Shared library active."));
        Bukkit.getConsoleSender().sendMessage(ChatColor.translateAlternateColorCodes('&',
                "&8[&bX-API&8]   &7Platform: &f" + ServerSupport.getServerType()));
        Bukkit.getConsoleSender().sendMessage(ChatColor.translateAlternateColorCodes('&',
                "&8[&bX-API&8] &7----------------------------------------------"));
    }

    @Override
    public void onDisable() {
        if (metrics != null) {
            metrics.shutdown();
            metrics = null;
        }
        Bukkit.getConsoleSender().sendMessage(ChatColor.translateAlternateColorCodes('&',
                "&8[&bX-API&8] &7----------------------------------------------"));
        Bukkit.getConsoleSender().sendMessage(ChatColor.translateAlternateColorCodes('&',
                "&8[&bX-API&8]   &cDisabled v" + getDescription().getVersion() + "! Out."));
        Bukkit.getConsoleSender().sendMessage(ChatColor.translateAlternateColorCodes('&',
                "&8[&bX-API&8] &7----------------------------------------------"));
    }

    public UpdateChecker getUpdateChecker() {
        return updateChecker;
    }
}
