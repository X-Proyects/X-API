package com.fabian.xapi.commands;

import com.fabian.xapi.XAPIPlugin;
import com.fabian.xapi.update.UpdateChecker;
import com.fabian.xapi.utils.CommandUtil;
import com.fabian.xapi.utils.DebugLogger;
import com.fabian.xapi.utils.PermissionUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Main command handler for {@code /xapi} (alias {@code /xpi}).
 * Supports subcommands: {@code help}, {@code reload}, {@code update}.
 */
public class XAPICommand implements CommandExecutor, TabCompleter {

    private static final String DEFAULT_PREFIX = "&8[&bX-API&8] ";
    private static final List<String> SUBCOMMANDS = Arrays.asList("help", "reload", "update");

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

        String sub = args[0].toLowerCase();
        switch (sub) {
            case "help":
                sendHelp(sender, label);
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
        CommandUtil.send(sender, "&8» &b/" + cmd + " reload &7- Reload X-API configuration");
        CommandUtil.send(sender, "&8» &b/" + cmd + " update &7- Check for X-API updates");
        CommandUtil.send(sender, "&8&m----------------------------------------------");
    }

    private void handleReload(CommandSender sender) {
        plugin.reloadConfig();
        DebugLogger.Context dbg = DebugLogger.forPlugin(plugin, "X-API");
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
        if (args.length == 1 && PermissionUtil.has(sender, "xapi.admin")) {
            return CommandUtil.tabComplete(args[0], SUBCOMMANDS);
        }
        return Collections.emptyList();
    }
}
