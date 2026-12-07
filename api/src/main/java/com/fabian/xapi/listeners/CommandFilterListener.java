package com.fabian.xapi.listeners;

import com.fabian.xapi.colors.TextUtil;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.bukkit.plugin.Plugin;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Generic listener for hiding namespaced commands (e.g. {@code plugin:cmd})
 * from tab completion (1.13–26.3+) and optionally blocking their execution (1.8.8–26.3+).
 */
public class CommandFilterListener implements Listener {

    private final Set<String> filteredNamespaces;
    private final boolean blockAllColonCommands;
    private final String bypassPermission;
    private final Supplier<String> blockedMessageSupplier;
    private Listener tabFilterListener;

    public CommandFilterListener(Plugin plugin, String bypassPermission, String blockedMessage) {
        this(plugin, Collections.emptySet(), true, bypassPermission, () -> blockedMessage);
    }

    public CommandFilterListener(Plugin plugin, String bypassPermission, Supplier<String> blockedMessageSupplier) {
        this(plugin, Collections.emptySet(), true, bypassPermission, blockedMessageSupplier);
    }

    public CommandFilterListener(Plugin plugin, Collection<String> namespaces, boolean blockAllColonCommands,
                                 String bypassPermission, String blockedMessage) {
        this(plugin, namespaces, blockAllColonCommands, bypassPermission, () -> blockedMessage);
    }

    public CommandFilterListener(Plugin plugin, Collection<String> namespaces, boolean blockAllColonCommands,
                                 String bypassPermission, Supplier<String> blockedMessageSupplier) {
        this.filteredNamespaces = new HashSet<>();
        if (namespaces != null) {
            for (String ns : namespaces) {
                if (ns != null && !ns.trim().isEmpty()) {
                    this.filteredNamespaces.add(ns.trim().toLowerCase(Locale.ROOT));
                }
            }
        }
        this.blockAllColonCommands = blockAllColonCommands;
        this.bypassPermission = bypassPermission;
        this.blockedMessageSupplier = blockedMessageSupplier;

        if (plugin != null && plugin.isEnabled()) {
            plugin.getServer().getPluginManager().registerEvents(this, plugin);
            try {
                Class.forName("org.bukkit.event.player.PlayerCommandSendEvent");
                this.tabFilterListener = new CommandSend113Listener(this);
                plugin.getServer().getPluginManager().registerEvents(this.tabFilterListener, plugin);
            } catch (Throwable ignored) {
                // PlayerCommandSendEvent does not exist on 1.8.8–1.12.2
            }
        }
    }

    public void unregister() {
        HandlerList.unregisterAll(this);
        if (tabFilterListener != null) {
            HandlerList.unregisterAll(tabFilterListener);
            tabFilterListener = null;
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommandPreprocess(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (player == null || hasBypass(player)) return;

        String raw = event.getMessage();
        if (raw == null || raw.isEmpty()) return;

        String label = raw.startsWith("/") ? raw.substring(1) : raw;
        int space = label.indexOf(' ');
        if (space != -1) {
            label = label.substring(0, space);
        }

        if (shouldFilter(label)) {
            event.setCancelled(true);
            String msg = blockedMessageSupplier != null ? blockedMessageSupplier.get() : null;
            if (msg != null && !msg.isEmpty()) {
                TextUtil.sendMessage(player, msg);
            }
        }
    }

    private boolean hasBypass(Player player) {
        return bypassPermission != null && !bypassPermission.isEmpty() && player.hasPermission(bypassPermission);
    }

    private boolean shouldFilter(String commandLabel) {
        if (commandLabel == null) return false;
        int colon = commandLabel.indexOf(':');
        if (colon == -1) return false;
        if (blockAllColonCommands) return true;
        String namespace = commandLabel.substring(0, colon).toLowerCase(Locale.ROOT);
        return filteredNamespaces.contains(namespace);
    }

    private static final class CommandSend113Listener implements Listener {
        private final CommandFilterListener parent;

        private CommandSend113Listener(CommandFilterListener parent) {
            this.parent = parent;
        }

        @EventHandler(priority = EventPriority.HIGHEST)
        public void onCommandSend(PlayerCommandSendEvent event) {
            Player player = event.getPlayer();
            if (player == null || parent.hasBypass(player) || event.getCommands() == null) return;
            event.getCommands().removeIf(parent::shouldFilter);
        }
    }
}
