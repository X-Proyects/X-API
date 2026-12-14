package com.fabian.xapi.utils;

import com.fabian.xapi.colors.TextUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.time.Duration;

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
        String rawTitle = title != null ? TextUtil.applyPapi(player, title) : "";
        String rawSubtitle = subtitle != null ? TextUtil.applyPapi(player, subtitle) : "";

        if (TextUtil.isAdventureAvailable() && AdventurePlayerBridge.showTitle(player, rawTitle, rawSubtitle, fadeIn, stay, fadeOut)) {
            return;
        }

        String t = !rawTitle.isEmpty() ? TextUtil.translateColors(rawTitle) : "";
        String sub = !rawSubtitle.isEmpty() ? TextUtil.translateColors(rawSubtitle) : "";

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
        private static final Class<?> TITLE_CLASS = findClass("net.kyori.adventure.title.Title");
        private static final Class<?> TIMES_CLASS = findClass("net.kyori.adventure.title.Title$Times");
        private static final Method SHOW_TITLE_METHOD = findShowTitleMethod();
        private static final Method TIMES_FACTORY_METHOD = findTimesFactoryMethod();
        private static final Method TITLE_FACTORY_METHOD = findTitleFactoryMethod();

        private static Class<?> findClass(String name) {
            try {
                return Class.forName(name);
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static Method findMethod(Class<?> owner, String name, Class<?>... params) {
            if (owner == null) return null;
            try {
                return owner.getMethod(name, params);
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static Method findShowTitleMethod() {
            if (TITLE_CLASS == null) return null;
            Method m = findMethod(Player.class, "showTitle", TITLE_CLASS);
            if (m != null) return m;
            Class<?> audience = findClass("net.kyori.adventure.audience.Audience");
            return findMethod(audience, "showTitle", TITLE_CLASS);
        }

        private static Method findTimesFactoryMethod() {
            if (TIMES_CLASS == null) return null;
            return findMethod(TIMES_CLASS, "times", Duration.class, Duration.class, Duration.class);
        }

        private static Method findTitleFactoryMethod() {
            if (TITLE_CLASS == null || TIMES_CLASS == null) return null;
            return findMethod(TITLE_CLASS, "title", Component.class, Component.class, TIMES_CLASS);
        }

        private static boolean showTitle(Player player, String rawTitle, String rawSubtitle, int fadeInTicks, int stayTicks, int fadeOutTicks) {
            if (SHOW_TITLE_METHOD == null || TIMES_FACTORY_METHOD == null || TITLE_FACTORY_METHOD == null) {
                return false;
            }
            if (!SHOW_TITLE_METHOD.getDeclaringClass().isInstance(player)) {
                return false;
            }
            try {
                Component titleComp = (rawTitle == null || rawTitle.isEmpty()) ? Component.empty() : TextUtil.component(rawTitle);
                Component subComp = (rawSubtitle == null || rawSubtitle.isEmpty()) ? Component.empty() : TextUtil.component(rawSubtitle);
                Object times = TIMES_FACTORY_METHOD.invoke(null,
                        Duration.ofMillis(Math.max(0, fadeInTicks) * 50L),
                        Duration.ofMillis(Math.max(0, stayTicks) * 50L),
                        Duration.ofMillis(Math.max(0, fadeOutTicks) * 50L));
                Object advTitle = TITLE_FACTORY_METHOD.invoke(null, titleComp, subComp, times);
                SHOW_TITLE_METHOD.invoke(player, advTitle);
                return true;
            } catch (Throwable ignored) {
                return false;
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
