package com.fabian.xapi.scheduler;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * X-Proyects Unified Scheduler System (canonical implementation).
 * <p>
 * Identical across every X-Proyects plugin — only the package changes.
 * Folia-aware: detects RegionizedServer and routes tasks through
 * AsyncScheduler / RegionScheduler / EntityScheduler via reflection,
 * falling back to the standard Bukkit scheduler on Spigot/Paper.
 */
public final class SchedulerUtil {

    private static boolean isFolia = false;

    private static Object asyncScheduler;
    private static Method asyncRunNowMethod;
    private static Method asyncRunDelayedMethod;
    private static Method asyncRunTimerMethod;

    private static Object regionScheduler;
    private static Method regionRunTimerMethod;
    private static Method regionRunDelayedMethod;
    private static Method regionRunMethod;

    private static Object globalRegionScheduler;
    private static Method globalRunTimerMethod;
    private static Method globalRunDelayedMethod;
    private static Method globalRunMethod;

    private static Method entityGetSchedulerMethod;
    private static Method entityRunTimerMethod;
    private static Method entityRunDelayedMethod;
    private static Method entityRunMethod;

    private static Method teleportAsyncMethod;

    static {
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            isFolia = true;

            Object server = Bukkit.getServer();

            // AsyncScheduler
            Method getAsyncSchedulerMethod = server.getClass().getMethod("getAsyncScheduler");
            asyncScheduler = getAsyncSchedulerMethod.invoke(server);
            Class<?> asyncSchedulerClass = resolveClass("io.papermc.paper.threadedregions.scheduler.AsyncScheduler", asyncScheduler.getClass());
            asyncRunNowMethod = asyncSchedulerClass.getMethod("runNow", Plugin.class, Consumer.class);
            asyncRunDelayedMethod = asyncSchedulerClass.getMethod("runDelayed", Plugin.class, Consumer.class, long.class, TimeUnit.class);
            asyncRunTimerMethod = asyncSchedulerClass.getMethod("runAtFixedRate", Plugin.class, Consumer.class, long.class, long.class, TimeUnit.class);

            // RegionScheduler
            Method getRegionSchedulerMethod = server.getClass().getMethod("getRegionScheduler");
            regionScheduler = getRegionSchedulerMethod.invoke(server);
            Class<?> regionSchedulerClass = resolveClass("io.papermc.paper.threadedregions.scheduler.RegionScheduler", regionScheduler.getClass());
            regionRunTimerMethod = regionSchedulerClass.getMethod("runAtFixedRate", Plugin.class, Location.class, Consumer.class, long.class, long.class);
            regionRunDelayedMethod = regionSchedulerClass.getMethod("runDelayed", Plugin.class, Location.class, Consumer.class, long.class);
            regionRunMethod = regionSchedulerClass.getMethod("execute", Plugin.class, Location.class, Runnable.class);

            // GlobalRegionScheduler (used when location == null on Folia)
            Method getGlobalRegionSchedulerMethod = server.getClass().getMethod("getGlobalRegionScheduler");
            globalRegionScheduler = getGlobalRegionSchedulerMethod.invoke(server);
            Class<?> globalSchedulerClass = resolveClass("io.papermc.paper.threadedregions.scheduler.GlobalRegionScheduler", globalRegionScheduler.getClass());
            globalRunTimerMethod = globalSchedulerClass.getMethod("runAtFixedRate", Plugin.class, Consumer.class, long.class, long.class);
            globalRunDelayedMethod = globalSchedulerClass.getMethod("runDelayed", Plugin.class, Consumer.class, long.class);
            globalRunMethod = globalSchedulerClass.getMethod("execute", Plugin.class, Runnable.class);

            // TeleportAsync (Paper/Folia)
            try {
                teleportAsyncMethod = Class.forName("org.bukkit.entity.Entity").getMethod("teleportAsync", Location.class);
            } catch (Exception e) {
                // Not found, will fall back to sync teleport
            }

            // EntityScheduler
            try {
                entityGetSchedulerMethod = Class.forName("org.bukkit.entity.Entity").getMethod("getScheduler");
                Class<?> entitySchedulerClass = Class.forName("io.papermc.paper.threadedregions.scheduler.EntityScheduler");
                entityRunTimerMethod = entitySchedulerClass.getMethod("runAtFixedRate", Plugin.class, Consumer.class, Runnable.class, long.class, long.class);
                entityRunDelayedMethod = entitySchedulerClass.getMethod("runDelayed", Plugin.class, Consumer.class, Runnable.class, long.class);
                entityRunMethod = entitySchedulerClass.getMethod("run", Plugin.class, Consumer.class, Runnable.class);
            } catch (Exception ignored) {
            }

        } catch (Exception ignored) {
            isFolia = false;
        }
    }

    private static Class<?> resolveClass(String interfaceName, Class<?> fallback) {
        try {
            return Class.forName(interfaceName);
        } catch (ClassNotFoundException e) {
            return fallback;
        }
    }

    private SchedulerUtil() {
        // Static utility class — no instances
    }

    /**
     * Handle to a scheduled task, cancellable regardless of platform.
     */
    public interface TaskWrapper {
        void cancel();
    }

    public static boolean isFolia() {
        return isFolia;
    }

    // ──────────────────────────────────────────────────────
    //  TELEPORT
    // ──────────────────────────────────────────────────────

    public static void teleport(Player player, Location location) {
        teleport(null, player, location, null);
    }

    public static void teleport(Plugin plugin, Player player, Location location, Runnable callback) {
        if (player == null || location == null) return;
        if (teleportAsyncMethod != null) {
            try {
                Object futureObj = teleportAsyncMethod.invoke(player, location);
                if (futureObj instanceof java.util.concurrent.CompletableFuture) {
                    java.util.concurrent.CompletableFuture<?> future = (java.util.concurrent.CompletableFuture<?>) futureObj;
                    future.thenAccept(result -> {
                        if (callback != null) {
                            if (plugin != null) {
                                runRegion(plugin, location, callback);
                            } else {
                                callback.run();
                            }
                        }
                    });
                    return;
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        player.teleport(location);
        if (callback != null) {
            callback.run();
        }
    }

    /**
     * Alias of {@link #teleport(Player, Location)}.
     */
    public static void teleportAsync(Player player, Location location) {
        teleport(player, location);
    }

    // ──────────────────────────────────────────────────────
    //  ASYNC TASKS
    // ──────────────────────────────────────────────────────

    public static void runAsync(Plugin plugin, Runnable task) {
        if (plugin == null || task == null || !plugin.isEnabled()) return;
        if (isFolia) {
            if (asyncScheduler != null && asyncRunNowMethod != null) {
                try {
                    Consumer<?> consumer = (scheduledTask) -> task.run();
                    asyncRunNowMethod.invoke(asyncScheduler, plugin, consumer);
                    return;
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
            java.util.concurrent.CompletableFuture.runAsync(task);
        } else {
            try {
                Bukkit.getScheduler().runTaskAsynchronously(plugin, task);
            } catch (org.bukkit.plugin.IllegalPluginAccessException ignored) {
            }
        }
    }

    /**
     * Alias of {@link #runAsync(Plugin, Runnable)}.
     */
    public static void runTaskAsynchronously(Plugin plugin, Runnable task) {
        runAsync(plugin, task);
    }

    /**
     * Alias of {@link #runAsync(Plugin, Runnable)}.
     */
    public static void runTaskAsync(Plugin plugin, Runnable task) {
        runAsync(plugin, task);
    }

    public static TaskWrapper runAsyncDelayed(Plugin plugin, Runnable task, long delayTicks) {
        if (plugin == null || task == null || !plugin.isEnabled()) return () -> {};
        if (isFolia) {
            try {
                long delayMillis = Math.max(1L, delayTicks * 50L);
                Consumer<?> consumer = (scheduledTask) -> task.run();
                Object scheduledTaskObj = asyncRunDelayedMethod.invoke(asyncScheduler, plugin, consumer, delayMillis, TimeUnit.MILLISECONDS);
                return createWrapper(scheduledTaskObj);
            } catch (Exception e) {
                e.printStackTrace();
            }
        } else {
            try {
                BukkitTask bukkitTask = Bukkit.getScheduler().runTaskLaterAsynchronously(plugin, task, delayTicks);
                return bukkitTask::cancel;
            } catch (org.bukkit.plugin.IllegalPluginAccessException ignored) {
            }
        }
        return () -> {};
    }

    /**
     * Alias of {@link #runAsyncDelayed(Plugin, Runnable, long)}.
     */
    public static Object runAsyncLater(Plugin plugin, Runnable task, long delayTicks) {
        TaskWrapper wrapper = runAsyncDelayed(plugin, task, delayTicks);
        return wrapper;
    }

    public static TaskWrapper runAsyncTimer(Plugin plugin, Runnable task, long delayTicks, long periodTicks) {
        if (plugin == null || task == null || !plugin.isEnabled()) return () -> {};
        if (isFolia) {
            try {
                long initialDelayMillis = Math.max(1L, delayTicks) * 50L;
                long periodMillis = Math.max(1L, periodTicks) * 50L;
                Consumer<?> consumer = (scheduledTask) -> task.run();
                Object scheduledTaskObj = asyncRunTimerMethod.invoke(asyncScheduler, plugin, consumer, initialDelayMillis, periodMillis, TimeUnit.MILLISECONDS);
                return createWrapper(scheduledTaskObj);
            } catch (Exception e) {
                e.printStackTrace();
            }
        } else {
            try {
                BukkitTask bukkitTask = Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, task, delayTicks, periodTicks);
                return bukkitTask::cancel;
            } catch (org.bukkit.plugin.IllegalPluginAccessException ignored) {
            }
        }
        return () -> {};
    }

    // ──────────────────────────────────────────────────────
    //  SYNC / REGION TASKS
    // ──────────────────────────────────────────────────────

    /**
     * Runs a task on the main thread (or the global region on Folia).
     */
    public static void runTask(Plugin plugin, Runnable runnable) {
        runRegion(plugin, null, runnable);
    }

    /**
     * Alias of {@link #runTask(Plugin, Runnable)}.
     */
    public static void runSync(Plugin plugin, Runnable runnable) {
        runTask(plugin, runnable);
    }

    /**
     * Runs a task after a delay, on the main thread (or the global region on Folia).
     *
     * @return an opaque task handle (BukkitTask or TaskWrapper) usable with {@link #cancelTask(Object)}
     */
    public static Object runTaskLater(Plugin plugin, Runnable runnable, long delayTicks) {
        TaskWrapper wrapper = runRegionDelayed(plugin, null, runnable, delayTicks);
        return wrapper;
    }

    /**
     * Alias of {@link #runTaskLater(Plugin, Runnable, long)}.
     */
    public static Object runLater(Plugin plugin, Runnable runnable, long ticks) {
        return runTaskLater(plugin, runnable, ticks);
    }

    /**
     * Runs a repeating task on the main thread (or the global region on Folia).
     *
     * @return an opaque task handle (BukkitTask or TaskWrapper) usable with {@link #cancelTask(Object)}
     */
    public static Object runTaskTimer(Plugin plugin, Runnable runnable, long delayTicks, long periodTicks) {
        TaskWrapper wrapper = runRegionTimer(plugin, null, runnable, delayTicks, periodTicks);
        return wrapper;
    }

    /**
     * Alias of {@link #runTaskTimer(Plugin, Runnable, long, long)}.
     */
    public static Object runTimer(Plugin plugin, Runnable runnable, long delay, long period) {
        return runTaskTimer(plugin, runnable, delay, period);
    }

    /**
     * Cancels a task handle returned by the run* methods of this utility.
     */
    public static void cancelTask(Object task) {
        if (task == null) return;
        if (task instanceof BukkitTask) {
            ((BukkitTask) task).cancel();
        } else if (task instanceof TaskWrapper) {
            ((TaskWrapper) task).cancel();
        } else if (task instanceof org.bukkit.scheduler.BukkitRunnable) {
            ((org.bukkit.scheduler.BukkitRunnable) task).cancel();
        } else {
            // Folia ScheduledTask via reflection
            try {
                Method cancelMethod = task.getClass().getMethod("cancel");
                cancelMethod.invoke(task);
            } catch (Exception ignored) {}
        }
    }

    // ──────────────────────────────────────────────────────
    //  REGION-BOUND TASKS (location may be null → global region)
    // ──────────────────────────────────────────────────────

    public static TaskWrapper runRegionTimer(Plugin plugin, Location location, Runnable task, long delayTicks, long periodTicks) {
        if (plugin == null || task == null || !plugin.isEnabled()) return () -> {};
        if (isFolia) {
            try {
                long initialDelay = Math.max(1L, delayTicks);
                long period = Math.max(1L, periodTicks);
                Consumer<?> consumer = (scheduledTask) -> task.run();
                Object scheduledTaskObj;
                if (location != null && location.getWorld() != null) {
                    scheduledTaskObj = regionRunTimerMethod.invoke(regionScheduler, plugin, location, consumer, initialDelay, period);
                } else {
                    scheduledTaskObj = globalRunTimerMethod.invoke(globalRegionScheduler, plugin, consumer, initialDelay, period);
                }
                return createWrapper(scheduledTaskObj);
            } catch (Exception e) {
                e.printStackTrace();
            }
        } else {
            try {
                BukkitTask bukkitTask = Bukkit.getScheduler().runTaskTimer(plugin, task, delayTicks, periodTicks);
                return bukkitTask::cancel;
            } catch (org.bukkit.plugin.IllegalPluginAccessException ignored) {
            }
        }
        return () -> {};
    }

    public static TaskWrapper runRegionDelayed(Plugin plugin, Location location, Runnable task, long delayTicks) {
        if (plugin == null || task == null || !plugin.isEnabled()) return () -> {};
        if (isFolia) {
            try {
                long safeDelay = Math.max(1L, delayTicks);
                Consumer<?> consumer = (scheduledTask) -> task.run();
                Object scheduledTaskObj;
                if (location != null && location.getWorld() != null) {
                    scheduledTaskObj = regionRunDelayedMethod.invoke(regionScheduler, plugin, location, consumer, safeDelay);
                } else {
                    scheduledTaskObj = globalRunDelayedMethod.invoke(globalRegionScheduler, plugin, consumer, safeDelay);
                }
                return createWrapper(scheduledTaskObj);
            } catch (Exception e) {
                e.printStackTrace();
            }
        } else {
            try {
                BukkitTask bukkitTask = Bukkit.getScheduler().runTaskLater(plugin, task, delayTicks);
                return bukkitTask::cancel;
            } catch (org.bukkit.plugin.IllegalPluginAccessException ignored) {
            }
        }
        return () -> {};
    }

    public static void runRegion(Plugin plugin, Location location, Runnable task) {
        if (plugin == null || task == null || !plugin.isEnabled()) return;
        if (isFolia) {
            try {
                if (location != null && location.getWorld() != null) {
                    regionRunMethod.invoke(regionScheduler, plugin, location, task);
                } else {
                    globalRunMethod.invoke(globalRegionScheduler, plugin, task);
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        } else {
            try {
                Bukkit.getScheduler().runTask(plugin, task);
            } catch (org.bukkit.plugin.IllegalPluginAccessException ignored) {
            }
        }
    }

    // ──────────────────────────────────────────────────────
    //  ENTITY-BOUND TASKS
    // ──────────────────────────────────────────────────────

    /**
     * Runs a task bound to an entity's region (Folia) or the main thread.
     */
    public static void runForPlayer(Plugin plugin, HumanEntity player, Runnable runnable) {
        runEntity(plugin, player, runnable);
    }

    /**
     * Alias of {@link #runForPlayer(Plugin, HumanEntity, Runnable)}.
     */
    public static void runAtEntity(Plugin plugin, Entity entity, Runnable runnable) {
        runEntity(plugin, entity, runnable);
    }

    /**
     * Runs a task after a delay bound to an entity's region (Folia) or the main thread.
     */
    public static void runTaskLaterForPlayer(Plugin plugin, HumanEntity player, Runnable runnable, long delayTicks) {
        runEntityDelayed(plugin, player, runnable, delayTicks);
    }

    /**
     * Alias of {@link #runTaskLaterForPlayer(Plugin, HumanEntity, Runnable, long)}.
     */
    public static Object runAtEntityLater(Plugin plugin, Entity entity, Runnable runnable, long ticks) {
        return runEntityDelayed(plugin, entity, runnable, ticks);
    }

    /**
     * Runs a repeating task bound to an entity's region (Folia) or the main thread.
     */
    public static TaskWrapper runAtEntityTimer(Plugin plugin, Entity entity, Runnable runnable, long delay, long period) {
        return runEntityTimer(plugin, entity, runnable, delay, period);
    }

    public static TaskWrapper runEntityTimer(Plugin plugin, Entity entity, Runnable task, long delayTicks, long periodTicks) {
        if (plugin == null || task == null || !plugin.isEnabled()) return () -> {};
        if (entity == null) {
            return runRegionTimer(plugin, null, task, delayTicks, periodTicks);
        }
        if (isFolia) {
            if (entityRunTimerMethod != null) {
                try {
                    Object entityScheduler = entityGetSchedulerMethod.invoke(entity);
                    long initialDelay = Math.max(1L, delayTicks);
                    long period = Math.max(1L, periodTicks);
                    Consumer<?> consumer = (scheduledTask) -> task.run();
                    Object scheduledTaskObj = entityRunTimerMethod.invoke(entityScheduler, plugin, consumer, null, initialDelay, period);
                    return createWrapper(scheduledTaskObj);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
            return () -> {};
        } else {
            try {
                BukkitTask bukkitTask = Bukkit.getScheduler().runTaskTimer(plugin, task, delayTicks, periodTicks);
                return bukkitTask::cancel;
            } catch (org.bukkit.plugin.IllegalPluginAccessException ignored) {
                return () -> {};
            }
        }
    }

    public static TaskWrapper runEntityDelayed(Plugin plugin, Entity entity, Runnable task, long delayTicks) {
        if (plugin == null || task == null || !plugin.isEnabled()) return () -> {};
        if (entity == null) {
            return runRegionDelayed(plugin, null, task, delayTicks);
        }
        if (isFolia) {
            long safeDelay = Math.max(1L, delayTicks);
            if (entityRunDelayedMethod != null) {
                try {
                    Object entityScheduler = entityGetSchedulerMethod.invoke(entity);
                    Consumer<?> consumer = (scheduledTask) -> task.run();
                    Object scheduledTaskObj = entityRunDelayedMethod.invoke(entityScheduler, plugin, consumer, null, safeDelay);
                    return createWrapper(scheduledTaskObj);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            } else {
                try {
                    Consumer<?> consumer = (scheduledTask) -> {
                        if (entity.isValid()) task.run();
                    };
                    Object scheduledTaskObj = regionRunDelayedMethod.invoke(regionScheduler, plugin, entity.getLocation(), consumer, safeDelay);
                    return createWrapper(scheduledTaskObj);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
            return () -> {};
        } else {
            try {
                BukkitTask bukkitTask = Bukkit.getScheduler().runTaskLater(plugin, task, delayTicks);
                return bukkitTask::cancel;
            } catch (org.bukkit.plugin.IllegalPluginAccessException ignored) {
                return () -> {};
            }
        }
    }

    public static void runEntity(Plugin plugin, Entity entity, Runnable task) {
        if (plugin == null || task == null || !plugin.isEnabled()) return;
        if (entity == null) {
            runRegion(plugin, null, task);
            return;
        }
        if (isFolia) {
            if (entityRunMethod != null) {
                try {
                    Object entityScheduler = entityGetSchedulerMethod.invoke(entity);
                    Consumer<?> consumer = (scheduledTask) -> task.run();
                    entityRunMethod.invoke(entityScheduler, plugin, consumer, null);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        } else {
            try {
                Bukkit.getScheduler().runTask(plugin, task);
            } catch (org.bukkit.plugin.IllegalPluginAccessException ignored) {
            }
        }
    }

    // ──────────────────────────────────────────────────────
    //  HELPERS
    // ──────────────────────────────────────────────────────

    private static TaskWrapper createWrapper(Object foliaScheduledTask) {
        if (foliaScheduledTask == null) {
            return () -> {};
        }
        return () -> {
            try {
                Method cancelMethod = foliaScheduledTask.getClass().getMethod("cancel");
                cancelMethod.invoke(foliaScheduledTask);
            } catch (Exception ignored) {}
        };
    }
}

