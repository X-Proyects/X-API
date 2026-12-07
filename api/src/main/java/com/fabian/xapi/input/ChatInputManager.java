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

/**
 * Manages asynchronous chat input prompts for players, automatically handling
 * cancellation keywords, {@link PlayerQuitEvent} cleanup, and dispatching callbacks
 * back onto the player's region/main thread via {@link SchedulerUtil}.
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
        prompt(player, promptMessage, "cancel", onInput, null);
    }

    public void prompt(Player player, String promptMessage, Consumer<String> onInput, Runnable onCancel) {
        prompt(player, promptMessage, "cancel", onInput, onCancel);
    }

    public void prompt(Player player, String promptMessage, String cancelKeyword,
                       Consumer<String> onInput, Runnable onCancel) {
        if (player == null || !player.isOnline() || onInput == null) return;

        String keyword = (cancelKeyword != null && !cancelKeyword.isEmpty()) ? cancelKeyword : "cancel";
        pendingInputs.put(player.getUniqueId(), new PendingInput(keyword, onInput, onCancel));

        if (promptMessage != null && !promptMessage.isEmpty()) {
            TextUtil.sendMessage(player, promptMessage);
        }
    }

    public boolean isWaiting(Player player) {
        return player != null && pendingInputs.containsKey(player.getUniqueId());
    }

    public void cancel(Player player) {
        if (player != null) {
            pendingInputs.remove(player.getUniqueId());
        }
    }

    public void clearAll() {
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
        PendingInput pending = pendingInputs.remove(player.getUniqueId());
        if (pending == null) {
            return;
        }

        event.setCancelled(true);
        String message = event.getMessage();

        SchedulerUtil.runEntity(plugin, player, () -> {
            if (!player.isOnline()) return;
            if (message != null && message.trim().equalsIgnoreCase(pending.cancelKeyword)) {
                if (pending.onCancel != null) {
                    pending.onCancel.run();
                }
            } else {
                pending.onInput.accept(message);
            }
        });
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        pendingInputs.remove(event.getPlayer().getUniqueId());
    }

    private static final class PendingInput {
        private final String cancelKeyword;
        private final Consumer<String> onInput;
        private final Runnable onCancel;

        private PendingInput(String cancelKeyword, Consumer<String> onInput, Runnable onCancel) {
            this.cancelKeyword = cancelKeyword;
            this.onInput = onInput;
            this.onCancel = onCancel;
        }
    }
}
