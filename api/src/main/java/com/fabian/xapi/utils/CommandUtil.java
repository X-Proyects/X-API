package com.fabian.xapi.utils;

import com.fabian.xapi.colors.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandMap;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginIdentifiableCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Shared command helper and dynamic registration utilities for X-Projects plugins
 * across Bukkit, Spigot, Paper, and Folia (1.8.8–26.3+).
 */
public final class CommandUtil {

    private static volatile Method bukkitGetCommandMapMethod;
    private static volatile boolean getCommandMapChecked = false;
    private static volatile Method syncCommandsMethod;
    private static volatile boolean syncCommandsChecked = false;

    private CommandUtil() {
    }

    public static void send(CommandSender sender, String message) {
        if (sender == null || message == null) return;
        sender.sendMessage(TextUtil.translateColors(message));
    }

    public static Player requirePlayer(CommandSender sender, String playerOnlyMessage) {
        if (sender instanceof Player) {
            return (Player) sender;
        }
        if (playerOnlyMessage != null && !playerOnlyMessage.isEmpty()) {
            send(sender, playerOnlyMessage);
        }
        return null;
    }

    public static List<String> tabComplete(String currentArg, Collection<String> options) {
        List<String> matches = new ArrayList<>();
        if (options == null) return matches;
        String lower = currentArg != null ? currentArg.toLowerCase(Locale.ROOT) : "";
        for (String opt : options) {
            if (opt != null && opt.toLowerCase(Locale.ROOT).startsWith(lower)) {
                matches.add(opt);
            }
        }
        return matches;
    }

    /**
     * Dynamically registers a command (and optional aliases) into the server {@link CommandMap}
     * without requiring a static entry in {@code plugin.yml}.
     *
     * @return the registered {@link Command}, or {@code null} if registration failed
     */
    public static Command registerCommand(Plugin plugin,
                                          String name,
                                          CommandExecutor executor,
                                          TabCompleter tabCompleter,
                                          String... aliases) {
        return registerCommand(plugin, name, executor, tabCompleter, null, null, null, aliases);
    }

    /**
     * Dynamically registers a command with optional description, usage, permission, and aliases
     * into the server {@link CommandMap} and refreshes 1.13+ client command completions.
     *
     * @return the registered {@link Command}, or {@code null} if registration failed
     */
    public static Command registerCommand(Plugin plugin,
                                          String name,
                                          CommandExecutor executor,
                                          TabCompleter tabCompleter,
                                          String description,
                                          String usage,
                                          String permission,
                                          String... aliases) {
        if (plugin == null || name == null || name.trim().isEmpty() || executor == null) {
            return null;
        }
        CommandMap commandMap = getCommandMap();
        if (commandMap == null) {
            return null;
        }

        String cleanName = name.trim().toLowerCase(Locale.ROOT);
        List<String> cleanAliases = new ArrayList<>();
        if (aliases != null) {
            for (String alias : aliases) {
                if (alias != null) {
                    String trimmed = alias.trim().toLowerCase(Locale.ROOT);
                    if (!trimmed.isEmpty() && !trimmed.equals(cleanName) && !cleanAliases.contains(trimmed)) {
                        cleanAliases.add(trimmed);
                    }
                }
            }
        }

        DynamicPluginCommand command = new DynamicPluginCommand(
                plugin,
                cleanName,
                description != null ? description : "",
                usage != null ? usage : "/" + cleanName,
                cleanAliases,
                executor,
                tabCompleter
        );
        if (permission != null && !permission.trim().isEmpty()) {
            command.setPermission(permission.trim());
        }

        String fallbackPrefix = plugin.getName().toLowerCase(Locale.ROOT);
        commandMap.register(fallbackPrefix, command);
        syncCommands();
        return command;
    }

    /**
     * Unregisters a dynamically registered command owned by {@code plugin} from the {@link CommandMap}
     * and refreshes 1.13+ client completions.
     */
    public static boolean unregisterCommand(Plugin plugin, String name) {
        if (plugin == null || name == null || name.trim().isEmpty()) {
            return false;
        }
        CommandMap commandMap = getCommandMap();
        if (commandMap == null) {
            return false;
        }
        String cleanName = name.trim().toLowerCase(Locale.ROOT);
        String prefix = plugin.getName().toLowerCase(Locale.ROOT);
        Map<String, Command> known = getKnownCommands(commandMap);
        if (known == null) {
            return false;
        }

        boolean removed = false;
        Command target = known.get(prefix + ":" + cleanName);
        if (target == null) {
            target = known.get(cleanName);
        }
        if (target instanceof PluginIdentifiableCommand
                && !((PluginIdentifiableCommand) target).getPlugin().equals(plugin)) {
            target = null;
        }

        if (target != null) {
            try {
                target.unregister(commandMap);
            } catch (Throwable ignored) {
            }
            List<String> keysToRemove = new ArrayList<>();
            for (Map.Entry<String, Command> entry : known.entrySet()) {
                if (entry.getValue() == target || target.equals(entry.getValue())) {
                    keysToRemove.add(entry.getKey());
                }
            }
            for (String key : keysToRemove) {
                try {
                    if (known.remove(key) != null) {
                        removed = true;
                    }
                } catch (UnsupportedOperationException ignored) {
                    break;
                }
            }
        }
        if (removed) {
            syncCommands();
        }
        return removed;
    }

