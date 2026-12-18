package com.fabian.xapi.hooks;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * High-performance reflection-based bridge for LuckPerms (v5.x).
 * Extracts prefix, suffix, primary group, group weights, and node metadata
 * without requiring LuckPerms in compile dependencies.
 */
public final class LuckPermsHook {

    private static volatile boolean checked = false;
    private static volatile boolean available = false;
    private static volatile long nextRetryAt = 0L;

    private static Object luckPermsInstance;
    private static Object userManager;
    private static Object groupManager;

    private static Method getUserMethod;
    private static Method getCachedDataMethod;
    private static Method getMetaDataMethod;
    private static Method getPrefixMethod;
    private static Method getSuffixMethod;
    private static Method getPrimaryGroupMethod;
    private static Method getGroupMethod;
    private static Method getWeightMethod;

    private LuckPermsHook() {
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
            Plugin lpPlugin = Bukkit.getPluginManager().getPlugin("LuckPerms");
            if (lpPlugin == null) {
                available = false;
                checked = true;
                return false;
            }
            if (!lpPlugin.isEnabled()) {
                available = false;
                checked = false;
                nextRetryAt = now + 1000L;
                return false;
            }

            Class<?> providerClass = Class.forName("net.luckperms.api.LuckPermsProvider");
            Method getMethod = providerClass.getMethod("get");
            luckPermsInstance = getMethod.invoke(null);
            if (luckPermsInstance == null) {
                available = false;
                checked = false;
                nextRetryAt = now + 1000L;
                return false;
            }

            Class<?> lpClass = luckPermsInstance.getClass();
            Method getUserManagerMethod = lpClass.getMethod("getUserManager");
            userManager = getUserManagerMethod.invoke(luckPermsInstance);

            Method getGroupManagerMethod = lpClass.getMethod("getGroupManager");
            groupManager = getGroupManagerMethod.invoke(luckPermsInstance);

            Class<?> userManagerClass = userManager.getClass();
            getUserMethod = userManagerClass.getMethod("getUser", UUID.class);

            Class<?> userClass = Class.forName("net.luckperms.api.model.user.User");
            getCachedDataMethod = userClass.getMethod("getCachedData");
            getPrimaryGroupMethod = userClass.getMethod("getPrimaryGroup");

            Class<?> cachedDataClass = Class.forName("net.luckperms.api.cacheddata.CachedDataManager");
            getMetaDataMethod = cachedDataClass.getMethod("getMetaData");

            Class<?> metaDataClass = Class.forName("net.luckperms.api.cacheddata.CachedMetaData");
            getPrefixMethod = metaDataClass.getMethod("getPrefix");
            getSuffixMethod = metaDataClass.getMethod("getSuffix");

            Class<?> groupManagerClass = groupManager.getClass();
            getGroupMethod = groupManagerClass.getMethod("getGroup", String.class);

            Class<?> groupClass = Class.forName("net.luckperms.api.model.group.Group");
            getWeightMethod = groupClass.getMethod("getWeight");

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
        luckPermsInstance = null;
        userManager = null;
        groupManager = null;
    }

    public static String getPrefix(Player player) {
        if (player == null || !isAvailable()) return "";
        try {
            Object user = getUser(player.getUniqueId());
            if (user == null) return "";
            Object cachedData = getCachedDataMethod.invoke(user);
            if (cachedData == null) return "";
            Object metaData = getMetaDataMethod.invoke(cachedData);
            if (metaData == null) return "";
            Object prefix = getPrefixMethod.invoke(metaData);
            return prefix != null ? prefix.toString() : "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    public static String getSuffix(Player player) {
        if (player == null || !isAvailable()) return "";
        try {
            Object user = getUser(player.getUniqueId());
            if (user == null) return "";
            Object cachedData = getCachedDataMethod.invoke(user);
            if (cachedData == null) return "";
            Object metaData = getMetaDataMethod.invoke(cachedData);
            if (metaData == null) return "";
            Object suffix = getSuffixMethod.invoke(metaData);
            return suffix != null ? suffix.toString() : "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    public static String getPrimaryGroup(Player player) {
        if (player == null || !isAvailable()) return "default";
        try {
            Object user = getUser(player.getUniqueId());
            if (user == null) return "default";
            Object group = getPrimaryGroupMethod.invoke(user);
            return group != null ? group.toString() : "default";
        } catch (Throwable ignored) {
            return "default";
        }
    }

    public static int getGroupWeight(String groupName) {
        if (groupName == null || groupName.isEmpty() || !isAvailable() || groupManager == null) {
            return 0;
        }
        try {
            Object group = getGroupMethod.invoke(groupManager, groupName);
            if (group == null) return 0;
            Object weight = getWeightMethod.invoke(group);
            if (weight instanceof java.util.OptionalInt) {
                java.util.OptionalInt opt = (java.util.OptionalInt) weight;
                return opt.isPresent() ? opt.getAsInt() : 0;
            }
            if (weight instanceof Number) {
                return ((Number) weight).intValue();
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    public static int getPlayerWeight(Player player) {
        if (player == null || !isAvailable()) return 0;
        String group = getPrimaryGroup(player);
        return getGroupWeight(group);
    }

    private static Object getUser(UUID uuid) {
        if (userManager == null || uuid == null) return null;
        try {
            return getUserMethod.invoke(userManager, uuid);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
