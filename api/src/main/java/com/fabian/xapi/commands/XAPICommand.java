package com.fabian.xapi.commands;

import com.fabian.xapi.XAPIPlugin;
import com.fabian.xapi.colors.TextUtil;
import com.fabian.xapi.scheduler.SchedulerUtil;
import com.fabian.xapi.scheduler.ServerSupport;
import com.fabian.xapi.update.UpdateChecker;
import com.fabian.xapi.utils.CommandUtil;
import com.fabian.xapi.utils.DebugLogger;
import com.fabian.xapi.utils.EconomyUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import com.fabian.xapi.utils.PermissionUtil;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Main command handler for {@code /xapi} (alias {@code /xpi}).
 * Supports subcommands: {@code help}, {@code info}, {@code debug}, {@code reload}, {@code update}.
 */
public class XAPICommand implements CommandExecutor, TabCompleter {

    private static final String DEFAULT_PREFIX = "&8[&bX-API&8] ";
    private static final List<String> SUBCOMMANDS = Arrays.asList("help", "info", "debug", "reload", "update");
    private static final List<String> DEBUG_ARGS = Arrays.asList("on", "off");

    private final XAPIPlugin plugin;

    public XAPICommand(XAPIPlugin plugin) {
        this.plugin = plugin;
    }

    private String getPrefix() {
        return plugin != null ? plugin.getPrefix() : DEFAULT_PREFIX;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!PermissionUtil.check(sender, "xapi.admin", getPrefix() + "&cYou do not have permission to use this command.")) {
            return true;
        }

        if (args.length == 0) {
            sendHelp(sender, label);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "help":
                sendHelp(sender, label);
                return true;

            case "info":
                handleInfo(sender);
                return true;

            case "debug":
                handleDebug(sender, args);
                return true;

            case "reload":
                handleReload(sender);
                return true;

            case "update":
                handleUpdate(sender);
                return true;

            default:
                sendHelp(sender, label);
                return true;
        }
    }

    private void sendHelp(CommandSender sender, String label) {
        String cmd = label != null && !label.isEmpty() ? label : "xapi";
        CommandUtil.send(sender, "&8&m----------------------------------------------");
        CommandUtil.send(sender, "&b&lX-API &7v" + plugin.getDescription().getVersion() + " &8- &fHelp");
        CommandUtil.send(sender, "&8» &b/" + cmd + " help &7- Show this help menu");
        CommandUtil.send(sender, "&8» &b/" + cmd + " info &7- Show runtime & hook diagnostics");
        CommandUtil.send(sender, "&8» &b/" + cmd + " debug [on|off] &7- Toggle debug logging");
        CommandUtil.send(sender, "&8» &b/" + cmd + " reload &7- Reload X-API configuration");
        CommandUtil.send(sender, "&8» &b/" + cmd + " update &7- Check for X-API updates");
        CommandUtil.send(sender, "&8&m----------------------------------------------");
    }

    private void handleInfo(CommandSender sender) {
        DebugLogger.Context dbg = plugin.getDebugLogger();
        boolean debugEnabled = dbg != null && dbg.isConfigDebug();
        CommandUtil.send(sender, "&8&m----------------------------------------------");
        CommandUtil.send(sender, "&b&lX-API &7v" + plugin.getDescription().getVersion() + " &8- &fInfo");
        CommandUtil.send(sender, "&8» &7Platform: &f" + ServerSupport.getServerType()
                + (SchedulerUtil.isFolia() ? " &8(&aFolia&8)" : ""));
        CommandUtil.send(sender, "&8» &7Adventure API: " + (TextUtil.isAdventureAvailable() ? "&aActive" : "&cLegacy fallback"));
        CommandUtil.send(sender, "&8» &7LuckPerms: " + (com.fabian.xapi.hooks.HookManager.isLuckPermsAvailable() ? "&aHooked" : "&7Not present"));
        CommandUtil.send(sender, "&8» &7DiscordSRV: " + (com.fabian.xapi.hooks.HookManager.isDiscordSRVAvailable() ? "&aHooked" : "&7Not present"));
        CommandUtil.send(sender, "&8» &7Vault (Eco/Chat): " + (EconomyUtil.isAvailable() ? "&aEco" : "&7NoEco")
                + " &8/ " + (com.fabian.xapi.hooks.HookManager.isVaultChatAvailable() ? "&aChat" : "&7NoChat"));
        CommandUtil.send(sender, "&8» &7PlaceholderAPI: " + (TextUtil.isPapiAvailable() ? "&aHooked" : "&7Not present"));
        CommandUtil.send(sender, "&8» &7MiniPlaceholders: " + (com.fabian.xapi.hooks.HookManager.isMiniPlaceholdersAvailable() ? "&aHooked" : "&7Not present"));
        CommandUtil.send(sender, "&8» &7Debug Mode: " + (debugEnabled ? "&aEnabled" : "&cDisabled"));
        CommandUtil.send(sender, "&8&m----------------------------------------------");
    }

    private void handleDebug(CommandSender sender, String[] args) {
        DebugLogger.Context dbg = plugin.getDebugLogger();
        if (dbg == null) {
            dbg = DebugLogger.forPlugin(plugin, "X-API");
        }
        boolean next;
        if (args.length >= 2) {
            String arg = args[1].toLowerCase(Locale.ROOT);
            if ("on".equals(arg) || "true".equals(arg)) {
                next = true;
            } else if ("off".equals(arg) || "false".equals(arg)) {
                next = false;
            } else {
                CommandUtil.send(sender, getPrefix() + "&cUsage: /xapi debug [on|off]");
                return;
            }
        } else {
            next = !dbg.isConfigDebug();
        }
        dbg.setDebug(next);
        plugin.getConfig().set("debug", next);
        CommandUtil.send(sender, getPrefix() + "&7Debug mode " + (next ? "&aenabled" : "&cdisabled") + " &7(runtime).");
    }

    private void handleReload(CommandSender sender) {
        plugin.reloadConfig();
        DebugLogger.Context dbg = plugin.getDebugLogger();
        if (dbg == null) {
            dbg = DebugLogger.forPlugin(plugin, "X-API");
        }
        dbg.setDebug(plugin.getConfig().getBoolean("debug", false));
        dbg.debug("XAPICommand", "Configuration reloaded by " + sender.getName());
        CommandUtil.send(sender, getPrefix() + "&aConfiguration reloaded successfully!");
    }

    private void handleUpdate(CommandSender sender) {
        UpdateChecker checker = plugin.getUpdateChecker();
        if (checker == null) {
            CommandUtil.send(sender, getPrefix() + "&eCurrent version: &a" + plugin.getDescription().getVersion()
                    + " &7(SpigotMC resource ID not configured yet).");
            return;
        }
        CommandUtil.send(sender, getPrefix() + "&7Checking for updates...");
        checker.checkForUpdates(sender);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!PermissionUtil.has(sender, "xapi.admin")) {
            return Collections.emptyList();
        }
        if (args.length == 1) {
            return CommandUtil.tabComplete(args[0], SUBCOMMANDS);
        }
        if (args.length == 2 && "debug".equalsIgnoreCase(args[0])) {
            return CommandUtil.tabComplete(args[1], DEBUG_ARGS);
        }
        return Collections.emptyList();
    }
}
