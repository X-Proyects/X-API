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
    private volatile boolean filterMinecraft;
    private volatile boolean filterBukkit;
    private volatile boolean filterPluginNamespaces;
    private volatile boolean blockExecution;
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
        this(plugin, namespaces, blockAllColonCommands,
                blockAllColonCommands, blockAllColonCommands, blockAllColonCommands,
                true, bypassPermission, blockedMessageSupplier);
    }

    public CommandFilterListener(Plugin plugin, Collection<String> namespaces, boolean blockAllColonCommands,
                                 boolean blockExecution, String bypassPermission, String blockedMessage) {
        this(plugin, namespaces, blockAllColonCommands, blockExecution, bypassPermission, () -> blockedMessage);
    }

    public CommandFilterListener(Plugin plugin, Collection<String> namespaces, boolean blockAllColonCommands,
                                 boolean blockExecution, String bypassPermission,
                                 Supplier<String> blockedMessageSupplier) {
        this(plugin, namespaces, blockAllColonCommands,
                blockAllColonCommands, blockAllColonCommands, blockAllColonCommands,
                blockExecution, bypassPermission, blockedMessageSupplier);
    }

    public CommandFilterListener(Plugin plugin, Collection<String> namespaces,
                                 boolean filterMinecraft, boolean filterBukkit, boolean filterPluginNamespaces,
                                 boolean blockExecution, String bypassPermission,
                                 Supplier<String> blockedMessageSupplier) {
        this(plugin, namespaces, false, filterMinecraft, filterBukkit, filterPluginNamespaces,
                blockExecution, bypassPermission, blockedMessageSupplier);
    }

    private CommandFilterListener(Plugin plugin, Collection<String> namespaces, boolean blockAllColonCommands,
                                  boolean filterMinecraft, boolean filterBukkit, boolean filterPluginNamespaces,
                                  boolean blockExecution, String bypassPermission,
                                  Supplier<String> blockedMessageSupplier) {
        this.filteredNamespaces = new HashSet<>();
        if (namespaces != null) {
            for (String ns : namespaces) {
                if (ns != null && !ns.trim().isEmpty()) {
                    this.filteredNamespaces.add(ns.trim().toLowerCase(Locale.ROOT));
                }
            }
        }
        this.blockAllColonCommands = blockAllColonCommands;
        this.filterMinecraft = filterMinecraft;
        this.filterBukkit = filterBukkit;
        this.filterPluginNamespaces = filterPluginNamespaces;
        this.blockExecution = blockExecution;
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

    public void setBlockExecution(boolean blockExecution) {
        this.blockExecution = blockExecution;
    }

    public void setFilterMinecraft(boolean filterMinecraft) {
        this.filterMinecraft = filterMinecraft;
    }

    public void setFilterBukkit(boolean filterBukkit) {
        this.filterBukkit = filterBukkit;
    }

    public void setFilterPluginNamespaces(boolean filterPluginNamespaces) {
        this.filterPluginNamespaces = filterPluginNamespaces;
    }

    public boolean isBlockExecution() {
        return blockExecution;
    }

    public boolean isFilterMinecraft() {
        return filterMinecraft;
    }

    public boolean isFilterBukkit() {
        return filterBukkit;
    }

    public boolean isFilterPluginNamespaces() {
        return filterPluginNamespaces;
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
        if (!blockExecution) return;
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
        String namespace = commandLabel.substring(0, colon).toLowerCase(Locale.ROOT);
        if (filteredNamespaces.contains(namespace)) {
            return true;
        }
        if (blockAllColonCommands) {
            return true;
        }
        if ("minecraft".equals(namespace)) {
            return filterMinecraft;
        }
        if ("bukkit".equals(namespace)) {
            return filterBukkit;
        }
        return filterPluginNamespaces;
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
