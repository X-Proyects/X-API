package com.fabian.xapi.language;

import com.fabian.xapi.config.ConfigUpdater;
import com.fabian.xapi.utils.DebugLogger;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Unified Language Manager for X-Projects plugins.
 * Loads messages from {@code messages/messages_<lang>.yml} inside the plugin's data folder
 * and automatically syncs missing keys from JAR defaults.
 */
public class LanguageManager {

    private final Plugin plugin;
    private final String prefix;
    private final String[] defaultLanguages;
    private FileConfiguration langConfig;
    private File langFile;
    private String currentLanguage;

    public LanguageManager(Plugin plugin, String language, String prefix, String... defaultLanguages) {
        this.plugin = plugin;
        this.currentLanguage = (language != null && !language.isEmpty()) ? language.toLowerCase() : "en";
        this.prefix = prefix != null ? prefix : "";
        this.defaultLanguages = (defaultLanguages != null && defaultLanguages.length > 0)
                ? defaultLanguages
                : new String[]{"en", "es", "pt", "ja", "ru", "custom"};
        loadLanguage();
    }

    public void loadLanguage() {
        DebugLogger.debug("LanguageManager", "Loading language: " + currentLanguage);

        File langDir = new File(plugin.getDataFolder(), "messages");
        if (!langDir.exists()) {
            langDir.mkdirs();
            for (String lang : defaultLanguages) {
                String resourcePath = "messages/messages_" + lang + ".yml";
                if (plugin.getResource(resourcePath) != null) {
                    plugin.saveResource(resourcePath, false);
                }
            }
        }

        langFile = new File(langDir, "messages_" + currentLanguage + ".yml");
        if (!langFile.exists()) {
            File enFile = new File(langDir, "messages_en.yml");
            if (enFile.exists()) {
                langFile = enFile;
                currentLanguage = "en";
            }
        }

        if (langFile.exists()) {
            ConfigUpdater.update(plugin, "messages/messages_" + currentLanguage + ".yml", langFile);
            try {
                langConfig = YamlConfiguration.loadConfiguration(
                        new InputStreamReader(new FileInputStream(langFile), StandardCharsets.UTF_8));
            } catch (Exception e) {
                langConfig = YamlConfiguration.loadConfiguration(langFile);
            }
        } else {
            langConfig = new YamlConfiguration();
        }
    }

    public String getMessage(String path) {
        String msg = langConfig.getString(path, null);
        if (msg == null) {
            DebugLogger.debug("LanguageManager", "Missing language key: " + path);
            return "&cMessage not found: " + path;
        }
        return msg.replace("%prefix%", prefix);
    }

    public String getRawMessage(String path) {
        return langConfig.getString(path, null);
    }

    public List<String> getMessageList(String path) {
        if (!langConfig.isList(path)) {
            return Collections.singletonList(getMessage(path));
        }
        List<String> list = langConfig.getStringList(path);
        List<String> result = new ArrayList<>(list.size());
        for (String line : list) {
            result.add(line.replace("%prefix%", prefix));
        }
        return result;
    }

    public List<String> getAvailableLanguages() {
        List<String> languages = new ArrayList<>();
        File langDir = new File(plugin.getDataFolder(), "messages");
        if (langDir.exists() && langDir.isDirectory()) {
            File[] files = langDir.listFiles();
            if (files != null) {
                for (File f : files) {
                    if (f.getName().endsWith(".yml")) {
                        languages.add(f.getName().replaceFirst("^messages_", "").replace(".yml", ""));
                    }
                }
            }
        }
        return languages;
    }

    public boolean setLanguage(String lang) {
        if (lang == null || lang.isEmpty()) return false;
        lang = lang.toLowerCase().replaceFirst("^messages_", "");
        File langDir = new File(plugin.getDataFolder(), "messages");
        File targetFile = new File(langDir, "messages_" + lang + ".yml");

        if (targetFile.exists()) {
            this.currentLanguage = lang;
            this.langFile = targetFile;
            try {
                this.langConfig = YamlConfiguration.loadConfiguration(
                        new InputStreamReader(new FileInputStream(langFile), StandardCharsets.UTF_8));
            } catch (Exception e) {
                this.langConfig = YamlConfiguration.loadConfiguration(langFile);
            }
            return true;
        }
        return false;
    }

    public String getCurrentLanguage() {
        return currentLanguage;
    }

    public String getPrefix() {
        return prefix;
    }

    public void reload() {
        DebugLogger.debug("LanguageManager", "Reloading language files...");
        loadLanguage();
    }
}
