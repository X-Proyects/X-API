package com.fabian.xapi.config;

import com.fabian.xapi.utils.DebugLogger;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * Unified Configuration Manager for X-Projects plugins.
 * Handles config.yml loading, corruption recovery, configurable version-key migration,
 * comment-preserving value updates, and automatic missing-key insertion via {@link ConfigUpdater}.
 */
public class ConfigManager {

    private final Plugin plugin;
    private final String versionKey;
    private FileConfiguration config;

    public ConfigManager(Plugin plugin) {
        this(plugin, "config-code");
    }

    public ConfigManager(Plugin plugin, String versionKey) {
        this.plugin = plugin;
        this.versionKey = (versionKey != null && !versionKey.isEmpty()) ? versionKey : "config-code";
        loadConfig();
    }

    public void loadConfig() {
        DebugLogger.Context dbg = DebugLogger.forPlugin(plugin);
        dbg.debug("ConfigManager", "Loading config.yml...");
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }
        File configFile = new File(plugin.getDataFolder(), "config.yml");
        boolean needFreshConfig = false;

        if (!configFile.exists()) {
            if (plugin.getResource("config.yml") != null) {
                plugin.saveResource("config.yml", false);
            }
        } else {
            try {
                YamlConfiguration validator = new YamlConfiguration();
                validator.load(configFile);
            } catch (Exception e) {
                plugin.getLogger().warning("config.yml is corrupted or invalid: " + e.getMessage());
                plugin.getLogger().warning("Creating a backup and regenerating from defaults...");
                backupConfig();
                try (InputStream res = plugin.getResource("config.yml")) {
                    if (res != null) {
                        Files.copy(res, configFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    }
                } catch (Exception ex) {
                    plugin.getLogger().severe("Could not regenerate config.yml: " + ex.getMessage());
                }
                needFreshConfig = true;
            }
        }

        plugin.reloadConfig();
        this.config = plugin.getConfig();

        boolean alreadyUpdated = false;
        if (!needFreshConfig) {
            int currentCode = config.getInt(versionKey, 0);
            try (InputStream defaultStream = plugin.getResource("config.yml")) {
                if (defaultStream != null) {
                    YamlConfiguration defaultConfig = new YamlConfiguration();
                    try (InputStreamReader defaultReader = new InputStreamReader(defaultStream, StandardCharsets.UTF_8)) {
                        defaultConfig.load(defaultReader);
                    }
                    int newCode = defaultConfig.getInt(versionKey, 0);

                    if (currentCode < newCode) {
                        plugin.getLogger().info("Found a newer configuration version! (" + currentCode + " -> " + newCode + ")");
                        dbg.debug("ConfigManager", "Config update detected: " + currentCode + " -> " + newCode);
                        backupConfig();
                        ConfigUpdater.update(plugin, "config.yml", configFile);
                        setValuePreservingComments(versionKey, newCode);
                        alreadyUpdated = true;
                    }
                }
            } catch (Exception ignored) {
            }
        }

        if (!alreadyUpdated) {
            ConfigUpdater.update(plugin, "config.yml", configFile);
            plugin.reloadConfig();
            this.config = plugin.getConfig();
        }

        dbg.setDebug(plugin.getConfig().getBoolean("debug", false));
    }

