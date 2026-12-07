package com.fabian.xapi.utils;

import org.bukkit.command.CommandSender;
import org.bukkit.permissions.PermissionAttachmentInfo;

/**
 * Shared permission helper utilities for X-Projects plugins.
 */
public final class PermissionUtil {

    private PermissionUtil() {
    }

    public static boolean has(CommandSender sender, String permission) {
        if (sender == null) return false;
        if (permission == null || permission.isEmpty() || permission.equalsIgnoreCase("none")) {
            return true;
        }
        return sender.hasPermission(permission);
    }

    public static boolean check(CommandSender sender, String permission, String noPermissionMessage) {
        if (has(sender, permission)) {
            return true;
        }
        if (noPermissionMessage != null && !noPermissionMessage.isEmpty()) {
            CommandUtil.send(sender, noPermissionMessage);
        }
        return false;
    }

    /**
     * Finds the smallest integer suffix among active permissions starting with {@code prefix}
     * (useful for cooldowns like {@code xchat.spam.delay.<seconds>}).
     */
    public static int getMinIntSuffix(CommandSender sender, String prefix, int defaultValue) {
        if (sender == null || prefix == null) return defaultValue;
        int best = Integer.MAX_VALUE;
        boolean found = false;
        for (PermissionAttachmentInfo info : sender.getEffectivePermissions()) {
            if (!info.getValue()) continue;
            String perm = info.getPermission().toLowerCase();
            if (perm.startsWith(prefix.toLowerCase())) {
                try {
                    int val = Integer.parseInt(perm.substring(prefix.length()));
                    if (val < best) {
                        best = val;
                        found = true;
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return found ? best : defaultValue;
    }

    /**
     * Finds the largest integer suffix among active permissions starting with {@code prefix}
     * (useful for limits like {@code xsetwarps.limit.<amount>}).
     */
    public static int getMaxIntSuffix(CommandSender sender, String prefix, int defaultValue) {
        if (sender == null || prefix == null) return defaultValue;
        int best = Integer.MIN_VALUE;
        boolean found = false;
        for (PermissionAttachmentInfo info : sender.getEffectivePermissions()) {
            if (!info.getValue()) continue;
            String perm = info.getPermission().toLowerCase();
            if (perm.startsWith(prefix.toLowerCase())) {
                try {
                    int val = Integer.parseInt(perm.substring(prefix.length()));
                    if (val > best) {
                        best = val;
                        found = true;
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return found ? best : defaultValue;
    }
}
