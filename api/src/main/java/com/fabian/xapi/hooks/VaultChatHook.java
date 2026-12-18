package com.fabian.xapi.hooks;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.lang.reflect.Method;

/**
 * Reflection-based bridge for Vault Chat (permissions/chat prefixes and groups).
 */
public final class VaultChatHook {

    private static volatile boolean checked = false;
    private static volatile boolean available = false;
    private static volatile long nextRetryAt = 0L;

    private static Object chatProvider;
    private static Method getPlayerPrefixMethod;
    private static Method getPlayerSuffixMethod;
    private static Method getPrimaryGroupMethod;

    private VaultChatHook() {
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
            Plugin vault = Bukkit.getPluginManager().getPlugin("Vault");
            if (vault == null) {
                available = false;
                checked = true;
                return false;
            }
            if (!vault.isEnabled()) {
                available = false;
                checked = false;
                nextRetryAt = now + 1000L;
                return false;
            }

            Class<?> chatClass = Class.forName("net.milkbowl.vault.chat.Chat");
            RegisteredServiceProvider<?> rsp = Bukkit.getServicesManager().getRegistration(chatClass);
            if (rsp == null || rsp.getProvider() == null) {
                available = false;
                checked = false;
                nextRetryAt = now + 5000L;
                return false;
            }

            chatProvider = rsp.getProvider();
            getPlayerPrefixMethod = chatClass.getMethod("getPlayerPrefix", Player.class);
            getPlayerSuffixMethod = chatClass.getMethod("getPlayerSuffix", Player.class);
            getPrimaryGroupMethod = chatClass.getMethod("getPrimaryGroup", Player.class);

            available = true;
            checked = true;
            nextRetryAt = 0L;
        } catch (Throwable ignored) {
            available = false;
            checked = false;
            nextRetryAt = now + 5000L;
        }
        return available;
    }

    public static boolean isAvailable() {
        if (checked) {
            return available;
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
        chatProvider = null;
    }

    public static String getPrefix(Player player) {
        if (player == null || !isAvailable() || getPlayerPrefixMethod == null) return "";
        try {
            Object res = getPlayerPrefixMethod.invoke(chatProvider, player);
            return res != null ? res.toString() : "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    public static String getSuffix(Player player) {
        if (player == null || !isAvailable() || getPlayerSuffixMethod == null) return "";
        try {
            Object res = getPlayerSuffixMethod.invoke(chatProvider, player);
            return res != null ? res.toString() : "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    public static String getPrimaryGroup(Player player) {
        if (player == null || !isAvailable() || getPrimaryGroupMethod == null) return "default";
        try {
            Object res = getPrimaryGroupMethod.invoke(chatProvider, player);
            return res != null ? res.toString() : "default";
        } catch (Throwable ignored) {
            return "default";
        }
    }
}
