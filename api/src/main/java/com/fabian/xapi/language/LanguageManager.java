package com.fabian.xapi.language;

import com.fabian.xapi.colors.TextUtil;
import com.fabian.xapi.config.ConfigUpdater;
import com.fabian.xapi.utils.DebugLogger;
import com.fabian.xapi.utils.FileUtil;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Unified Language Manager for X-Projects plugins.
 * Supports both {@code messages/messages_<lang>.yml} (default) and {@code messages/<lang>.yml},
 * case-insensitive file lookup on Linux, extracts missing default languages on demand, recovers
 * from corrupted/empty YAML with fallback to {@code en}, caches lookups in {@link ConcurrentHashMap},
 * and provides {@link #getMessage(String, Object...)}, {@link #forceNew()}, and {@link #forceKeep()}.
 */
public class LanguageManager {

    private static final String MISSING_SENTINEL = "\u0000__MISSING__";
    private static final Pattern ARG_PATTERN = Pattern.compile("\\{(\\d+)}");

    private final Plugin plugin;
    private String prefix;
    private final String filePrefix;
    private final String[] defaultLanguages;
    private final Map<String, String> rawCache = new ConcurrentHashMap<>();
    private final Map<String, String> messageCache = new ConcurrentHashMap<>();
    private final Map<String, String> prefixedMessageCache = new ConcurrentHashMap<>();
    private final Map<String, List<String>> listCache = new ConcurrentHashMap<>();
    private volatile boolean translateColorsOnGet = false;
    private volatile boolean autoPrefixSpace = false;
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
        clearCaches();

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

        langFile = FileUtil.resolveCaseInsensitiveFile(langDir, fileNameFor(currentLanguage));
        if (!langFile.exists()) {
            extractIfMissing(langDir, "en");
            File enFile = FileUtil.resolveCaseInsensitiveFile(langDir, fileNameFor("en"));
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
                    File enFile = FileUtil.resolveCaseInsensitiveFile(langDir, fileNameFor("en"));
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

    private void clearCaches() {
        rawCache.clear();
        messageCache.clear();
        prefixedMessageCache.clear();
        listCache.clear();
    }

    private boolean extractIfMissing(File langDir, String lang) {
        if (!isValidLanguageCode(lang)) return false;
        File out = FileUtil.resolveCaseInsensitiveFile(langDir, fileNameFor(lang));
        if (!out.exists()) {
            String resPath = resourcePathFor(lang);
            if (plugin.getResource(resPath) != null) {
                plugin.saveResource(resPath, false);
                return true;
            }
        }
        return false;
    }

    private boolean overwriteFromJar(File langDir, String lang) {
        if (!isValidLanguageCode(lang)) return false;
        String resPath = resourcePathFor(lang);
        if (plugin.getResource(resPath) == null) return false;

        FileUtil.deleteOtherCaseVariants(langDir, fileNameFor(lang));
        plugin.saveResource(resPath, true);
        return true;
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
        if (path == null) return null;
        String cached = rawCache.get(path);
        if (cached != null) {
            return MISSING_SENTINEL.equals(cached) ? null : cached;
        }
        String value = langConfig != null ? langConfig.getString(path, null) : null;
        if (value == null && jarFallbackConfig != null) {
            value = jarFallbackConfig.getString(path, null);
        }
        rawCache.put(path, value != null ? value : MISSING_SENTINEL);
        return value;
    }

    public static Map<String, String> placeholders(Object... keyValues) {
        if (keyValues == null || keyValues.length < 2) {
            return Collections.emptyMap();
        }
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            if (keyValues[i] != null) {
                String k = String.valueOf(keyValues[i]);
                String v = keyValues[i + 1] != null ? String.valueOf(keyValues[i + 1]) : "";
                map.put(k, v);
            }
        }
        return map;
    }

    private String resolveBaseTemplate(String path, boolean withPrefix) {
        if (path == null) {
            String missing = "&cMessage not found: null";
            return withPrefix ? joinPrefixAndRaw(missing) : missing;
        }
        String raw = lookupString(path);
        if (raw == null) {
            DebugLogger.forPlugin(plugin).debug("LanguageManager", "Missing language key: " + path);
            String missing = "&cMessage not found: " + path;
            return withPrefix ? joinPrefixAndRaw(missing) : missing;
        }
        return withPrefix ? joinPrefixAndRaw(raw) : raw.replace("%prefix%", prefix);
    }

    private String finalizeMessage(CommandSender sender, String resolved, boolean forceColor) {
        if (sender instanceof Player) {
            resolved = TextUtil.applyPapi((Player) sender, resolved);
        }
        return (forceColor || translateColorsOnGet) ? TextUtil.translateColors(resolved) : resolved;
    }

    private String finalizeWithArgs(CommandSender sender, String template, Object[] args, boolean forceColor) {
        if (sender instanceof Player) {
            template = TextUtil.applyPapi((Player) sender, template);
        }
        String formatted = formatArgs(template, args);
        return (forceColor || translateColorsOnGet) ? TextUtil.translateColors(formatted) : formatted;
    }

    private String finalizeWithNamed(CommandSender sender, String template, Map<String, ?> placeholders, boolean forceColor) {
        if (sender instanceof Player) {
            template = TextUtil.applyPapi((Player) sender, template);
        }
        String formatted = formatNamed(template, placeholders);
        return (forceColor || translateColorsOnGet) ? TextUtil.translateColors(formatted) : formatted;
    }

    public String getMessage(String path) {
        if (path == null) return translateIfEnabled("&cMessage not found: null");
        String cached = messageCache.get(path);
        if (cached != null) {
            return cached;
        }
        String msg = lookupString(path);
        if (msg == null) {
            DebugLogger.forPlugin(plugin).debug("LanguageManager", "Missing language key: " + path);
            return translateIfEnabled("&cMessage not found: " + path);
        }
        String resolved = translateIfEnabled(msg.replace("%prefix%", prefix));
        messageCache.put(path, resolved);
        return resolved;
    }

    public String getMessage(String path, Object... args) {
        return formatArgs(getMessage(path), args);
    }

    public String getMessage(String path, Map<String, ?> placeholders) {
        return translateIfEnabled(formatNamed(resolveBaseTemplate(path, false), placeholders));
    }

    public String getMessageNamed(String path, Object... keyValues) {
        return getMessage(path, placeholders(keyValues));
    }

    public String getMessage(CommandSender sender, String path) {
        return finalizeMessage(sender, resolveBaseTemplate(path, false), false);
    }

    public String getMessage(CommandSender sender, String path, Object... args) {
        return finalizeWithArgs(sender, resolveBaseTemplate(path, false), args, false);
    }

    public String getMessage(CommandSender sender, String path, Map<String, ?> placeholders) {
        return finalizeWithNamed(sender, resolveBaseTemplate(path, false), placeholders, false);
    }

    public String getMessageNamed(CommandSender sender, String path, Object... keyValues) {
        return getMessage(sender, path, placeholders(keyValues));
    }

    public String getColoredMessage(String path) {
        String msg = getMessage(path);
        return translateColorsOnGet ? msg : TextUtil.translateColors(msg);
    }

    public String getColoredMessage(String path, Object... args) {
        return TextUtil.translateColors(getMessage(path, args));
    }

    public String getColoredMessage(String path, Map<String, ?> placeholders) {
        return TextUtil.translateColors(formatNamed(resolveBaseTemplate(path, false), placeholders));
    }

    public String getColoredMessageNamed(String path, Object... keyValues) {
        return getColoredMessage(path, placeholders(keyValues));
    }

    public String getColoredMessage(CommandSender sender, String path) {
        return finalizeMessage(sender, resolveBaseTemplate(path, false), true);
    }

    public String getColoredMessage(CommandSender sender, String path, Object... args) {
        return finalizeWithArgs(sender, resolveBaseTemplate(path, false), args, true);
    }

    public String getColoredMessage(CommandSender sender, String path, Map<String, ?> placeholders) {
        return finalizeWithNamed(sender, resolveBaseTemplate(path, false), placeholders, true);
    }

    public String getColoredMessageNamed(CommandSender sender, String path, Object... keyValues) {
        return getColoredMessage(sender, path, placeholders(keyValues));
    }

    public String getRawMessage(String path) {
        return lookupString(path);
    }

    public String getMessageRaw(String key) {
        return getRawMessage(key);
    }

    public String getMessageWithPrefix(String key) {
        if (key == null) return translateIfEnabled(joinPrefixAndRaw("&cMessage not found: null"));
        String cached = prefixedMessageCache.get(key);
        if (cached != null) {
            return cached;
        }
        String raw = lookupString(key);
        if (raw == null) {
            DebugLogger.forPlugin(plugin).debug("LanguageManager", "Missing language key: " + key);
            return translateIfEnabled(joinPrefixAndRaw("&cMessage not found: " + key));
        }
        String resolved = translateIfEnabled(joinPrefixAndRaw(raw));
        prefixedMessageCache.put(key, resolved);
        return resolved;
    }

    public String getMessageWithPrefix(String key, Object... args) {
        return formatArgs(getMessageWithPrefix(key), args);
    }

    public String getMessageWithPrefix(String key, Map<String, ?> placeholders) {
        return translateIfEnabled(formatNamed(resolveBaseTemplate(key, true), placeholders));
    }

    public String getMessageWithPrefixNamed(String key, Object... keyValues) {
        return getMessageWithPrefix(key, placeholders(keyValues));
    }

    public String getMessageWithPrefix(CommandSender sender, String key) {
        return finalizeMessage(sender, resolveBaseTemplate(key, true), false);
    }

    public String getMessageWithPrefix(CommandSender sender, String key, Object... args) {
        return finalizeWithArgs(sender, resolveBaseTemplate(key, true), args, false);
    }

    public String getMessageWithPrefix(CommandSender sender, String key, Map<String, ?> placeholders) {
        return finalizeWithNamed(sender, resolveBaseTemplate(key, true), placeholders, false);
    }

    public String getMessageWithPrefixNamed(CommandSender sender, String key, Object... keyValues) {
        return getMessageWithPrefix(sender, key, placeholders(keyValues));
    }

    private static String formatArgs(String msg, Object... args) {
        if (msg == null || args == null || args.length == 0 || msg.indexOf('{') == -1) {
            return msg;
        }
        Matcher matcher = ARG_PATTERN.matcher(msg);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            int idx;
            try {
                idx = Integer.parseInt(matcher.group(1));
            } catch (NumberFormatException e) {
                idx = -1;
            }
            if (idx >= 0 && idx < args.length) {
                String replacement = args[idx] != null ? String.valueOf(args[idx]) : "";
                matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
            } else {
                matcher.appendReplacement(sb, Matcher.quoteReplacement(matcher.group(0)));
            }
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private static String formatNamed(String msg, Map<String, ?> placeholders) {
        if (msg == null || msg.isEmpty() || placeholders == null || placeholders.isEmpty()) {
            return msg;
        }
        Map<String, String> tokenMap = new LinkedHashMap<>();
        for (Map.Entry<String, ?> entry : placeholders.entrySet()) {
            String key = entry.getKey();
            if (key == null || key.isEmpty()) continue;
            String val = entry.getValue() != null ? String.valueOf(entry.getValue()) : "";
            boolean delimited = (key.startsWith("%") && key.endsWith("%") && key.length() >= 2)
                    || (key.startsWith("{") && key.endsWith("}") && key.length() >= 2)
                    || (key.startsWith("<") && key.endsWith(">") && key.length() >= 2);
            if (delimited) {
                tokenMap.put(key, val);
            } else {
                tokenMap.putIfAbsent("%" + key + "%", val);
                tokenMap.putIfAbsent("{" + key + "}", val);
            }
        }
        if (tokenMap.isEmpty()) {
            return msg;
        }

        List<String> keys = new ArrayList<>(tokenMap.keySet());
        Collections.sort(keys, new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                return Integer.compare(b.length(), a.length());
            }
        });

        StringBuilder regex = new StringBuilder();
        for (String token : keys) {
            if (msg.contains(token)) {
                if (regex.length() > 0) {
                    regex.append('|');
                }
                regex.append(Pattern.quote(token));
            }
        }
        if (regex.length() == 0) {
            return msg;
        }

        Matcher matcher = Pattern.compile(regex.toString()).matcher(msg);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            String matched = matcher.group(0);
            String replacement = tokenMap.get(matched);
            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement != null ? replacement : matched));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    public String getColoredMessageWithPrefix(String key) {
        String msg = getMessageWithPrefix(key);
        return translateColorsOnGet ? msg : TextUtil.translateColors(msg);
    }

    public String getColoredMessageWithPrefix(String key, Object... args) {
        return TextUtil.translateColors(getMessageWithPrefix(key, args));
    }

    public String getColoredMessageWithPrefix(String key, Map<String, ?> placeholders) {
        return TextUtil.translateColors(formatNamed(resolveBaseTemplate(key, true), placeholders));
    }

    public String getColoredMessageWithPrefixNamed(String key, Object... keyValues) {
        return getColoredMessageWithPrefix(key, placeholders(keyValues));
    }

    public String getColoredMessageWithPrefix(CommandSender sender, String key) {
        return finalizeMessage(sender, resolveBaseTemplate(key, true), true);
    }

    public String getColoredMessageWithPrefix(CommandSender sender, String key, Object... args) {
        return finalizeWithArgs(sender, resolveBaseTemplate(key, true), args, true);
    }

    public String getColoredMessageWithPrefix(CommandSender sender, String key, Map<String, ?> placeholders) {
        return finalizeWithNamed(sender, resolveBaseTemplate(key, true), placeholders, true);
    }

    public String getColoredMessageWithPrefixNamed(CommandSender sender, String key, Object... keyValues) {
        return getColoredMessageWithPrefix(sender, key, placeholders(keyValues));
    }

    private String translateIfEnabled(String text) {
        return translateColorsOnGet ? TextUtil.translateColors(text) : text;
    }

    private String joinPrefixAndRaw(String raw) {
        if (raw.contains("%prefix%")) {
            return raw.replace("%prefix%", prefix);
        }
        if (prefix.isEmpty()) {
            return raw;
        }
        if (autoPrefixSpace
                && !Character.isWhitespace(prefix.charAt(prefix.length() - 1))
                && !raw.isEmpty()
                && !Character.isWhitespace(raw.charAt(0))) {
            return prefix + " " + raw;
        }
        return prefix + raw;
    }

    private List<String> getRawTemplateList(String path) {
        if (path == null) {
            return Collections.singletonList("&cMessage not found: null");
        }
        List<String> list;
        if (langConfig != null && langConfig.isList(path)) {
            list = langConfig.getStringList(path);
        } else if (jarFallbackConfig != null && jarFallbackConfig.isList(path)) {
            list = jarFallbackConfig.getStringList(path);
        } else {
            return Collections.singletonList(resolveBaseTemplate(path, false));
        }
        List<String> result = new ArrayList<>(list.size());
        for (String line : list) {
            result.add(line != null ? line.replace("%prefix%", prefix) : "");
        }
        return result;
    }

    public List<String> getMessageList(String path) {
        if (path == null) return Collections.singletonList(translateIfEnabled("&cMessage not found: null"));
        List<String> cached = listCache.get(path);
        if (cached != null) {
            return new ArrayList<>(cached);
        }
        List<String> list;
        if (langConfig != null && langConfig.isList(path)) {
            list = langConfig.getStringList(path);
        } else if (jarFallbackConfig != null && jarFallbackConfig.isList(path)) {
            list = jarFallbackConfig.getStringList(path);
        } else {
            return Collections.singletonList(getMessage(path));
        }
        List<String> result = new ArrayList<>(list.size());
        for (String line : list) {
            String safeLine = line != null ? line : "";
            result.add(translateIfEnabled(safeLine.replace("%prefix%", prefix)));
        }
        listCache.put(path, Collections.unmodifiableList(new ArrayList<>(result)));
        return result;
    }

    public List<String> getMessageList(String path, Map<String, ?> placeholders) {
        return processList(null, path, placeholders, false);
    }

    public List<String> getMessageList(CommandSender sender, String path) {
        return processList(sender, path, null, false);
    }

    public List<String> getMessageList(CommandSender sender, String path, Map<String, ?> placeholders) {
        return processList(sender, path, placeholders, false);
    }

    public List<String> getColoredMessageList(String path) {
        List<String> list = getMessageList(path);
        if (translateColorsOnGet) {
            return list;
        }
        List<String> out = new ArrayList<>(list.size());
        for (String line : list) {
            out.add(TextUtil.translateColors(line));
        }
        return out;
    }

    public List<String> getColoredMessageList(String path, Map<String, ?> placeholders) {
        return processList(null, path, placeholders, true);
    }

    public List<String> getColoredMessageList(CommandSender sender, String path) {
        return processList(sender, path, null, true);
    }

    public List<String> getColoredMessageList(CommandSender sender, String path, Map<String, ?> placeholders) {
        return processList(sender, path, placeholders, true);
    }

    private List<String> processList(CommandSender sender, String path, Map<String, ?> placeholders, boolean forceColor) {
        List<String> base = getRawTemplateList(path);
        List<String> out = new ArrayList<>(base.size());
        for (String line : base) {
            out.add(finalizeWithNamed(sender, line, placeholders, forceColor));
        }
        return out;
    }

    public List<String> getAvailableLanguages() {
        List<String> languages = new ArrayList<>();
        File langDir = new File(plugin.getDataFolder(), "messages");
        if (langDir.exists() && langDir.isDirectory()) {
            File[] files = langDir.listFiles();
            if (files != null) {
                for (File f : files) {
                    if (!f.isFile()) continue;
                    String name = f.getName();
                    String lower = name.toLowerCase(Locale.ROOT);
                    if (!lower.endsWith(".yml")) continue;
                    if (!filePrefix.isEmpty()) {
                        if (!lower.startsWith(filePrefix)) continue;
                        name = name.substring(filePrefix.length());
                    } else if (lower.startsWith("messages_")) {
                        name = name.substring("messages_".length());
                    }
                    languages.add(name.replaceFirst("(?i)\\.yml$", "").toLowerCase(Locale.ROOT));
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
        File targetFile = FileUtil.resolveCaseInsensitiveFile(langDir, fileNameFor(lang));

        if (targetFile.exists()) {
            ConfigUpdater.update(plugin, resourcePathFor(lang), targetFile);
            FileConfiguration loaded = loadValidatedYaml(targetFile);
            if (loaded != null && !loaded.getKeys(false).isEmpty()) {
                clearCaches();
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
     *
     * @return number of language files updated from the JAR
     */
    public int forceNew() {
        File langDir = new File(plugin.getDataFolder(), "messages");
        if (!langDir.exists()) {
            langDir.mkdirs();
        }
        Set<String> targets = new LinkedHashSet<>();
        for (String lang : defaultLanguages) {
            if (lang != null) {
                targets.add(lang.toLowerCase(Locale.ROOT).replaceFirst("^messages_", ""));
            }
        }
        if (currentLanguage != null) {
            targets.add(currentLanguage);
        }
        int updated = 0;
        for (String lang : targets) {
            if (overwriteFromJar(langDir, lang)) {
                updated++;
            }
        }
        loadLanguage();
        return updated;
    }

    /**
     * Keeps existing translations on disk and merges any missing keys from JAR defaults, then reloads.
     *
     * @return number of language files found/extracted and updated on disk
     */
    public int forceKeep() {
        File langDir = new File(plugin.getDataFolder(), "messages");
        if (!langDir.exists()) {
            langDir.mkdirs();
        }
        Set<String> targets = new LinkedHashSet<>();
        for (String lang : defaultLanguages) {
            if (lang != null) {
                targets.add(lang.toLowerCase(Locale.ROOT).replaceFirst("^messages_", ""));
            }
        }
        if (currentLanguage != null) {
            targets.add(currentLanguage);
        }
        int updated = 0;
        for (String lang : targets) {
            extractIfMissing(langDir, lang);
            File file = FileUtil.resolveCaseInsensitiveFile(langDir, fileNameFor(lang));
            if (file.exists()) {
                ConfigUpdater.update(plugin, resourcePathFor(lang), file);
                updated++;
            }
        }
        loadLanguage();
        return updated;
    }

    /**
     * Overwrites a single language file on disk with a fresh copy from the JAR and reloads if active.
     *
     * @return {@code true} if the language resource was found/written or reloaded the active language
     */
    public boolean forceNew(String lang) {
        if (lang == null || lang.isEmpty()) return false;
        String normalized = lang.toLowerCase(Locale.ROOT).replaceFirst("^messages_", "");
        if (!isValidLanguageCode(normalized)) return false;

        File langDir = new File(plugin.getDataFolder(), "messages");
        if (!langDir.exists()) {
            langDir.mkdirs();
        }
        boolean written = overwriteFromJar(langDir, normalized);
        boolean active = normalized.equals(currentLanguage);
        if (active) {
            loadLanguage();
        }
        return written || active;
    }

    /**
     * Keeps existing translations for a single language file on disk and merges any missing keys from the JAR,
     * reloading if it is currently active.
     *
     * @return {@code true} if the language file exists/was updated on disk or affected the active language
     */
    public boolean forceKeep(String lang) {
        if (lang == null || lang.isEmpty()) return false;
        String normalized = lang.toLowerCase(Locale.ROOT).replaceFirst("^messages_", "");
        if (!isValidLanguageCode(normalized)) return false;

        File langDir = new File(plugin.getDataFolder(), "messages");
        if (!langDir.exists()) {
            langDir.mkdirs();
        }
        extractIfMissing(langDir, normalized);
        File file = FileUtil.resolveCaseInsensitiveFile(langDir, fileNameFor(normalized));
        boolean found = file.exists();
        if (found) {
            ConfigUpdater.update(plugin, resourcePathFor(normalized), file);
        }
        boolean active = normalized.equals(currentLanguage);
        if (active) {
            loadLanguage();
        }
        return found || active;
    }

    public String getCurrentLanguage() {
        return currentLanguage;
    }

    public String getPrefix() {
        return prefix;
    }

    public void setPrefix(String prefix) {
        this.prefix = prefix != null ? prefix : "";
        clearCaches();
    }

    public LanguageManager setTranslateColorsOnGet(boolean translateColorsOnGet) {
        this.translateColorsOnGet = translateColorsOnGet;
        clearCaches();
        return this;
    }

    public boolean isTranslateColorsOnGet() {
        return translateColorsOnGet;
    }

    public LanguageManager setAutoPrefixSpace(boolean autoPrefixSpace) {
        this.autoPrefixSpace = autoPrefixSpace;
        clearCaches();
        return this;
    }

    public boolean isAutoPrefixSpace() {
        return autoPrefixSpace;
    }

    public void reload() {
        DebugLogger.forPlugin(plugin).debug("LanguageManager", "Reloading language files...");
        clearCaches();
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
