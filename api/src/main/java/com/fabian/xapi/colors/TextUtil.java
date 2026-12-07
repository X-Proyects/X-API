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
    private static final Pattern LEGACY_CODE_PATTERN = Pattern.compile("(?i)&([0-9a-fk-or])");

    private static volatile boolean adventureAvailable = false;
    private static volatile Object miniMessage;
    private static volatile Object legacySerializer;

    private static volatile boolean papiAvailable = false;
    private static volatile Method setPlaceholdersMethod;

    private static volatile boolean audienceChecked = false;
    private static volatile Class<?> audienceClass;
    private static volatile Method audienceSendMessageMethod;
    private static volatile Method audienceSendActionBarMethod;

    static {
        ensureAdventure();
        ensurePapi();
    }

    private TextUtil() {
    }

    private static synchronized boolean ensureAdventure() {
        if (adventureAvailable && miniMessage != null && legacySerializer != null) {
            return true;
        }
        try {
            Class.forName("net.kyori.adventure.text.Component");
            Class.forName("net.kyori.adventure.text.minimessage.MiniMessage");
            miniMessage = MiniMessage.miniMessage();
            LegacyComponentSerializer.Builder builder = LegacyComponentSerializer.builder().character('\u00a7');
            if (hasLegacyHexSupport()) {
                builder.hexColors().useUnusualXRepeatedCharacterHexFormat();
            }
            legacySerializer = builder.build();
            adventureAvailable = true;
            return true;
        } catch (Throwable ignored) {
            adventureAvailable = false;
            return false;
        }
    }

    private static synchronized boolean ensurePapi() {
        if (papiAvailable && setPlaceholdersMethod != null) {
            return true;
        }
        try {
            Class<?> papiClass = Class.forName("me.clip.placeholderapi.PlaceholderAPI");
            setPlaceholdersMethod = papiClass.getMethod("setPlaceholders", org.bukkit.OfflinePlayer.class, String.class);
            papiAvailable = true;
            return true;
        } catch (Throwable ignored) {
            papiAvailable = false;
            return false;
        }
    }

    private static void ensureAudienceMethods() {
        if (audienceChecked) return;
        synchronized (TextUtil.class) {
            if (audienceChecked) return;
            try {
                Class<?> audClass = Class.forName("net.kyori.adventure.audience.Audience");
                Class<?> compClass = Class.forName("net.kyori.adventure.text.Component");
                audienceSendMessageMethod = audClass.getMethod("sendMessage", compClass);
                audienceSendActionBarMethod = audClass.getMethod("sendActionBar", compClass);
                audienceClass = audClass;
            } catch (Throwable ignored) {
                audienceClass = null;
            } finally {
                audienceChecked = true;
            }
        }
    }

    public static String translateColors(String text) {
        if (text == null || text.isEmpty()) return text;
        if (ensureAdventure()) {
            try {
                String converted = convertLegacyAndHex(text);
                Component component = ((MiniMessage) miniMessage).deserialize(converted);
                return ((LegacyComponentSerializer) legacySerializer).serialize(component);
            } catch (Throwable ignored) {
            }
        }
        return ChatColor.translateAlternateColorCodes('&', translateLegacyHexFallback(text));
    }

    private static volatile boolean legacyHexChecked = false;
    private static volatile boolean legacyHexSupported = false;

    private static boolean hasLegacyHexSupport() {
        if (!legacyHexChecked) {
            synchronized (TextUtil.class) {
                if (!legacyHexChecked) {
                    try {
                        Class<?> bungeeColor = Class.forName("net.md_5.bungee.api.ChatColor");
                        bungeeColor.getMethod("of", String.class);
                        legacyHexSupported = true;
                    } catch (Throwable ignored) {
                        legacyHexSupported = false;
                    } finally {
                        legacyHexChecked = true;
                    }
                }
            }
        }
        return legacyHexSupported;
    }

    private static String translateLegacyHexFallback(String text) {
        boolean hexSupported = hasLegacyHexSupport();
        if (!hexSupported) {
            Matcher spigotMatcher = SPIGOT_HEX_PATTERN.matcher(text);
            StringBuffer spigotBuf = new StringBuffer();
            while (spigotMatcher.find()) {
                String hex = spigotMatcher.group().replaceAll("[&xX]", "");
                spigotMatcher.appendReplacement(spigotBuf, Matcher.quoteReplacement(nearestLegacyColor(hex)));
            }
            spigotMatcher.appendTail(spigotBuf);
            text = spigotBuf.toString();
        }

        Matcher hexMatcher = HEX_PATTERN.matcher(text);
        StringBuffer builder = new StringBuffer();
        while (hexMatcher.find()) {
            String hex = hexMatcher.group(1);
            String replacement;
            if (hexSupported) {
                StringBuilder xHex = new StringBuilder("&x");
                for (int i = 0; i < hex.length(); i++) {
                    xHex.append('&').append(hex.charAt(i));
                }
                replacement = xHex.toString();
            } else {
                replacement = nearestLegacyColor(hex);
            }
            hexMatcher.appendReplacement(builder, Matcher.quoteReplacement(replacement));
        }
        hexMatcher.appendTail(builder);
        return builder.toString();
    }

    private static String nearestLegacyColor(String hex) {
        int rgb;
        try {
            rgb = Integer.parseInt(hex, 16);
        } catch (NumberFormatException e) {
            return "&f";
        }
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;

        char[] codes = {'0', '1', '2', '3', '4', '5', '6', '7', '8', '9', 'a', 'b', 'c', 'd', 'e', 'f'};
        int[][] palette = {
                {0, 0, 0}, {0, 0, 170}, {0, 170, 0}, {0, 170, 170},
                {170, 0, 0}, {170, 0, 170}, {255, 170, 0}, {170, 170, 170},
                {85, 85, 85}, {85, 85, 255}, {85, 255, 85}, {85, 255, 255},
                {255, 85, 85}, {255, 85, 255}, {255, 255, 85}, {255, 255, 255}
        };

        int bestIdx = 15;
        int bestDist = Integer.MAX_VALUE;
        for (int i = 0; i < palette.length; i++) {
            int dr = r - palette[i][0];
            int dg = g - palette[i][1];
            int db = b - palette[i][2];
            int dist = dr * dr + dg * dg + db * db;
            if (dist < bestDist) {
                bestDist = dist;
                bestIdx = i;
            }
        }
        return "&" + codes[bestIdx];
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
        if (ensureAdventure()) {
            ensureAudienceMethods();
            if (audienceClass != null && audienceClass.isInstance(sender) && audienceSendMessageMethod != null) {
                try {
                    Component comp = component(message);
                    audienceSendMessageMethod.invoke(sender, comp);
                    return;
                } catch (Throwable ignored) {
                }
            }
        }
        sender.sendMessage(translateColors(message));
    }

    public static void sendComponent(CommandSender sender, Component component) {
        if (sender == null || component == null) return;
        ensureAudienceMethods();
        if (audienceClass != null && audienceClass.isInstance(sender) && audienceSendMessageMethod != null) {
            try {
                audienceSendMessageMethod.invoke(sender, component);
                return;
            } catch (Throwable ignored) {
            }
        }
        sender.sendMessage(toLegacyString(component));
    }

    @SuppressWarnings("deprecation")
    public static void sendActionBar(Player player, String message) {
        if (player == null || message == null) return;
        String processed = applyPapi(player, message);

        if (ensureAdventure()) {
            ensureAudienceMethods();
            if (audienceClass != null && audienceClass.isInstance(player) && audienceSendActionBarMethod != null) {
                try {
                    Component comp = component(processed);
                    audienceSendActionBarMethod.invoke(player, comp);
                    return;
                } catch (Throwable ignored) {
                }
            }
        }

        String legacyText = translateColors(processed);
        if (BungeeActionBarSupport.send(player, legacyText)) {
            return;
        }
        sendNmsActionBar18(player, legacyText);
    }

    private static void sendNmsActionBar18(Player player, String legacyText) {
        try {
            String nmsVersion = org.bukkit.Bukkit.getServer().getClass().getPackage().getName().split("\\.")[3];
            Class<?> packetPlayOutChat = Class.forName("net.minecraft.server." + nmsVersion + ".PacketPlayOutChat");
            Class<?> iChatBaseComponent = Class.forName("net.minecraft.server." + nmsVersion + ".IChatBaseComponent");
            Class<?> chatSerializer = Class.forName("net.minecraft.server." + nmsVersion + ".IChatBaseComponent$ChatSerializer");
            Class<?> packetClass = Class.forName("net.minecraft.server." + nmsVersion + ".Packet");

            String safeJson = legacyText.replace("\\", "\\\\").replace("\"", "\\\"")
                    .replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t");
            Object comp = chatSerializer.getMethod("a", String.class)
                    .invoke(null, "{\"text\":\"" + safeJson + "\"}");
            Object packet = packetPlayOutChat.getConstructor(iChatBaseComponent, byte.class).newInstance(comp, (byte) 2);
            Object handle = player.getClass().getMethod("getHandle").invoke(player);
            Object connection = handle.getClass().getField("playerConnection").get(handle);
            connection.getClass().getMethod("sendPacket", packetClass).invoke(connection, packet);
        } catch (Throwable ignored) {
        }
    }

    private static final class BungeeActionBarSupport {
        private static final boolean SUPPORTED;

        static {
            boolean ok = false;
            try {
                Class.forName("net.md_5.bungee.api.ChatMessageType");
                Class.forName("net.md_5.bungee.api.chat.TextComponent");
                ok = true;
            } catch (Throwable ignored) {
            }
            SUPPORTED = ok;
        }

        private static boolean send(Player player, String legacyText) {
            if (!SUPPORTED) return false;
            try {
                player.spigot().sendMessage(
                        net.md_5.bungee.api.ChatMessageType.ACTION_BAR,
                        net.md_5.bungee.api.chat.TextComponent.fromLegacyText(legacyText)
                );
                return true;
            } catch (Throwable ignored) {
                return false;
            }
        }
    }

    public static String applyPapi(Player player, String text) {
        if (text == null || text.isEmpty()) return text;
        if (player != null && ensurePapi() && setPlaceholdersMethod != null) {
            try {
                text = (String) setPlaceholdersMethod.invoke(null, player, text);
            } catch (Exception ignored) {
            }
        }
        return text;
    }

    public static Component component(String input) {
        if (!ensureAdventure()) {
            throw new IllegalStateException("Adventure API is not available.");
        }
        if (input == null || input.isEmpty()) return Component.empty();
        try {
            return ((MiniMessage) miniMessage).deserialize(convertLegacyAndHex(input));
        } catch (Throwable e) {
            return Component.text(translateColors(input));
        }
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
        if (!ensureAdventure()) {
            throw new IllegalStateException("Adventure API is not available.");
        }
        if (text == null || text.isEmpty()) return Component.empty();
        text = applyPapi(player, text);
        try {
            return ((MiniMessage) miniMessage).deserialize(convertLegacyAndHex(text));
        } catch (Throwable e) {
            return Component.text(translateColors(text));
        }
    }

    public static String formatLegacy(Player player, String text) {
        if (text == null || text.isEmpty()) return "";
        return translateColors(applyPapi(player, text));
    }

    public static String toLegacyString(Component component) {
        if (component == null) return "";
        if (!ensureAdventure() || legacySerializer == null) {
            throw new IllegalStateException("Adventure API is not available.");
        }
        try {
            return ((LegacyComponentSerializer) legacySerializer).serialize(component);
        } catch (Throwable e) {
            return component.toString();
        }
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

        // Short HTML tags to MiniMessage tags
        text = text.replaceAll("(?i)<(/?)b>", "<$1bold>");
        text = text.replaceAll("(?i)<(/?)i>", "<$1italic>");
        text = text.replaceAll("(?i)<(/?)u>", "<$1underlined>");
        text = text.replaceAll("(?i)<(/?)s>", "<$1strikethrough>");

        Matcher spigotMatcher = SPIGOT_HEX_PATTERN.matcher(text);
        StringBuffer spigotBuilder = new StringBuffer();
        while (spigotMatcher.find()) {
            String hex = spigotMatcher.group().replaceAll("[&xX]", "");
            spigotMatcher.appendReplacement(spigotBuilder, Matcher.quoteReplacement("<#" + hex + ">"));
        }
        spigotMatcher.appendTail(spigotBuilder);
        text = spigotBuilder.toString();

        Matcher hexMatcher = HEX_PATTERN.matcher(text);
        StringBuffer builder = new StringBuffer();
        while (hexMatcher.find()) {
            hexMatcher.appendReplacement(builder, Matcher.quoteReplacement("<#" + hexMatcher.group(1) + ">"));
        }
        hexMatcher.appendTail(builder);
        text = builder.toString();

        Matcher legacyMatcher = LEGACY_CODE_PATTERN.matcher(text);
        StringBuffer legacyBuilder = new StringBuffer();
        while (legacyMatcher.find()) {
            String tag = legacyCodeToMiniMessage(Character.toLowerCase(legacyMatcher.group(1).charAt(0)));
            legacyMatcher.appendReplacement(legacyBuilder, Matcher.quoteReplacement(tag));
        }
        legacyMatcher.appendTail(legacyBuilder);
        return legacyBuilder.toString();
    }

    private static String legacyCodeToMiniMessage(char code) {
        switch (code) {
            case '0': return "<black>";
            case '1': return "<dark_blue>";
            case '2': return "<dark_green>";
            case '3': return "<dark_aqua>";
            case '4': return "<dark_red>";
            case '5': return "<dark_purple>";
            case '6': return "<gold>";
            case '7': return "<gray>";
            case '8': return "<dark_gray>";
            case '9': return "<blue>";
            case 'a': return "<green>";
            case 'b': return "<aqua>";
            case 'c': return "<red>";
            case 'd': return "<light_purple>";
            case 'e': return "<yellow>";
            case 'f': return "<white>";
            case 'k': return "<obfuscated>";
            case 'l': return "<bold>";
            case 'm': return "<strikethrough>";
            case 'n': return "<underlined>";
            case 'o': return "<italic>";
            case 'r': return "<reset>";
            default: return "&" + code;
        }
    }

    public static boolean isAdventureAvailable() {
        return ensureAdventure();
    }

    public static boolean isPapiAvailable() {
        return ensurePapi();
    }
}
