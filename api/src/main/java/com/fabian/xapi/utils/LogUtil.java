package com.fabian.xapi.utils;

import com.fabian.xapi.colors.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

/**
 * Unified console logger for X-Projects plugins.
 * Reads the custom {@code prefix} from the plugin's {@code config.yml}
 * (falling back to {@code &8[&b<PluginName>&8] }) and translates legacy
 * {@code &} codes, hex colors, and MiniMessage tags via {@link TextUtil}.
 */
public final class LogUtil {

    private LogUtil() {
    }

    public static void info(Plugin plugin, String message) {
        send(plugin, "", message);
    }

    public static void warn(Plugin plugin, String message) {
        send(plugin, "&e", message);
    }

    public static void error(Plugin plugin, String message) {
        send(plugin, "&c", message);
    }

    private static void send(Plugin plugin, String levelColor, String message) {
        String prefix = resolvePrefix(plugin);
        String formatted = TextUtil.translateColors(prefix + levelColor + (message != null ? message : ""));
        Bukkit.getConsoleSender().sendMessage(formatted);
    }

    public static String resolvePrefix(Plugin plugin) {
        if (plugin == null) {
            return "&8[&bX-API&8] ";
        }
        String custom = null;
        try {
            if (plugin.getConfig() != null) {
                custom = plugin.getConfig().getString("prefix");
            }
        } catch (Exception ignored) {
        }
        if (custom != null && !custom.trim().isEmpty()) {
            return custom.endsWith(" ") ? custom : custom + " ";
        }
        return "&8[&b" + plugin.getName() + "&8] ";
    }
}
