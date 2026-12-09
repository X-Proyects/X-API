package com.fabian.xapi.utils;

import com.fabian.xapi.colors.TextUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Shared player messaging, action bar, title, and sound helpers for X-Projects plugins
 * across Bukkit/Paper versions (1.8.8–26.3+).
 */
public final class PlayerUtil {

    private static Method sendTitle5Method;
    private static Method sendTitle2Method;
    private static boolean titleMethodsChecked = false;

    private PlayerUtil() {
    }

    public static void sendActionBar(Player player, String message) {
        TextUtil.sendActionBar(player, message);
    }

    public static void sendComponent(CommandSender sender, Component component) {
        TextUtil.sendComponent(sender, component);
    }

    @SuppressWarnings("deprecation")
    public static void sendTitle(Player player, String title, String subtitle, int fadeIn, int stay, int fadeOut) {
        if (player == null) return;
        String t = title != null ? TextUtil.translateColors(TextUtil.applyPapi(player, title)) : "";
        String sub = subtitle != null ? TextUtil.translateColors(TextUtil.applyPapi(player, subtitle)) : "";

        if (!titleMethodsChecked) {
            titleMethodsChecked = true;
            try {
                sendTitle5Method = Player.class.getMethod("sendTitle", String.class, String.class, int.class, int.class, int.class);
            } catch (NoSuchMethodException ignored) {
                sendTitle5Method = null;
            }
            try {
                sendTitle2Method = Player.class.getMethod("sendTitle", String.class, String.class);
            } catch (NoSuchMethodException ignored) {
                sendTitle2Method = null;
            }
        }

        if (sendTitle5Method != null) {
            try {
                sendTitle5Method.invoke(player, t, sub, fadeIn, stay, fadeOut);
                return;
            } catch (Throwable ignored) {
            }
        }

        if (sendNmsTitle18(player, t, sub, fadeIn, stay, fadeOut)) {
            return;
        }

        if (sendTitle2Method != null) {
            try {
                sendTitle2Method.invoke(player, t, sub);
            } catch (Throwable ignored) {
            }
        }
    }

    private static boolean sendNmsTitle18(Player player, String title, String subtitle, int fadeIn, int stay, int fadeOut) {
        try {
            String nmsVersion = Bukkit.getServer().getClass().getPackage().getName().split("\\.")[3];
            Class<?> packetPlayOutTitle = Class.forName("net.minecraft.server." + nmsVersion + ".PacketPlayOutTitle");
            Class<?> enumTitleAction = Class.forName("net.minecraft.server." + nmsVersion + ".PacketPlayOutTitle$EnumTitleAction");
            Class<?> iChatBaseComponent = Class.forName("net.minecraft.server." + nmsVersion + ".IChatBaseComponent");
            Class<?> chatSerializer = Class.forName("net.minecraft.server." + nmsVersion + ".IChatBaseComponent$ChatSerializer");
            Class<?> packetClass = Class.forName("net.minecraft.server." + nmsVersion + ".Packet");

            Object handle = player.getClass().getMethod("getHandle").invoke(player);
            Object connection = handle.getClass().getField("playerConnection").get(handle);
            Method sendPacket = connection.getClass().getMethod("sendPacket", packetClass);
            Method deserialize = chatSerializer.getMethod("a", String.class);

            Object timesAction = enumTitleAction.getField("TIMES").get(null);
            Constructor<?> timesCtor = packetPlayOutTitle.getConstructor(enumTitleAction, iChatBaseComponent, int.class, int.class, int.class);
            sendPacket.invoke(connection, timesCtor.newInstance(timesAction, null, fadeIn, stay, fadeOut));

            Constructor<?> textCtor = packetPlayOutTitle.getConstructor(enumTitleAction, iChatBaseComponent);
            if (!title.isEmpty()) {
                Object titleAction = enumTitleAction.getField("TITLE").get(null);
                Object titleComp = deserialize.invoke(null, "{\"text\":\"" + escapeJson(title) + "\"}");
                sendPacket.invoke(connection, textCtor.newInstance(titleAction, titleComp));
            }
            if (!subtitle.isEmpty()) {
                Object subAction = enumTitleAction.getField("SUBTITLE").get(null);
                Object subComp = deserialize.invoke(null, "{\"text\":\"" + escapeJson(subtitle) + "\"}");
                sendPacket.invoke(connection, textCtor.newInstance(subAction, subComp));
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String escapeJson(String input) {
        return input.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t");
    }

    public static void playSound(Player player, String soundName, float volume, float pitch) {
        SoundUtil.play(player, soundName, volume, pitch);
    }

    @SuppressWarnings("deprecation")
    public static String getDisplayName(Player player) {
        if (player == null) return "";
        if (TextUtil.isAdventureAvailable()) {
            String advName = AdventurePlayerBridge.getDisplayName(player);
            if (advName != null) {
                return advName;
            }
        }
        String display = player.getDisplayName();
        return display != null ? display : player.getName();
    }

    public static String getPlayerDisplayName(Player player) {
        return getDisplayName(player);
    }

    @SuppressWarnings("deprecation")
    public static void kickPlayer(Player player, String reason) {
        if (player == null) return;
        String processed = (reason != null && !reason.isEmpty()) ? TextUtil.applyPapi(player, reason) : "";
        if (TextUtil.isAdventureAvailable() && AdventurePlayerBridge.kick(player, processed)) {
            return;
        }
        player.kickPlayer(TextUtil.translateColors(processed));
    }

    private static final class AdventurePlayerBridge {
        private static final Method PLAYER_KICK_METHOD = findMethod(Player.class, "kick", Component.class);
        private static final Method PLAYER_DISPLAY_NAME_METHOD = findMethod(Player.class, "displayName");

        private static Method findMethod(Class<?> owner, String name, Class<?>... params) {
            try {
                return owner.getMethod(name, params);
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static boolean kick(Player player, String reason) {
            if (PLAYER_KICK_METHOD == null) return false;
            try {
                Component comp = (reason == null || reason.isEmpty())
                        ? Component.empty()
                        : TextUtil.component(reason);
                PLAYER_KICK_METHOD.invoke(player, comp);
                return true;
            } catch (Throwable ignored) {
                return false;
            }
        }

        private static String getDisplayName(Player player) {
            if (PLAYER_DISPLAY_NAME_METHOD == null) return null;
            try {
                Object result = PLAYER_DISPLAY_NAME_METHOD.invoke(player);
                if (result instanceof Component) {
                    return TextUtil.toLegacyString((Component) result);
                }
            } catch (Throwable ignored) {
            }
            return null;
        }
    }
}
