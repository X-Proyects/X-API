package com.fabian.xapi.input;

import com.fabian.xapi.colors.TextUtil;
import com.fabian.xapi.scheduler.SchedulerUtil;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Manages asynchronous chat input prompts for players, automatically handling
 * cancellation keywords, optional input validation with retry, {@link PlayerQuitEvent} cleanup,
 * and dispatching callbacks back onto the player's region/main thread via {@link SchedulerUtil}.
 */
public class ChatInputManager implements Listener {

    private final Plugin plugin;
    private final Map<UUID, PendingInput> pendingInputs = new ConcurrentHashMap<>();

    public ChatInputManager(Plugin plugin) {
        this.plugin = plugin;
        if (plugin != null && plugin.isEnabled()) {
            plugin.getServer().getPluginManager().registerEvents(this, plugin);
        }
    }

    public void prompt(Player player, String promptMessage, Consumer<String> onInput) {
        prompt(player, promptMessage, "cancel", 0L, null, null, onInput, null, null);
    }

    public void prompt(Player player, String promptMessage, Consumer<String> onInput, Runnable onCancel) {
        prompt(player, promptMessage, "cancel", 0L, null, null, onInput, onCancel, null);
    }

    public void prompt(Player player, String promptMessage, long timeoutTicks,
                       Consumer<String> onInput, Runnable onCancelOrTimeout) {
        prompt(player, promptMessage, "cancel", timeoutTicks, null, null, onInput, onCancelOrTimeout, onCancelOrTimeout);
    }

    public void prompt(Player player, String promptMessage, String cancelKeyword,
                       Consumer<String> onInput, Runnable onCancel) {
        prompt(player, promptMessage, cancelKeyword, 0L, null, null, onInput, onCancel, null);
    }

    public void prompt(Player player, String promptMessage, String cancelKeyword, long timeoutTicks,
                       Consumer<String> onInput, Runnable onCancel, Runnable onTimeout) {
        prompt(player, promptMessage, cancelKeyword, timeoutTicks, null, null, onInput, onCancel, onTimeout);
    }

    public void prompt(Player player,
                       String promptMessage,
                       String cancelKeyword,
                       long timeoutTicks,
                       Predicate<String> validator,
                       String invalidMessage,
                       Consumer<String> onInput,
                       Runnable onCancel,
                       Runnable onTimeout) {
        if (player == null || !player.isOnline() || onInput == null) return;

        String keyword = (cancelKeyword != null && !cancelKeyword.isEmpty()) ? cancelKeyword : "cancel";
        UUID uuid = player.getUniqueId();
        long deadlineMillis = timeoutTicks > 0L ? System.currentTimeMillis() + (timeoutTicks * 50L) : 0L;
        PendingInput pending = new PendingInput(keyword, deadlineMillis, validator, invalidMessage, onInput, onCancel, onTimeout);
        PendingInput previous = pendingInputs.put(uuid, pending);
        if (previous != null) {
            previous.cancelTimeout();
        }

        if (timeoutTicks > 0L) {
            scheduleTimeout(player, uuid, pending, timeoutTicks);
        }

        if (promptMessage != null && !promptMessage.isEmpty()) {
            TextUtil.sendMessage(player, promptMessage);
        }
    }

    private void scheduleTimeout(Player player, UUID uuid, PendingInput pending, long ticks) {
        if (ticks <= 0L || plugin == null || !plugin.isEnabled()) return;
        SchedulerUtil.TaskWrapper task = SchedulerUtil.runEntityDelayed(plugin, player, () -> {
            if (pendingInputs.remove(uuid, pending)) {
                if (player.isOnline() && pending.onTimeout != null) {
                    pending.onTimeout.run();
                }
            }
        }, ticks);
        pending.timeoutTask = task;
        if (pendingInputs.get(uuid) != pending) {
            task.cancel();
        }
    }

    public boolean isWaiting(Player player) {
        return player != null && pendingInputs.containsKey(player.getUniqueId());
    }

    public void cancel(Player player) {
        if (player != null) {
            PendingInput removed = pendingInputs.remove(player.getUniqueId());
            if (removed != null) {
                removed.cancelTimeout();
            }
        }
    }

    public void clearAll() {
        for (PendingInput pending : pendingInputs.values()) {
            pending.cancelTimeout();
        }
        pendingInputs.clear();
    }

    public void unregister() {
        HandlerList.unregisterAll(this);
        clearAll();
    }

    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onPlayerChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        PendingInput pending = pendingInputs.remove(uuid);
        if (pending == null) {
            return;
        }
        pending.cancelTimeout();

        event.setCancelled(true);
        String message = event.getMessage();

        SchedulerUtil.runEntity(plugin, player, () -> {
            if (!player.isOnline()) return;
            if (message != null && message.trim().equalsIgnoreCase(pending.cancelKeyword)) {
                if (pending.onCancel != null) {
                    pending.onCancel.run();
                }
                return;
            }
            if (pending.validator != null && !pending.validator.test(message)) {
                if (pending.invalidMessage != null && !pending.invalidMessage.isEmpty()) {
                    TextUtil.sendMessage(player, pending.invalidMessage);
                }
                if (pending.deadlineMillis > 0L) {
                    long remainingMillis = pending.deadlineMillis - System.currentTimeMillis();
                    if (remainingMillis <= 0L) {
                        if (pending.onTimeout != null) {
                            pending.onTimeout.run();
                        }
                        return;
                    }
                    if (pendingInputs.putIfAbsent(uuid, pending) == null) {
                        scheduleTimeout(player, uuid, pending, Math.max(1L, remainingMillis / 50L));
                    }
                } else {
                    pendingInputs.putIfAbsent(uuid, pending);
                }
                return;
            }
            pending.onInput.accept(message);
        });
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        PendingInput removed = pendingInputs.remove(event.getPlayer().getUniqueId());
        if (removed != null) {
            removed.cancelTimeout();
        }
    }

    private static final class PendingInput {
        private final String cancelKeyword;
        private final long deadlineMillis;
        private final Predicate<String> validator;
        private final String invalidMessage;
        private final Consumer<String> onInput;
        private final Runnable onCancel;
        private final Runnable onTimeout;
        private volatile SchedulerUtil.TaskWrapper timeoutTask;

        private PendingInput(String cancelKeyword,
                             long deadlineMillis,
                             Predicate<String> validator,
                             String invalidMessage,
                             Consumer<String> onInput,
                             Runnable onCancel,
                             Runnable onTimeout) {
            this.cancelKeyword = cancelKeyword;
            this.deadlineMillis = deadlineMillis;
            this.validator = validator;
            this.invalidMessage = invalidMessage;
            this.onInput = onInput;
            this.onCancel = onCancel;
            this.onTimeout = onTimeout;
        }

        private void cancelTimeout() {
            SchedulerUtil.TaskWrapper task = this.timeoutTask;
            if (task != null) {
                this.timeoutTask = null;
                task.cancel();
            }
        }
    }
}
