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
        try {
            Plugin vault = Bukkit.getPluginManager().getPlugin("Vault");
            if (vault == null || !vault.isEnabled()) {
                available = false;
                checked = false;
                return false;
            }

            Class<?> chatClass = Class.forName("net.milkbowl.vault.chat.Chat");
            RegisteredServiceProvider<?> rsp = Bukkit.getServicesManager().getRegistration(chatClass);
            if (rsp == null || rsp.getProvider() == null) {
                available = false;
                checked = false;
                return false;
            }

            chatProvider = rsp.getProvider();
            getPlayerPrefixMethod = chatClass.getMethod("getPlayerPrefix", Player.class);
            getPlayerSuffixMethod = chatClass.getMethod("getPlayerSuffix", Player.class);
            getPrimaryGroupMethod = chatClass.getMethod("getPrimaryGroup", Player.class);

            available = true;
            checked = true;
        } catch (Throwable ignored) {
            available = false;
            checked = false;
        }
        return available;
    }

    public static boolean isAvailable() {
        if (!checked) {
            return checkAvailable();
        }
        return available;
    }

    public static synchronized void reset() {
        checked = false;
        available = false;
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