    public static CommandMap getCommandMap() {
        if (!getCommandMapChecked) {
            synchronized (CommandUtil.class) {
                if (!getCommandMapChecked) {
                    try {
                        bukkitGetCommandMapMethod = Bukkit.class.getMethod("getCommandMap");
                    } catch (Throwable ignored) {
                        bukkitGetCommandMapMethod = null;
                    } finally {
                        getCommandMapChecked = true;
                    }
                }
            }
        }
        if (bukkitGetCommandMapMethod != null) {
            try {
                Object map = bukkitGetCommandMapMethod.invoke(null);
                if (map instanceof CommandMap) {
                    return (CommandMap) map;
                }
            } catch (Throwable ignored) {
            }
        }
        try {
            Server server = Bukkit.getServer();
            Field field = findField(server.getClass(), "commandMap");
            if (field != null) {
                field.setAccessible(true);
                Object map = field.get(server);
                if (map instanceof CommandMap) {
                    return (CommandMap) map;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Command> getKnownCommands(CommandMap commandMap) {
        try {
            Field field = findField(commandMap.getClass(), "knownCommands");
            if (field != null) {
                field.setAccessible(true);
                Object res = field.get(commandMap);
                if (res instanceof Map) {
                    return (Map<String, Command>) res;
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            Method method = commandMap.getClass().getMethod("getKnownCommands");
            Object res = method.invoke(commandMap);
            if (res instanceof Map) {
                return (Map<String, Command>) res;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Field findField(Class<?> type, String name) {
        Class<?> current = type;
        while (current != null && current != Object.class) {
            try {
                return current.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            }
        }
        return null;
    }

    private static void syncCommands() {
        try {
            if (!Bukkit.isPrimaryThread()) {
                return;
            }
        } catch (Throwable ignored) {
        }
        Server server = Bukkit.getServer();
        if (server == null) return;
        if (!syncCommandsChecked) {
            synchronized (CommandUtil.class) {
                if (!syncCommandsChecked) {
                    try {
                        syncCommandsMethod = server.getClass().getMethod("syncCommands");
                    } catch (Throwable ignored) {
                        syncCommandsMethod = null;
                    } finally {
                        syncCommandsChecked = true;
                    }
                }
            }
        }
        if (syncCommandsMethod != null) {
            try {
                syncCommandsMethod.invoke(server);
            } catch (Throwable ignored) {
            }
        }
    }

    private static final class DynamicPluginCommand extends Command implements PluginIdentifiableCommand {

        private final Plugin plugin;
        private final CommandExecutor executor;
        private final TabCompleter tabCompleter;

        private DynamicPluginCommand(Plugin plugin,
                                     String name,
                                     String description,
                                     String usageMessage,
                                     List<String> aliases,
                                     CommandExecutor executor,
                                     TabCompleter tabCompleter) {
            super(name, description, usageMessage, aliases != null ? aliases : Collections.<String>emptyList());
            this.plugin = plugin;
            this.executor = executor;
            this.tabCompleter = tabCompleter;
        }

        @Override
        public Plugin getPlugin() {
            return plugin;
        }

        @Override
        public boolean execute(CommandSender sender, String commandLabel, String[] args) {
            if (!plugin.isEnabled()) {
                return false;
            }
            if (!testPermission(sender)) {
                return true;
            }
            try {
                return executor.onCommand(sender, this, commandLabel, args);
            } catch (Throwable ex) {
                plugin.getLogger().severe("Unhandled error executing command '/" + commandLabel + "': " + ex.getMessage());
                ex.printStackTrace();
                return true;
            }
        }

        @Override
        public List<String> tabComplete(CommandSender sender, String alias, String[] args) throws IllegalArgumentException {
            if (!plugin.isEnabled() || !testPermissionSilent(sender)) {
                return Collections.emptyList();
            }
            List<String> completions = null;
            if (tabCompleter != null) {
                completions = tabCompleter.onTabComplete(sender, this, alias, args);
            }
            if (completions == null) {
                return super.tabComplete(sender, alias, args);
            }
            return completions;
        }

        @Override
        public String toString() {
            return "DynamicPluginCommand[" + getName() + ", plugin=" + plugin.getName() + "]";
        }
    }
}
