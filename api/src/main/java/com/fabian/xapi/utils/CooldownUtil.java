package com.fabian.xapi.utils;

import org.bukkit.entity.Player;

import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe per-player cooldown tracker supporting independent manager instances
 * as well as a shared global instance, bypass permissions, and human-readable duration formatting.
 */
public final class CooldownUtil {

    private static final CooldownUtil GLOBAL = new CooldownUtil();

    private final Map<String, Map<UUID, Long>> cooldowns = new ConcurrentHashMap<>();

    public CooldownUtil() {
    }

    /**
     * Creates an isolated {@link CooldownUtil} instance for a specific plugin or subsystem.
     */
    public static CooldownUtil create() {
        return new CooldownUtil();
    }

    public static CooldownUtil global() {
        return GLOBAL;
    }

    // -------------------------------------------------------------------------
    // Instance API
    // -------------------------------------------------------------------------

    public void set(UUID uuid, String key, long durationMillis) {
        if (uuid == null || key == null) return;
        String norm = normalizeKey(key);
        if (durationMillis <= 0L) {
            clear(uuid, norm);
            return;
        }
        Map<UUID, Long> map = cooldowns.computeIfAbsent(norm, k -> new ConcurrentHashMap<>());
        map.put(uuid, System.currentTimeMillis() + durationMillis);
    }

    public void setSeconds(UUID uuid, String key, double seconds) {
        set(uuid, key, Math.round(seconds * 1000.0));
    }

    public boolean isOnCooldown(UUID uuid, String key) {
        return getRemainingMillis(uuid, key) > 0L;
    }

    public boolean isOnCooldown(Player player, String key, String bypassPermission) {
        if (player == null) return false;
        if (bypassPermission != null && !bypassPermission.isEmpty() && PermissionUtil.has(player, bypassPermission)) {
            return false;
        }
        return isOnCooldown(player.getUniqueId(), key);
    }

    public long getRemainingMillis(UUID uuid, String key) {
        if (uuid == null || key == null) return 0L;
        String norm = normalizeKey(key);
        Map<UUID, Long> map = cooldowns.get(norm);
        if (map == null) return 0L;

        Long expiry = map.get(uuid);
        if (expiry == null) return 0L;

        long remaining = expiry - System.currentTimeMillis();
        if (remaining <= 0L) {
            map.remove(uuid, expiry);
            return 0L;
        }
        return remaining;
    }

    public long getRemainingSeconds(UUID uuid, String key) {
        long millis = getRemainingMillis(uuid, key);
        if (millis <= 0L) return 0L;
        return (millis + 999L) / 1000L;
    }

    public String getRemainingFormatted(UUID uuid, String key) {
        return formatDuration(getRemainingMillis(uuid, key));
    }

    public void clear(UUID uuid, String key) {
        if (uuid == null || key == null) return;
        Map<UUID, Long> map = cooldowns.get(normalizeKey(key));
        if (map != null) {
            map.remove(uuid);
        }
    }

    public void clearAll(UUID uuid) {
        if (uuid == null) return;
        for (Map<UUID, Long> map : cooldowns.values()) {
            map.remove(uuid);
        }
    }

    public void clearKey(String key) {
        if (key == null) return;
        cooldowns.remove(normalizeKey(key));
    }

    public void clearAll() {
        cooldowns.clear();
    }

    /**
     * Purges expired entries across all keys and returns how many entries were removed.
     */
    public int cleanupExpired() {
        long now = System.currentTimeMillis();
        int removed = 0;
        Iterator<Map.Entry<String, Map<UUID, Long>>> keyIt = cooldowns.entrySet().iterator();
        while (keyIt.hasNext()) {
            Map<UUID, Long> map = keyIt.next().getValue();
            Iterator<Map.Entry<UUID, Long>> entryIt = map.entrySet().iterator();
            while (entryIt.hasNext()) {
                if (entryIt.next().getValue() <= now) {
                    entryIt.remove();
                    removed++;
                }
            }
            if (map.isEmpty()) {
                keyIt.remove();
            }
        }
        return removed;
    }

    // -------------------------------------------------------------------------
    // Formatting & Static Global Shortcuts
    // -------------------------------------------------------------------------

    /**
     * Formats milliseconds into a compact human-readable duration (e.g. {@code "1h 15m"}, {@code "42s"}, {@code "1.5s"}).
     */
    public static String formatDuration(long millis) {
        if (millis <= 0L) {
            return "0s";
        }
        if (millis < 1000L) {
            return String.format(Locale.ROOT, "%.1fs", millis / 1000.0);
        }
        long totalSeconds = (millis + 999L) / 1000L;
        long days = totalSeconds / 86400L;
        long hours = (totalSeconds % 86400L) / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        long seconds = totalSeconds % 60L;

        StringBuilder sb = new StringBuilder();
        if (days > 0) sb.append(days).append("d ");
        if (hours > 0) sb.append(hours).append("h ");
        if (minutes > 0) sb.append(minutes).append("m ");
        if (seconds > 0 || sb.length() == 0) sb.append(seconds).append("s");
        return sb.toString().trim();
    }

    public static void setCooldown(UUID uuid, String key, long durationMillis) {
        GLOBAL.set(uuid, key, durationMillis);
    }

    public static boolean hasCooldown(UUID uuid, String key) {
        return GLOBAL.isOnCooldown(uuid, key);
    }

    public static long getCooldownMillis(UUID uuid, String key) {
        return GLOBAL.getRemainingMillis(uuid, key);
    }

    private static String normalizeKey(String key) {
        return key.trim().toLowerCase(Locale.ROOT);
    }
}
