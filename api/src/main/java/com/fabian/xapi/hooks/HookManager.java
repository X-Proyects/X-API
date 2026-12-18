package com.fabian.xapi.hooks;

import com.fabian.xapi.colors.TextUtil;
import com.fabian.xapi.utils.EconomyUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.plugin.Plugin;

/**
 * Unified integration facade for X-Projects plugins.
 * Provides frictionless access to LuckPerms, Vault (Economy &amp; Chat),
 * DiscordSRV, PlaceholderAPI, and MiniPlaceholders.
 */
public final class HookManager {

    private static volatile boolean miniPlaceholdersChecked = false;
    private static volatile boolean miniPlaceholdersAvailable = false;
    private static volatile long miniPlaceholdersNextRetryAt = 0L;

    private HookManager() {
    }

    public static boolean isLuckPermsAvailable() {
        return LuckPermsHook.isAvailable();
    }

    public static boolean isVaultChatAvailable() {
        return VaultChatHook.isAvailable();
    }

    public static boolean isVaultEconomyAvailable() {
        return EconomyUtil.isAvailable();
    }

    public static boolean isDiscordSRVAvailable() {
        return DiscordSRVHook.isAvailable();
    }

    public static boolean isPlaceholderAPIAvailable() {
        return TextUtil.isPapiAvailable();
    }

    public static boolean isMiniPlaceholdersAvailable() {
        if (miniPlaceholdersChecked) {
            return miniPlaceholdersAvailable;
        }
        long now = System.currentTimeMillis();
        if (now < miniPlaceholdersNextRetryAt) {
            return false;
        }
        synchronized (HookManager.class) {
            if (miniPlaceholdersChecked) {
                return miniPlaceholdersAvailable;
            }
            now = System.currentTimeMillis();
            if (now < miniPlaceholdersNextRetryAt) {
                return false;
            }
            try {
                Plugin plugin = Bukkit.getPluginManager().getPlugin("MiniPlaceholders");
                if (plugin == null) {
                    miniPlaceholdersAvailable = false;
                    miniPlaceholdersChecked = true;
                } else if (!plugin.isEnabled()) {
                    miniPlaceholdersAvailable = false;
                    miniPlaceholdersChecked = false;
                    miniPlaceholdersNextRetryAt = now + 1000L;
                } else if (Class.forName("io.github.miniplaceholders.api.MiniPlaceholders") != null) {
                    miniPlaceholdersAvailable = true;
                    miniPlaceholdersChecked = true;
                    miniPlaceholdersNextRetryAt = 0L;
                } else {
                    miniPlaceholdersAvailable = false;
                    miniPlaceholdersChecked = true;
                }
            } catch (Throwable ignored) {
                miniPlaceholdersAvailable = false;
                miniPlaceholdersChecked = true;
            }
        }
        return miniPlaceholdersAvailable;
    }

    /**
     * Resolves the player's prefix, prioritizing LuckPerms and falling back to Vault Chat.
     */
    public static String getPrefix(Player player) {
        if (player == null) return "";
        if (isLuckPermsAvailable()) {
            String lp = LuckPermsHook.getPrefix(player);
            if (lp != null && !lp.isEmpty()) {
                return lp;
            }
        }
        if (isVaultChatAvailable()) {
            String vc = VaultChatHook.getPrefix(player);
            if (vc != null && !vc.isEmpty()) {
                return vc;
            }
        }
        return "";
    }

    /**
     * Resolves the player's suffix, prioritizing LuckPerms and falling back to Vault Chat.
     */
    public static String getSuffix(Player player) {
        if (player == null) return "";
        if (isLuckPermsAvailable()) {
            String lp = LuckPermsHook.getSuffix(player);
            if (lp != null && !lp.isEmpty()) {
                return lp;
            }
        }
        if (isVaultChatAvailable()) {
            String vc = VaultChatHook.getSuffix(player);
            if (vc != null && !vc.isEmpty()) {
                return vc;
            }
        }
        return "";
    }

    /**
     * Resolves the player's primary group name, prioritizing LuckPerms and falling back to Vault Chat.
     */
    public static String getPrimaryGroup(Player player) {
        if (player == null) return "default";
        if (isLuckPermsAvailable()) {
            String group = LuckPermsHook.getPrimaryGroup(player);
            if (group != null && !group.isEmpty()) {
                return group;
            }
        }
        if (isVaultChatAvailable()) {
            String group = VaultChatHook.getPrimaryGroup(player);
            if (group != null && !group.isEmpty()) {
                return group;
            }
        }
        return "default";
    }

    /**
     * Resolves the player's primary group weight from LuckPerms. Returns 0 if not present.
     */
    public static int getGroupWeight(Player player) {
        if (player == null || !isLuckPermsAvailable()) return 0;
        return LuckPermsHook.getPlayerWeight(player);
    }

    /**
     * Resolves the weight of a group from LuckPerms. Returns 0 if not present.
     */
    public static int getGroupWeight(String groupName) {
        if (groupName == null || !isLuckPermsAvailable()) return 0;
        return LuckPermsHook.getGroupWeight(groupName);
    }

    /**
     * Forwards a player chat message through DiscordSRV's {@code processChatMessage} pipeline
     * on the {@code "global"} channel, preserving webhooks, avatars, and chat formats.
     */
    public static boolean sendDiscordChat(Player player, String message) {
        return DiscordSRVHook.processChatMessage(player, message);
    }

    /**
     * Forwards a player chat message through DiscordSRV's {@code processChatMessage} pipeline
     * for a specific DiscordSRV channel and Bukkit event.
     */
    public static boolean sendDiscordChat(Player player, String message, String channel, Event event) {
        return DiscordSRVHook.processChatMessage(player, message, channel, event);
    }

    /**
     * Forwards a player chat message through DiscordSRV's {@code processChatMessage} pipeline.
     */
    public static boolean sendDiscordChat(Player player, String message, String channel, boolean cancelled, Event event) {
        return DiscordSRVHook.processChatMessage(player, message, channel, cancelled, event);
    }

    /**
     * Sends a message to DiscordSRV's main text channel.
     */
    public static boolean sendDiscordMessage(String message) {
        return DiscordSRVHook.sendMessage(message);
    }

    /**
     * Sends a message to a specific DiscordSRV channel name.
     */
    public static boolean sendDiscordMessage(String channelName, String message) {
        return DiscordSRVHook.sendMessage(channelName, message);
    }

    /**
     * Sends an alert notification to DiscordSRV (targeting "alerts" channel or fallback to main).
     */
    public static boolean sendDiscordAlert(String title, String message) {
        return DiscordSRVHook.sendAlert(title, message);
    }

    /**
     * Resets all cached hook lookups (useful during plugin/server reloads).
     */
    public static synchronized void refreshAll() {
        LuckPermsHook.reset();
        VaultChatHook.reset();
        EconomyUtil.refresh();
        DiscordSRVHook.reset();
        miniPlaceholdersChecked = false;
        miniPlaceholdersAvailable = false;
        miniPlaceholdersNextRetryAt = 0L;
    }
}
