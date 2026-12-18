package com.fabian.xapi.hooks;

import com.fabian.xapi.colors.TextUtil;
import com.fabian.xapi.utils.EconomyUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Unified integration facade for X-Projects plugins.
 * Provides frictionless access to LuckPerms, Vault (Economy &amp; Chat),
 * DiscordSRV, PlaceholderAPI, and MiniPlaceholders.
 */
public final class HookManager {

    private static volatile boolean miniPlaceholdersChecked = false;
    private static volatile boolean miniPlaceholdersAvailable = false;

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
        if (!miniPlaceholdersChecked) {
            synchronized (HookManager.class) {
                if (!miniPlaceholdersChecked) {
                    try {
                        miniPlaceholdersAvailable = Bukkit.getPluginManager().getPlugin("MiniPlaceholders") != null
                                && Class.forName("io.github.miniplaceholders.api.MiniPlaceholders") != null;
                    } catch (Throwable ignored) {
                        miniPlaceholdersAvailable = false;
                    } finally {
                        miniPlaceholdersChecked = true;
                    }
                }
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
    }
}
