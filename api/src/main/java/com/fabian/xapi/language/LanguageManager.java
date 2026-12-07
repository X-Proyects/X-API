package com.fabian.xapi.language;

import com.fabian.xapi.config.ConfigUpdater;
import com.fabian.xapi.utils.DebugLogger;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Unified Language Manager for X-Projects plugins.
 * Supports both {@code messages/messages_<lang>.yml} (default) and {@code messages/<lang>.yml},
 * extracts missing default languages on demand, recovers from corrupted/empty YAML with fallback
 * to {@code en}, and provides {@link #forceNew()} / {@link #forceKeep()} utilities.
 */
public class LanguageManager {

    private final Plugin plugin;
    private String prefix;
    private final String filePrefix;
    private final String[] defaultLanguages;
    private FileConfiguration langConfig;
    private FileConfiguration jarFallbackConfig;
    private File langFile;
    private String currentLanguage;

    public LanguageManager(Plugin plugin, String language, String prefix, String... defaultLanguages) {
        this(plugin, language, prefix, false, defaultLanguages);
    }

    /**
     * @param flatFileNames if {@code true}, uses {@code messages/<lang>.yml};
     *                      if {@code false}, uses {@code messages/messages_<lang>.yml}.
     */
    public LanguageManager(Plugin plugin, String language, String prefix, boolean flatFileNames, String... defaultLanguages) {
        this.plugin = plugin;
        String candidate = (language != null && !language.isEmpty())
                ? language.toLowerCase(Locale.ROOT).replaceFirst("^messages_", "")
                : "en";
        this.currentLanguage = isValidLanguageCode(candidate) ? candidate : "en";
        this.prefix = prefix != null ? prefix : "";
        this.filePrefix = flatFileNames ? "" : "messages_";
        this.defaultLanguages = (defaultLanguages != null && defaultLanguages.length > 0)
                ? defaultLanguages
                : new String[]{"en", "es", "pt", "ja", "ru", "custom"};
        loadLanguage();
    }

    private static boolean isValidLanguageCode(String lang) {
        return lang != null && lang.matches("[a-z0-9_-]+");
    }

    private String resourcePathFor(String lang) {
        return "messages/" + filePrefix + lang + ".yml";
    }

    private String fileNameFor(String lang) {
        return filePrefix + lang + ".yml";
    }

    public void loadLanguage() {
        DebugLogger.Context dbg = DebugLogger.forPlugin(plugin);
        dbg.debug("LanguageManager", "Loading language: " + currentLanguage);

        this.jarFallbackConfig = loadFromJarFallback("en");

        File langDir = new File(plugin.getDataFolder(), "messages");
        if (!langDir.exists()) {
            langDir.mkdirs();
        }

        // Extract any missing default languages present in the JAR (handles new languages added in updates)
        for (String lang : defaultLanguages) {
            extractIfMissing(langDir, lang);
        }
        // Also extract the configured language if it exists in the JAR even if not in defaultLanguages
        extractIfMissing(langDir, currentLanguage);

        langFile = new File(langDir, fileNameFor(currentLanguage));
        if (!langFile.exists()) {
            extractIfMissing(langDir, "en");
            File enFile = new File(langDir, fileNameFor("en"));
            if (enFile.exists()) {
                langFile = enFile;
                currentLanguage = "en";
            }
        }

        if (langFile.exists()) {
            ConfigUpdater.update(plugin, resourcePathFor(currentLanguage), langFile);
            langConfig = loadValidatedYaml(langFile);
            if (langConfig == null || langConfig.getKeys(false).isEmpty()) {
                plugin.getLogger().warning("Language file '" + langFile.getName() + "' is empty or corrupted. Falling back to 'en'.");
                if (!"en".equals(currentLanguage)) {
                    extractIfMissing(langDir, "en");
                    File enFile = new File(langDir, fileNameFor("en"));
                    if (enFile.exists()) {
                        FileConfiguration enCfg = loadValidatedYaml(enFile);
                        if (enCfg != null && !enCfg.getKeys(false).isEmpty()) {
                            langFile = enFile;
                            currentLanguage = "en";
                            langConfig = enCfg;
                            return;
                        }
                    }
                }
                langConfig = loadFromJarFallback(currentLanguage);
                if (langConfig.getKeys(false).isEmpty()) {
                    langConfig = this.jarFallbackConfig;
                }
            }
        } else {
            langConfig = this.jarFallbackConfig;
        }
    }

    private void extractIfMissing(File langDir, String lang) {
        if (!isValidLanguageCode(lang)) return;
        File out = new File(langDir, fileNameFor(lang));
        if (!out.exists()) {
            String resPath = resourcePathFor(lang);
            if (plugin.getResource(resPath) != null) {
                plugin.saveResource(resPath, false);
            }
        }
    }

    private FileConfiguration loadValidatedYaml(File file) {
        try (InputStreamReader reader = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(reader);
            return yaml;
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to parse language file '" + file.getName() + "': " + e.getMessage());
            return null;
        }
    }

    private FileConfiguration loadFromJarFallback(String lang) {
        if (!isValidLanguageCode(lang)) {
            return new YamlConfiguration();
        }
        try (InputStream is = plugin.getResource(resourcePathFor(lang))) {
            if (is != null) {
                try (InputStreamReader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
                    YamlConfiguration yaml = new YamlConfiguration();
                    yaml.load(reader);
                    return yaml;
                }
            }
        } catch (Exception ignored) {
        }
        return new YamlConfiguration();
    }

    private String lookupString(String path) {
        String value = langConfig != null ? langConfig.getString(path, null) : null;
        if (value == null && jarFallbackConfig != null) {
            value = jarFallbackConfig.getString(path, null);
        }
        return value;
    }

    public String getMessage(String path) {
        String msg = lookupString(path);
        if (msg == null) {
            DebugLogger.forPlugin(plugin).debug("LanguageManager", "Missing language key: " + path);
            return "&cMessage not found: " + path;
        }
        return msg.replace("%prefix%", prefix);
    }

    public String getRawMessage(String path) {
        return lookupString(path);
    }

    public String getMessageRaw(String key) {
        return getRawMessage(key);
    }

    public String getMessageWithPrefix(String key) {
        String raw = lookupString(key);
        if (raw == null) {
            DebugLogger.forPlugin(plugin).debug("LanguageManager", "Missing language key: " + key);
            return prefix + "&cMessage not found: " + key;
        }
        if (raw.contains("%prefix%")) {
            return raw.replace("%prefix%", prefix);
        }
        return prefix + raw;
    }

    public List<String> getMessageList(String path) {
        List<String> list = null;
        if (langConfig != null && langConfig.isList(path)) {
            list = langConfig.getStringList(path);
        } else if (jarFallbackConfig != null && jarFallbackConfig.isList(path)) {
            list = jarFallbackConfig.getStringList(path);
        } else {
            return Collections.singletonList(getMessage(path));
        }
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
                    if (!f.isFile() || !f.getName().endsWith(".yml")) continue;
                    String name = f.getName();
                    if (!filePrefix.isEmpty()) {
                        if (!name.startsWith(filePrefix)) continue;
                        name = name.substring(filePrefix.length());
                    } else if (name.startsWith("messages_")) {
                        name = name.substring("messages_".length());
                    }
                    languages.add(name.replaceFirst("\\.yml$", ""));
                }
            }
        }
        return languages;
    }

    public boolean setLanguage(String lang) {
        if (lang == null || lang.isEmpty()) return false;
        lang = lang.toLowerCase(Locale.ROOT).replaceFirst("^messages_", "");
        if (!isValidLanguageCode(lang)) {
            return false;
        }
        File langDir = new File(plugin.getDataFolder(), "messages");
        extractIfMissing(langDir, lang);
        File targetFile = new File(langDir, fileNameFor(lang));

        if (targetFile.exists()) {
            ConfigUpdater.update(plugin, resourcePathFor(lang), targetFile);
            FileConfiguration loaded = loadValidatedYaml(targetFile);
            if (loaded != null && !loaded.getKeys(false).isEmpty()) {
                this.currentLanguage = lang;
                this.langFile = targetFile;
                this.langConfig = loaded;
                return true;
            }
        }
        return false;
    }

    /**
     * Overwrites all default language files on disk with fresh copies from the JAR, then reloads.
     */
    public void forceNew() {
        File langDir = new File(plugin.getDataFolder(), "messages");
        if (!langDir.exists()) {
            langDir.mkdirs();
        }
        for (String lang : defaultLanguages) {
            String resPath = resourcePathFor(lang);
            if (plugin.getResource(resPath) != null) {
                plugin.saveResource(resPath, true);
            }
        }
        if (plugin.getResource(resourcePathFor(currentLanguage)) != null) {
            plugin.saveResource(resourcePathFor(currentLanguage), true);
        }
        loadLanguage();
    }

    /**
     * Keeps existing translations on disk and merges any missing keys from JAR defaults, then reloads.
     */
    public void forceKeep() {
        File langDir = new File(plugin.getDataFolder(), "messages");
        if (!langDir.exists()) {
            langDir.mkdirs();
        }
        for (String lang : defaultLanguages) {
            extractIfMissing(langDir, lang);
            File file = new File(langDir, fileNameFor(lang));
            if (file.exists()) {
                ConfigUpdater.update(plugin, resourcePathFor(lang), file);
            }
        }
        loadLanguage();
    }

    /**
     * Overwrites a single language file on disk with a fresh copy from the JAR and reloads if active.
     */
    public void forceNew(String lang) {
        if (lang == null || lang.isEmpty()) return;
        String normalized = lang.toLowerCase(Locale.ROOT).replaceFirst("^messages_", "");
        if (!isValidLanguageCode(normalized)) return;

        File langDir = new File(plugin.getDataFolder(), "messages");
        if (!langDir.exists()) {
            langDir.mkdirs();
        }
        String resPath = resourcePathFor(normalized);
        if (plugin.getResource(resPath) != null) {
            plugin.saveResource(resPath, true);
        }
        if (normalized.equals(currentLanguage)) {
            loadLanguage();
        }
    }

    /**
     * Keeps existing translations for a single language file on disk and merges any missing keys from the JAR,
     * reloading if it is currently active.
     */
    public void forceKeep(String lang) {
        if (lang == null || lang.isEmpty()) return;
        String normalized = lang.toLowerCase(Locale.ROOT).replaceFirst("^messages_", "");
        if (!isValidLanguageCode(normalized)) return;

        File langDir = new File(plugin.getDataFolder(), "messages");
        if (!langDir.exists()) {
            langDir.mkdirs();
        }
        extractIfMissing(langDir, normalized);
        File file = new File(langDir, fileNameFor(normalized));
        if (file.exists()) {
            ConfigUpdater.update(plugin, resourcePathFor(normalized), file);
        }
        if (normalized.equals(currentLanguage)) {
            loadLanguage();
        }
    }

    public String getCurrentLanguage() {
        return currentLanguage;
    }

    public String getPrefix() {
        return prefix;
    }

    public void setPrefix(String prefix) {
        this.prefix = prefix != null ? prefix : "";
    }

    public void reload() {
        DebugLogger.forPlugin(plugin).debug("LanguageManager", "Reloading language files...");
        loadLanguage();
    }

    public void reload(String language, String prefix) {
        if (prefix != null) {
            this.prefix = prefix;
        }
        if (language != null && !language.isEmpty()) {
            String candidate = language.toLowerCase(Locale.ROOT).replaceFirst("^messages_", "");
            if (isValidLanguageCode(candidate)) {
                this.currentLanguage = candidate;
            }
        }
        reload();
    }
}
