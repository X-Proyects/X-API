package com.fabian.xapi.commands;

import com.fabian.xapi.XAPIPlugin;
import com.fabian.xapi.update.UpdateChecker;
import com.fabian.xapi.utils.DebugLogger;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Main command handler for {@code /xapi} (alias {@code /xpi}).
 * Supports subcommands: {@code help}, {@code reload}, {@code update}.
 */
public class XAPICommand implements CommandExecutor, TabCompleter {

    private static final String PREFIX = "&8[&bX-API&8] ";
    private static final List<String> SUBCOMMANDS = Arrays.asList("help", "reload", "update");

    private final XAPIPlugin plugin;

    public XAPICommand(XAPIPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("xapi.admin")) {
            send(sender, PREFIX + "&cYou do not have permission to use this command.");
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
        send(sender, "&8&m----------------------------------------------");
        send(sender, "&b&lX-API &7v" + plugin.getDescription().getVersion() + " &8- &fHelp");
        send(sender, "&8» &b/" + cmd + " help &7- Show this help menu");
        send(sender, "&8» &b/" + cmd + " reload &7- Reload X-API configuration");
        send(sender, "&8» &b/" + cmd + " update &7- Check for X-API updates");
        send(sender, "&8&m----------------------------------------------");
    }

    private void handleReload(CommandSender sender) {
        plugin.reloadConfig();
        DebugLogger.setDebug(plugin.getConfig().getBoolean("debug", false));
        DebugLogger.debug("XAPICommand", "Configuration reloaded by " + sender.getName());
        send(sender, PREFIX + "&aConfiguration reloaded successfully!");
    }

    private void handleUpdate(CommandSender sender) {
        UpdateChecker checker = plugin.getUpdateChecker();
        if (checker == null) {
            send(sender, PREFIX + "&eCurrent version: &a" + plugin.getDescription().getVersion()
                    + " &7(SpigotMC resource ID not configured yet).");
            return;
        }
        send(sender, PREFIX + "&7Checking for updates...");
        checker.checkForUpdates(sender);
    }

    private void send(CommandSender sender, String message) {
        sender.sendMessage(ChatColor.translateAlternateColorCodes('&', message));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<>();
        if (args.length == 1 && sender.hasPermission("xapi.admin")) {
            String input = args[0].toLowerCase();
            for (String sub : SUBCOMMANDS) {
                if (sub.startsWith(input)) {
                    completions.add(sub);
                }
            }
        }
        return completions;
    }
}