    private void backupConfig() {
        try {
            File configFile = new File(plugin.getDataFolder(), "config.yml");
            if (!configFile.exists()) return;
            File backupFile = new File(plugin.getDataFolder(), "config_old.yml");
            if (backupFile.exists()) {
                String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
                backupFile = new File(plugin.getDataFolder(), "config_old_" + stamp + ".yml");
            }
            Files.copy(configFile.toPath(), backupFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            plugin.getLogger().info("A backup of your current config has been created: " + backupFile.getName());
        } catch (Exception e) {
            plugin.getLogger().warning("Could not create config backup: " + e.getMessage());
        }
    }

    /**
     * Updates a scalar value in {@code config.yml} on disk while preserving YAML comments
     * and formatting (ideal for {@code debug:} or {@code code:} / {@code config-code:}).
     */
    public void setValuePreservingComments(String path, Object value) {
        if (path == null || path.isEmpty()) return;
        File configFile = new File(plugin.getDataFolder(), "config.yml");
        if (!configFile.exists()) {
            plugin.getConfig().set(path, value);
            plugin.saveConfig();
            this.config = plugin.getConfig();
            return;
        }

        try {
            List<String> lines = Files.readAllLines(configFile.toPath(), StandardCharsets.UTF_8);
            String[] segments = path.split("\\.");
            boolean updated = replaceLineValue(lines, segments, value);

            if (updated) {
                Files.write(configFile.toPath(), lines, StandardCharsets.UTF_8);
                plugin.reloadConfig();
                this.config = plugin.getConfig();
                if ("debug".equals(path)) {
                    DebugLogger.forPlugin(plugin).setDebug(this.config.getBoolean("debug", false));
                }
                return;
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Could not update key '" + path + "' preserving comments: " + e.getMessage());
        }

        plugin.getConfig().set(path, value);
        plugin.saveConfig();
        this.config = plugin.getConfig();
    }

    private boolean replaceLineValue(List<String> lines, String[] segments, Object value) {
        List<Integer> indentStack = new ArrayList<>();
        List<String> pathStack = new ArrayList<>();
        String targetPath = String.join(".", segments);
        int blockScalarIndent = -1;

        for (int i = 0; i < lines.size(); i++) {
            String raw = lines.get(i);
            String trimmed = raw.trim();
            if (trimmed.isEmpty()) continue;

            int indent = 0;
            while (indent < raw.length() && raw.charAt(indent) == ' ') indent++;

            if (blockScalarIndent != -1) {
                if (indent > blockScalarIndent) {
                    continue;
                }
                blockScalarIndent = -1;
            }

            if (trimmed.startsWith("#")) continue;

            int colonIdx = findKeyColonIndex(trimmed);
            if (colonIdx == -1) continue;

            String rawNode = trimmed.substring(0, colonIdx).trim();
            if (rawNode.startsWith("-")) continue;
            String node = unquoteKey(rawNode);

            while (!indentStack.isEmpty() && indent <= indentStack.get(indentStack.size() - 1)) {
                indentStack.remove(indentStack.size() - 1);
                pathStack.remove(pathStack.size() - 1);
            }

            String currentPath = pathStack.isEmpty() ? node : pathStack.get(pathStack.size() - 1) + "." + node;
            if (currentPath.equals(targetPath)) {
                int rawColonIdx = findKeyColonIndex(raw);
                String comment = rawColonIdx != -1 ? extractTrailingComment(raw, rawColonIdx + 1) : "";
                String formattedVal = formatScalar(value);
                StringBuilder newLine = new StringBuilder();
                for (int s = 0; s < indent; s++) newLine.append(' ');
                newLine.append(rawNode).append(": ").append(formattedVal);
                if (!comment.isEmpty()) {
                    newLine.append(" ").append(comment);
                }
                lines.set(i, newLine.toString());
                return true;
            }

            String afterColon = trimmed.substring(colonIdx + 1).trim();
            String afterColonNoComment = stripInlineComment(afterColon);
            if (isBlockScalarIndicator(afterColonNoComment)) {
                blockScalarIndent = indent;
            } else if (afterColonNoComment.isEmpty()) {
                indentStack.add(indent);
                pathStack.add(currentPath);
            }
        }
        return false;
    }

    private static int findKeyColonIndex(String line) {
        boolean inSingle = false;
        boolean inDouble = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '\'' && !inDouble) {
                inSingle = !inSingle;
            } else if (c == '"' && !inSingle && (i == 0 || line.charAt(i - 1) != '\\')) {
                inDouble = !inDouble;
            } else if (c == '#' && !inSingle && !inDouble) {
                if (i == 0 || Character.isWhitespace(line.charAt(i - 1))) {
                    return -1;
                }
            } else if (c == ':' && !inSingle && !inDouble) {
                if (i + 1 == line.length() || Character.isWhitespace(line.charAt(i + 1))) {
                    return i;
                }
            }
        }
        return -1;
    }

    private static String unquoteKey(String key) {
        if (key.length() >= 2) {
            char first = key.charAt(0);
            char last = key.charAt(key.length() - 1);
            if ((first == '\'' && last == '\'') || (first == '"' && last == '"')) {
                return key.substring(1, key.length() - 1);
            }
        }
        return key;
    }

    private static String stripInlineComment(String text) {
        boolean inSingle = false;
        boolean inDouble = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\'' && !inDouble) {
                inSingle = !inSingle;
            } else if (c == '"' && !inSingle && (i == 0 || text.charAt(i - 1) != '\\')) {
                inDouble = !inDouble;
            } else if (c == '#' && !inSingle && !inDouble) {
                if (i == 0 || Character.isWhitespace(text.charAt(i - 1))) {
                    return text.substring(0, i).trim();
                }
            }
        }
        return text;
    }

    private static boolean isBlockScalarIndicator(String val) {
        return val.matches("[|>]([+-]?[0-9]*|[0-9]*[+-]?)");
    }

    private static String extractTrailingComment(String raw, int startIdx) {
        boolean inSingle = false;
        boolean inDouble = false;
        for (int i = startIdx; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\'' && !inDouble) {
                inSingle = !inSingle;
            } else if (c == '"' && !inSingle && (i == 0 || raw.charAt(i - 1) != '\\')) {
                inDouble = !inDouble;
            } else if (c == '#' && !inSingle && !inDouble) {
                if (i == 0 || Character.isWhitespace(raw.charAt(i - 1))) {
                    return raw.substring(i).trim();
                }
            }
        }
        return "";
    }

    private static String formatScalar(Object value) {
        if (value == null) return "''";
        if (value instanceof String) {
            return "\"" + ((String) value)
                    .replace("\\", "\\\\")
                    .replace("\"", "\\\"")
                    .replace("\n", "\\n")
                    .replace("\r", "\\r")
                    .replace("\t", "\\t") + "\"";
        }
        return String.valueOf(value);
    }

    public FileConfiguration getConfig() {
        return config;
    }

    public String getVersionKey() {
        return versionKey;
    }

    public void reload() {
        loadConfig();
    }
}
