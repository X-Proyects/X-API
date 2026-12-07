package com.fabian.xapi.config;

import com.fabian.xapi.utils.DebugLogger;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Set;

/**
 * Unified Configuration Manager for X-Projects plugins.
 * Handles config.yml loading, corruption recovery, config-code migration,
 * and automatic missing-key insertion via {@link ConfigUpdater}.
 */
public class ConfigManager {

    private final Plugin plugin;
    private FileConfiguration config;

    public ConfigManager(Plugin plugin) {
        this.plugin = plugin;
        loadConfig();
    }

    public void loadConfig() {
        DebugLogger.debug("ConfigManager", "Loading config.yml...");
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
                YamlConfiguration.loadConfiguration(configFile);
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

        if (!needFreshConfig) {
            int currentCode = config.getInt("config-code", 0);
            try (InputStream defaultStream = plugin.getResource("config.yml")) {
                if (defaultStream != null) {
                    YamlConfiguration defaultConfig = YamlConfiguration.loadConfiguration(
                            new InputStreamReader(defaultStream, StandardCharsets.UTF_8));
                    int newCode = defaultConfig.getInt("config-code", 0);

                    if (currentCode < newCode) {
                        plugin.getLogger().info("Found a newer configuration version! (" + currentCode + " -> " + newCode + ")");
                        DebugLogger.debug("ConfigManager", "Config update detected: " + currentCode + " -> " + newCode);
                        backupConfig();
                        mergeConfig();
                        plugin.reloadConfig();
                        this.config = plugin.getConfig();
                    }
                }
            } catch (Exception ignored) {
            }
        }

        ConfigUpdater.update(plugin, "config.yml", configFile);
        plugin.reloadConfig();
        this.config = plugin.getConfig();

        DebugLogger.setDebug(plugin.getConfig().getBoolean("debug", false));
    }

    private void backupConfig() {
        try {
            File configFile = new File(plugin.getDataFolder(), "config.yml");
            File backupFile = new File(plugin.getDataFolder(), "config_old.yml");
            Files.copy(configFile.toPath(), backupFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            plugin.getLogger().info("A backup of your current config has been created: " + backupFile.getName());
        } catch (Exception e) {
            plugin.getLogger().warning("Could not create config backup: " + e.getMessage());
        }
    }

    private void mergeConfig() {
        try (InputStream is = plugin.getResource("config.yml")) {
            if (is == null) return;

            File configFile = new File(plugin.getDataFolder(), "config.yml");
            Files.copy(is, configFile.toPath(), StandardCopyOption.REPLACE_EXISTING);

            YamlConfiguration merged = YamlConfiguration.loadConfiguration(configFile);
            Set<String> userKeys = this.config.getKeys(true);
            for (String key : userKeys) {
                if (key.equals("config-code")) continue;

                if (merged.contains(key) && !merged.isConfigurationSection(key)
                        && !this.config.isConfigurationSection(key)) {
                    merged.set(key, this.config.get(key));
                } else if (merged.isList(key) && this.config.isList(key)) {
                    merged.set(key, this.config.getList(key));
                }
            }
            merged.save(configFile);
        } catch (Exception e) {
            plugin.getLogger().warning("Could not merge config.yml: " + e.getMessage());
        }
    }

    public FileConfiguration getConfig() {
        return config;
    }

    public void reload() {
        loadConfig();
    }
}
