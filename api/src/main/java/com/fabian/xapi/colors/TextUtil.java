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
    private static volatile boolean papiAvailable = false;
    private static volatile Method setPlaceholdersMethod;

    static {
        ensureAdventure();
        ensurePapi();
    }

    private TextUtil() {
    }

    private static synchronized boolean ensureAdventure() {
        if (adventureAvailable) {
            return true;
        }
        try {
            Class.forName("net.kyori.adventure.text.Component");
            Class.forName("net.kyori.adventure.text.minimessage.MiniMessage");
            Class.forName("net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer");
            adventureAvailable = AdventureBridge.isReady();
            return adventureAvailable;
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

    public static String translateColors(String text) {
        if (text == null || text.isEmpty()) return text;
        if (ensureAdventure()) {
            String translated = AdventureBridge.translateColors(text);
            if (translated != null) {
                return translated;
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
        if (ensureAdventure() && AdventureBridge.sendMessage(sender, message)) {
            return;
        }
        sender.sendMessage(translateColors(message));
    }

    public static void sendComponent(CommandSender sender, Component component) {
        if (sender == null || component == null) return;
        if (!ensureAdventure()) {
            throw new IllegalStateException("Adventure API is not available.");
        }
        AdventureBridge.sendComponent(sender, component);
    }

    @SuppressWarnings("deprecation")
    public static void sendActionBar(Player player, String message) {
        if (player == null || message == null) return;
        String processed = applyPapi(player, message);

        if (ensureAdventure() && AdventureBridge.sendActionBar(player, processed)) {
            return;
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
        return AdventureBridge.component(input);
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
        return AdventureBridge.component(applyPapi(player, text));
    }

    public static String formatLegacy(Player player, String text) {
        if (text == null || text.isEmpty()) return "";
        return translateColors(applyPapi(player, text));
    }

    public static String toLegacyString(Component component) {
        if (component == null) return "";
        if (!ensureAdventure()) {
            throw new IllegalStateException("Adventure API is not available.");
        }
        return AdventureBridge.toLegacyString(component);
    }

    public static void send(CommandSender sender, String message) {
        if (sender == null || message == null || message.isEmpty()) return;
        if (sender instanceof Player) {
            sender.sendMessage(message);
        } else {
            sender.sendMessage(ChatColor.stripColor(message));
        }
    }

    @SuppressWarnings("deprecation")
    public static void broadcast(String message) {
        if (message == null || message.isEmpty()) return;
        if (ensureAdventure() && AdventureBridge.broadcast(message)) {
            return;
        }
        org.bukkit.Bukkit.broadcastMessage(translateColors(message));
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

    private static final class AdventureBridge {
        private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();
        private static final LegacyComponentSerializer LEGACY_SERIALIZER = buildSerializer();
        private static final Class<?> AUDIENCE_CLASS = findAudienceClass();
        private static final Method AUDIENCE_SEND_MESSAGE = findAudienceMethod("sendMessage");
        private static final Method AUDIENCE_SEND_ACTION_BAR = findAudienceMethod("sendActionBar");
        private static final Method BUKKIT_BROADCAST = findBukkitBroadcast();

        private static LegacyComponentSerializer buildSerializer() {
            LegacyComponentSerializer.Builder builder = LegacyComponentSerializer.builder().character('\u00a7');
            if (TextUtil.hasLegacyHexSupport()) {
                builder.hexColors().useUnusualXRepeatedCharacterHexFormat();
            }
            return builder.build();
        }

        private static Class<?> findAudienceClass() {
            try {
                return Class.forName("net.kyori.adventure.audience.Audience");
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static Method findAudienceMethod(String name) {
            if (AUDIENCE_CLASS == null) return null;
            try {
                return AUDIENCE_CLASS.getMethod(name, Component.class);
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static Method findBukkitBroadcast() {
            try {
                return org.bukkit.Bukkit.class.getMethod("broadcast", Component.class);
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static boolean isReady() {
            return MINI_MESSAGE != null && LEGACY_SERIALIZER != null;
        }

        private static String translateColors(String text) {
            try {
                String converted = TextUtil.convertLegacyAndHex(text);
                Component component = MINI_MESSAGE.deserialize(converted);
                return LEGACY_SERIALIZER.serialize(component);
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static Component component(String input) {
            if (input == null || input.isEmpty()) return Component.empty();
            try {
                return MINI_MESSAGE.deserialize(TextUtil.convertLegacyAndHex(input));
            } catch (Throwable e) {
                return Component.text(TextUtil.translateColors(input));
            }
        }

        private static String toLegacyString(Component component) {
            try {
                return LEGACY_SERIALIZER.serialize(component);
            } catch (Throwable e) {
                return component.toString();
            }
        }

        private static boolean sendMessage(CommandSender sender, String message) {
            if (AUDIENCE_CLASS == null || !AUDIENCE_CLASS.isInstance(sender) || AUDIENCE_SEND_MESSAGE == null) {
                return false;
            }
            try {
                AUDIENCE_SEND_MESSAGE.invoke(sender, component(message));
                return true;
            } catch (Throwable ignored) {
                return false;
            }
        }

        private static boolean sendActionBar(Player player, String processed) {
            if (AUDIENCE_CLASS == null || !AUDIENCE_CLASS.isInstance(player) || AUDIENCE_SEND_ACTION_BAR == null) {
                return false;
            }
            try {
                AUDIENCE_SEND_ACTION_BAR.invoke(player, component(processed));
                return true;
            } catch (Throwable ignored) {
                return false;
            }
        }

        private static void sendComponent(CommandSender sender, Component component) {
            if (AUDIENCE_CLASS != null && AUDIENCE_CLASS.isInstance(sender) && AUDIENCE_SEND_MESSAGE != null) {
                try {
                    AUDIENCE_SEND_MESSAGE.invoke(sender, component);
                    return;
                } catch (Throwable ignored) {
                }
            }
            sender.sendMessage(toLegacyString(component));
        }

        private static boolean broadcast(String message) {
            if (BUKKIT_BROADCAST == null) return false;
            try {
                BUKKIT_BROADCAST.invoke(null, component(message));
                return true;
            } catch (Throwable ignored) {
                return false;
            }
        }
    }
}
