package com.fabian.xapi.hooks;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;

/**
 * Reflection-based bridge for DiscordSRV integration.
 * Sends global chat, staff alerts, and punishment notifications to Discord channels.
 */
public final class DiscordSRVHook {

    private static volatile boolean checked = false;
    private static volatile boolean available = false;

    private static Plugin discordSrvPlugin;
    private static Method getMainTextChannelMethod;
    private static Method getDestinationTextChannelMethod;

    private DiscordSRVHook() {
    }

    public static synchronized boolean checkAvailable() {
        if (checked) {
            return available;
        }
        try {
            Plugin plugin = Bukkit.getPluginManager().getPlugin("DiscordSRV");
            if (plugin == null || !plugin.isEnabled()) {
                available = false;
                checked = true;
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

            discordSrvPlugin = plugin;
            available = true;
        } catch (Throwable ignored) {
            available = false;
        } finally {
            checked = true;
        }
        return available;
    }

    public static boolean isAvailable() {
        if (!checked) {
            return checkAvailable();
        }
        return available && discordSrvPlugin != null && discordSrvPlugin.isEnabled();
    }

    public static synchronized void reset() {
        checked = false;
        available = false;
        discordSrvPlugin = null;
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
