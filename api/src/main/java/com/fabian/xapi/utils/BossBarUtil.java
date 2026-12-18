package com.fabian.xapi.utils;

import com.fabian.xapi.XAPI;
import com.fabian.xapi.colors.TextUtil;
import com.fabian.xapi.scheduler.SchedulerUtil;
import org.bukkit.Bukkit;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Multi-version BossBar helper compatible with MC 1.8.8–26.3+ and Folia.
 * Uses {@link BossBar} on 1.9+ and gracefully falls back to ActionBar on 1.8.8.
 */
public final class BossBarUtil {

    private static final boolean HAS_BOSS_BAR;
    private static final Map<UUID, SchedulerUtil.TaskWrapper> TIMED_TASKS = new ConcurrentHashMap<>();
    private static volatile Plugin registeredHost;

    static {
        boolean supported = false;
        try {
            Class.forName("org.bukkit.boss.BossBar");
            Class.forName("org.bukkit.boss.BarColor");
            Class.forName("org.bukkit.boss.BarStyle");
            supported = true;
        } catch (Throwable ignored) {
        }
        HAS_BOSS_BAR = supported;
    }

    private BossBarUtil() {
    }

    public static synchronized void register(Plugin plugin) {
        if (plugin == null || !plugin.isEnabled()) return;
        if (registeredHost != null && registeredHost.isEnabled()) {
            return;
        }
        plugin.getServer().getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void onPlayerQuit(PlayerQuitEvent event) {
                hide(event.getPlayer());
            }
        }, plugin);
        registeredHost = plugin;
    }

    private static void ensureQuitListenerRegistered(Plugin candidate) {
        if (registeredHost != null && registeredHost.isEnabled()) {
            return;
        }
        Plugin target = (candidate != null && candidate.isEnabled())
                ? candidate
                : (XAPI.isInitialized() ? XAPI.getHostPlugin() : null);
        if (target != null && target.isEnabled()) {
            register(target);
        }
    }

    public static boolean isSupported() {
        return HAS_BOSS_BAR;
    }

    public static void show(Player player, String title) {
        show(player, title, 1.0, "BLUE", "SOLID");
    }

    public static void show(Player player, String title, double progress, String color, String style) {
        if (player == null || !player.isOnline()) return;
        ensureQuitListenerRegistered(null);
        String processed = TextUtil.applyPapi(player, title != null ? title : "");

        if (!HAS_BOSS_BAR) {
            TextUtil.sendActionBar(player, processed);
            return;
        }
        ModernBossBarSupport.show(player, TextUtil.translateColors(processed), clampProgress(progress), color, style);
    }

    /**
     * Displays (or updates) a player's BossBar and automatically hides it after {@code durationTicks}.
     */
    public static void showTimed(Plugin plugin, Player player, String title, long durationTicks,
                                 String color, String style) {
        if (player == null || !player.isOnline()) return;
        ensureQuitListenerRegistered(plugin);
        show(player, title, 1.0, color, style);

        UUID uuid = player.getUniqueId();
        SchedulerUtil.TaskWrapper prev = TIMED_TASKS.remove(uuid);
        if (prev != null) {
            prev.cancel();
        }
        if (plugin != null && plugin.isEnabled() && durationTicks > 0L) {
            final SchedulerUtil.TaskWrapper[] holder = new SchedulerUtil.TaskWrapper[1];
            SchedulerUtil.TaskWrapper task = SchedulerUtil.runEntityDelayed(plugin, player, () -> {
                SchedulerUtil.TaskWrapper self = holder[0];
                if (self != null && TIMED_TASKS.remove(uuid, self)) {
                    hide(player);
                }
            }, durationTicks);
            holder[0] = task;
            SchedulerUtil.TaskWrapper replaced = TIMED_TASKS.put(uuid, task);
            if (replaced != null && replaced != task) {
                replaced.cancel();
            }
        }
    }

    public static void updateProgress(Player player, double progress) {
        if (player == null || !HAS_BOSS_BAR) return;
        ModernBossBarSupport.updateProgress(player, clampProgress(progress));
    }

    public static void hide(Player player) {
        if (player == null) return;
        SchedulerUtil.TaskWrapper prev = TIMED_TASKS.remove(player.getUniqueId());
        if (prev != null) {
            prev.cancel();
        }
        if (HAS_BOSS_BAR) {
            ModernBossBarSupport.hide(player);
        }
    }

    public static void hideAll() {
        for (SchedulerUtil.TaskWrapper task : TIMED_TASKS.values()) {
            task.cancel();
        }
        TIMED_TASKS.clear();
        if (HAS_BOSS_BAR) {
            ModernBossBarSupport.hideAll();
        }
    }

    private static double clampProgress(double progress) {
        if (Double.isNaN(progress)) return 1.0;
        return Math.max(0.0, Math.min(1.0, progress));
    }

    private static final class ModernBossBarSupport {
        private static final Map<UUID, BossBar> ACTIVE_BARS = new ConcurrentHashMap<>();

        private static void show(Player player, String coloredTitle, double progress, String colorName, String styleName) {
            BarColor color = parseColor(colorName);
            BarStyle style = parseStyle(styleName);

            BossBar bar = ACTIVE_BARS.computeIfAbsent(player.getUniqueId(),
                    id -> Bukkit.createBossBar(coloredTitle, color, style));

            bar.setTitle(coloredTitle);
            bar.setColor(color);
            bar.setStyle(style);
            bar.setProgress(progress);
            if (!bar.getPlayers().contains(player)) {
                bar.addPlayer(player);
            }
            bar.setVisible(true);
        }

        private static void updateProgress(Player player, double progress) {
            BossBar bar = ACTIVE_BARS.get(player.getUniqueId());
            if (bar != null) {
                bar.setProgress(progress);
            }
        }

        private static void hide(Player player) {
            BossBar bar = ACTIVE_BARS.remove(player.getUniqueId());
            if (bar != null) {
                try {
                    bar.removePlayer(player);
                    bar.setVisible(false);
                } catch (Throwable ignored) {
                }
            }
        }

        private static void hideAll() {
            for (BossBar bar : ACTIVE_BARS.values()) {
                try {
                    bar.removeAll();
                    bar.setVisible(false);
                } catch (Throwable ignored) {
                }
            }
            ACTIVE_BARS.clear();
        }

        private static BarColor parseColor(String name) {
            if (name != null && !name.trim().isEmpty()) {
                try {
                    return BarColor.valueOf(name.trim().toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException ignored) {
                }
            }
            return BarColor.BLUE;
        }

        private static BarStyle parseStyle(String name) {
            if (name != null && !name.trim().isEmpty()) {
                try {
                    return BarStyle.valueOf(name.trim().toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException ignored) {
                }
            }
            return BarStyle.SOLID;
        }
    }
}
