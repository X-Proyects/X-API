package com.fabian.xapi.colors;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Unified Color & Text Utility for X-Projects plugins.
 * Supports legacy &amp; codes, &amp;#RRGGBB hex, Spigot &amp;x hex, MiniMessage tags,
 * and PlaceholderAPI (via reflection). Gracefully falls back to legacy
 * translation if Adventure is not present on older Spigot servers.
 */
public final class TextUtil {

    private static final Pattern HEX_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})");
    private static final Pattern SPIGOT_HEX_PATTERN = Pattern.compile("(?i)&x(&[A-Fa-f0-9]){6}");

    private static boolean adventureAvailable = false;
    private static Object miniMessage;
    private static Object legacySerializer;

    private static boolean papiAvailable = false;
    private static Method setPlaceholdersMethod;

    static {
        try {
            Class.forName("net.kyori.adventure.text.minimessage.MiniMessage");
            miniMessage = MiniMessage.miniMessage();
            legacySerializer = LegacyComponentSerializer.legacySection();
            adventureAvailable = true;
        } catch (Throwable ignored) {
            adventureAvailable = false;
        }

        try {
            Class<?> papiClass = Class.forName("me.clip.placeholderapi.PlaceholderAPI");
            setPlaceholdersMethod = papiClass.getMethod("setPlaceholders", org.bukkit.OfflinePlayer.class, String.class);
            papiAvailable = true;
        } catch (Throwable ignored) {
            papiAvailable = false;
        }
    }

    private TextUtil() {
    }

    public static String translateColors(String text) {
        if (text == null || text.isEmpty()) return text;
        if (adventureAvailable) {
            try {
                String converted = convertLegacyAndHex(text);
                Component component = ((MiniMessage) miniMessage).deserialize(converted);
                return ((LegacyComponentSerializer) legacySerializer).serialize(component);
            } catch (Throwable ignored) {
            }
        }
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    public static String translate(String input) {
        return translateColors(input);
    }

    public static List<String> translate(List<String> input) {
        if (input == null) return new ArrayList<>();
        List<String> out = new ArrayList<>(input.size());
        for (String s : input) {
            out.add(translateColors(s));
        }
        return out;
    }

    public static String stripColor(String input) {
        if (input == null) return null;
        return ChatColor.stripColor(input);
    }

    public static void sendMessage(CommandSender sender, String message) {
        if (sender == null || message == null || message.isEmpty()) return;
        if (sender instanceof Player) {
            message = applyPapi((Player) sender, message);
        }
        sender.sendMessage(translateColors(message));
    }

    public static String applyPapi(Player player, String text) {
        if (text == null || text.isEmpty()) return text;
        if (player != null && papiAvailable && setPlaceholdersMethod != null) {
            try {
                text = (String) setPlaceholdersMethod.invoke(null, player, text);
            } catch (Exception ignored) {
            }
        }
        return text;
    }

    public static Component component(String input) {
        if (input == null || input.isEmpty()) return Component.empty();
        return ((MiniMessage) miniMessage).deserialize(convertLegacyAndHex(input));
    }

    public static List<Component> component(List<String> input) {
        if (input == null) return new ArrayList<>();
        List<Component> out = new ArrayList<>(input.size());
        for (String s : input) {
            out.add(component(s));
        }
        return out;
    }

    public static Component format(Player player, String text) {
        if (text == null || text.isEmpty()) return Component.empty();
        text = applyPapi(player, text);
        text = convertLegacyAndHex(text);
        try {
            return ((MiniMessage) miniMessage).deserialize(text);
        } catch (Throwable e) {
            return Component.text(text);
        }
    }

    public static String formatLegacy(Player player, String text) {
        if (text == null || text.isEmpty()) return "";
        return translateColors(applyPapi(player, text));
    }

    public static String toLegacyString(Component component) {
        if (component == null) return "";
        return ((LegacyComponentSerializer) legacySerializer).serialize(component);
    }

    public static void send(CommandSender sender, String message) {
        if (sender == null || message == null || message.isEmpty()) return;
        if (sender instanceof Player) {
            sender.sendMessage(message);
        } else {
            sender.sendMessage(ChatColor.stripColor(message));
        }
    }

    public static String convertLegacyAndHex(String text) {
        if (text == null || text.isEmpty()) return text;

        text = text.replace('\u00a7', '&');
        text = text.replaceAll("(?i)<color:&#([A-Fa-f0-9]{6})>", "<#$1>");

        Matcher spigotMatcher = SPIGOT_HEX_PATTERN.matcher(text);
        StringBuffer spigotBuilder = new StringBuffer();
        while (spigotMatcher.find()) {
            String hex = spigotMatcher.group().replaceAll("[&xX]", "");
            spigotMatcher.appendReplacement(spigotBuilder, "<#" + hex + ">");
        }
        spigotMatcher.appendTail(spigotBuilder);
        text = spigotBuilder.toString();

        Matcher hexMatcher = HEX_PATTERN.matcher(text);
        StringBuffer builder = new StringBuffer();
        while (hexMatcher.find()) {
            hexMatcher.appendReplacement(builder, "<#" + hexMatcher.group(1) + ">");
        }
        hexMatcher.appendTail(builder);
        text = builder.toString();

        return text.replace("&0", "<black>")
                .replace("&1", "<dark_blue>")
                .replace("&2", "<dark_green>")
                .replace("&3", "<dark_aqua>")
                .replace("&4", "<dark_red>")
                .replace("&5", "<dark_purple>")
                .replace("&6", "<gold>")
                .replace("&7", "<gray>")
                .replace("&8", "<dark_gray>")
                .replace("&9", "<blue>")
                .replace("&a", "<green>")
                .replace("&b", "<aqua>")
                .replace("&c", "<red>")
                .replace("&d", "<light_purple>")
                .replace("&e", "<yellow>")
                .replace("&f", "<white>")
                .replace("&l", "<bold>")
                .replace("&m", "<strikethrough>")
                .replace("&n", "<underlined>")
                .replace("&o", "<italic>")
                .replace("&r", "<reset>");
    }

    public static boolean isAdventureAvailable() {
        return adventureAvailable;
    }

    public static boolean isPapiAvailable() {
        return papiAvailable;
    }
}
