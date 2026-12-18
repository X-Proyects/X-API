package com.fabian.xapi.hooks;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;

/**
 * Reflection-based bridge for DiscordSRV integration.
 * Supports full player chat processing ({@code processChatMessage} with webhooks, avatars,
 * formats, and filters) as well as direct channel messages and alerts.
 */
public final class DiscordSRVHook {

    private static volatile boolean checked = false;
    private static volatile boolean available = false;
    private static volatile long nextRetryAt = 0L;

    private static Plugin discordSrvPlugin;
    private static Method getMainTextChannelMethod;
    private static Method getDestinationTextChannelMethod;
    private static Method processChatMessage5Method;
    private static Method processChatMessage4Method;

    private DiscordSRVHook() {
    }

    public static synchronized boolean checkAvailable() {
        if (checked) {
            return available;
        }
        long now = System.currentTimeMillis();
        if (now < nextRetryAt) {
            return false;
        }
        try {
            Plugin plugin = Bukkit.getPluginManager().getPlugin("DiscordSRV");
            if (plugin == null) {
                available = false;
                checked = true;
                return false;
            }
            if (!plugin.isEnabled()) {
                available = false;
                checked = false;
                nextRetryAt = now + 1000L;
                return false;
            }

            Class<?> srvClass = plugin.getClass();
            try {
                getMainTextChannelMethod = srvClass.getMethod("getMainTextChannel");
            } catch (NoSuchMethodException ignored) {
            }

            try {
                getDestinationTextChannelMethod = srvClass.getMethod("getDestinationTextChannelForGameChannelName", String.class);
            } catch (NoSuchMethodException ignored) {
            }

            try {
                processChatMessage5Method = srvClass.getMethod("processChatMessage",
                        Player.class, String.class, String.class, boolean.class, Event.class);
            } catch (NoSuchMethodException ignored) {
            }

            try {
                processChatMessage4Method = srvClass.getMethod("processChatMessage",
                        Player.class, String.class, String.class, boolean.class);
            } catch (NoSuchMethodException ignored) {
            }

            discordSrvPlugin = plugin;
            available = true;
            checked = true;
            nextRetryAt = 0L;
        } catch (Throwable ignored) {
            available = false;
            checked = false;
            nextRetryAt = now + 1000L;
        }
        return available;
    }

    public static boolean isAvailable() {
        if (checked) {
            return available && discordSrvPlugin != null && discordSrvPlugin.isEnabled();
        }
        if (System.currentTimeMillis() < nextRetryAt) {
            return false;
        }
        return checkAvailable();
    }

    public static synchronized void reset() {
        checked = false;
        available = false;
        nextRetryAt = 0L;
        discordSrvPlugin = null;
        getMainTextChannelMethod = null;
        getDestinationTextChannelMethod = null;
        processChatMessage5Method = null;
        processChatMessage4Method = null;
    }

    /**
     * Forwards a player's chat message through DiscordSRV's {@code processChatMessage}
     * pipeline on the default {@code "global"} channel, preserving webhooks, avatars,
     * chat formatting, and filters.
     */
    public static boolean processChatMessage(Player player, String message) {
        return processChatMessage(player, message, "global", false, null);
    }

    /**
     * Forwards a player's chat message through DiscordSRV's {@code processChatMessage}
     * pipeline for the given channel and originating Bukkit event.
     */
    public static boolean processChatMessage(Player player, String message, String channel, Event event) {
        return processChatMessage(player, message, channel, false, event);
    }

    /**
     * Forwards a player's chat message through DiscordSRV's {@code processChatMessage}
     * pipeline with full control over channel, cancelled flag, and Bukkit event context.
     */
    public static boolean processChatMessage(Player player, String message, String channel, boolean cancelled, Event event) {
        if (player == null || message == null || message.trim().isEmpty() || !isAvailable()) {
            return false;
        }
        String targetChannel = (channel != null && !channel.trim().isEmpty()) ? channel : "global";
        try {
            if (processChatMessage5Method != null) {
                processChatMessage5Method.invoke(discordSrvPlugin, player, message, targetChannel, cancelled, event);
                return true;
            }
            if (processChatMessage4Method != null) {
                processChatMessage4Method.invoke(discordSrvPlugin, player, message, targetChannel, cancelled);
                return true;
            }
            return false;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean sendMessage(String message) {
        return sendMessage(null, message);
    }

    public static boolean sendMessage(String channelName, String message) {
        if (message == null || message.trim().isEmpty() || !isAvailable()) {
            return false;
        }
        try {
            Object channel = null;
            if (channelName != null && !channelName.isEmpty() && getDestinationTextChannelMethod != null) {
                channel = getDestinationTextChannelMethod.invoke(discordSrvPlugin, channelName);
            }
            if (channel == null && getMainTextChannelMethod != null) {
                channel = getMainTextChannelMethod.invoke(discordSrvPlugin);
            }
            if (channel == null) {
                return false;
            }

            Method sendMessageMethod = findSendMessageMethod(channel.getClass());
            if (sendMessageMethod == null) return false;

            Object action = sendMessageMethod.invoke(channel, message);
            if (action != null) {
                try {
                    Method queueMethod = action.getClass().getMethod("queue");
                    queueMethod.invoke(action);
                    return true;
                } catch (NoSuchMethodException e) {
                    return true;
                }
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean sendAlert(String title, String message) {
        if (!isAvailable()) return false;
        String formatted = (title != null && !title.isEmpty())
                ? "**[" + title + "]** " + (message != null ? message : "")
                : (message != null ? message : "");
        return sendMessage("alerts", formatted) || sendMessage(formatted);
    }

    private static Method findSendMessageMethod(Class<?> channelClass) {
        try {
            return channelClass.getMethod("sendMessage", CharSequence.class);
        } catch (NoSuchMethodException e) {
            try {
                return channelClass.getMethod("sendMessage", String.class);
            } catch (NoSuchMethodException e2) {
                return null;
            }
        }
    }
}
