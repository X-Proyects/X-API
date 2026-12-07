package com.fabian.xapi.utils;

import com.fabian.xapi.colors.TextUtil;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Shared command helper utilities for X-Projects plugins.
 */
public final class CommandUtil {

    private CommandUtil() {
    }

    public static void send(CommandSender sender, String message) {
        if (sender == null || message == null) return;
        sender.sendMessage(TextUtil.translateColors(message));
    }

    public static Player requirePlayer(CommandSender sender, String playerOnlyMessage) {
        if (sender instanceof Player) {
            return (Player) sender;
        }
        if (playerOnlyMessage != null && !playerOnlyMessage.isEmpty()) {
            send(sender, playerOnlyMessage);
        }
        return null;
    }

    public static List<String> tabComplete(String currentArg, Collection<String> options) {
        List<String> matches = new ArrayList<>();
        if (options == null) return matches;
        String lower = currentArg != null ? currentArg.toLowerCase() : "";
        for (String opt : options) {
            if (opt != null && opt.toLowerCase().startsWith(lower)) {
                matches.add(opt);
            }
        }
        return matches;
    }
}
