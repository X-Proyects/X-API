package com.fabian.xapi.update;

import com.fabian.xapi.colors.TextUtil;
import com.fabian.xapi.scheduler.SchedulerUtil;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.function.Function;

/**
 * X-Proyects Unified Update Checker (canonical implementation).
 * <p>
 * Identical across every X-Proyects plugin — only the package and the
 * plugin-specific message resolver change.
 * <p>
 * Message resolver: maps a message key to its localized text.
 * Required keys: {@code update-available}, {@code update-download},
 * {@code update-current}, {@code update-error}.
 * Supported placeholders: {@code %current%}, {@code %latest%}, {@code %url%}.
 */
public class UpdateChecker {

    private final Plugin plugin;
    private final int resourceId;
    private final Function<String, String> messageResolver;

    private volatile String latestVersion;
    private volatile boolean updateAvailable;

    public UpdateChecker(Plugin plugin, int resourceId, Function<String, String> messageResolver) {
        this.plugin = plugin;
        this.resourceId = resourceId;
        this.messageResolver = messageResolver;
        this.updateAvailable = false;
    }

    public void checkForUpdates() {
        checkForUpdates(null);
    }

    @SuppressWarnings("deprecation")
    public void checkForUpdates(CommandSender sender) {
        if (plugin == null || !plugin.isEnabled()) {
            return;
        }
        SchedulerUtil.runTaskAsynchronously(plugin, () -> {
            if (!plugin.isEnabled()) {
                return;
            }
            HttpURLConnection connection = null;
            BufferedReader reader = null;
            try {
                String currentVersion = plugin.getDescription().getVersion();

                // Spigot API for resource versions
                URL url = new URL("https://api.spigotmc.org/legacy/update.php?resource=" + resourceId);
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("GET");
                connection.setRequestProperty("User-Agent", "Fabian/X-Proyects/" + currentVersion);
                connection.setConnectTimeout(5000);
                connection.setReadTimeout(5000);

                reader = new BufferedReader(new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8));
                String version = reader.readLine();
                if (version != null) {
                    version = version.trim();
                }

                this.latestVersion = version;

                if (latestVersion != null && isNewerVersion(currentVersion, latestVersion)) {
                    this.updateAvailable = true;
                    notify(sender, "update-available",
                            "%current%", currentVersion,
                            "%latest%", latestVersion);
                    notify(sender, "update-download",
                            "%url%", getDownloadUrl());
                } else {
                    notify(sender, "update-current");
                }

            } catch (Exception e) {
                notify(sender, "update-error");
            } finally {
                if (reader != null) {
                    try { reader.close(); } catch (Exception ignored) {}
                }
                if (connection != null) {
                    connection.disconnect();
                }
            }
        });
    }

    /**
     * Resolves and sends a localized update message on the recipient's appropriate thread.
     */
    private void notify(CommandSender sender, String key, String... replacements) {
        if (plugin == null || !plugin.isEnabled()) return;

        if (sender instanceof Player) {
            Player player = (Player) sender;
            SchedulerUtil.runEntity(plugin, player, () -> {
                if (plugin.isEnabled() && player.isOnline()) {
                    String message = resolveRaw(key, replacements);
                    if (message != null && !message.isEmpty()) {
                        TextUtil.sendMessage(player, message);
                    }
                }
            });
        } else {
            CommandSender target = sender != null ? sender : Bukkit.getConsoleSender();
            SchedulerUtil.runTask(plugin, () -> {
                if (plugin.isEnabled()) {
                    String message = resolveRaw(key, replacements);
                    if (message != null && !message.isEmpty()) {
                        TextUtil.sendMessage(target, message);
                    }
                }
            });
        }
    }

    /**
     * Resolves a raw message key (preserving MiniMessage tags and legacy codes) with placeholder substitution.
     */
    private String resolveRaw(String key, String... replacements) {
        String message;
        try {
            message = messageResolver != null ? messageResolver.apply(key) : null;
        } catch (Exception e) {
            message = null;
        }
        if (message == null || message.isEmpty()) {
            String prefix = getConfigPrefix();
            // Canonical English fallback so the checker never goes silent
            switch (key) {
                case "update-available":
                    String latest = findReplacement(replacements, "%latest%", safe(replacements, 1));
                    return prefix + "&eA new version is available! &7(&a" + latest + "&7)";
                case "update-download":
                    return prefix + "&eDownload: &b" + getDownloadUrl();
                case "update-current":
                    return prefix + "&aYou are running the latest version.";
                default:
                    return prefix + "&cUpdate check failed.";
            }
        }
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            message = message.replace(replacements[i], replacements[i + 1]);
        }
        return message;
    }

    private String getConfigPrefix() {
        if (plugin != null) {
            try {
                String prefix = plugin.getConfig().getString("prefix");
                if (prefix == null || prefix.isEmpty()) {
                    prefix = plugin.getConfig().getString("settings.prefix");
                }
                if (prefix != null && !prefix.isEmpty()) {
                    return Character.isWhitespace(prefix.charAt(prefix.length() - 1)) ? prefix : prefix + " ";
                }
            } catch (Throwable ignored) {
            }
            return "&8[&b" + plugin.getName() + "&8] ";
        }
        return "";
    }

    private static String findReplacement(String[] replacements, String placeholder, String fallback) {
        if (replacements != null) {
            for (int i = 0; i + 1 < replacements.length; i += 2) {
                if (placeholder.equals(replacements[i]) && replacements[i + 1] != null) {
                    return replacements[i + 1];
                }
            }
        }
        return fallback;
    }

    private static String safe(String[] arr, int idx) {
        return (arr != null && idx < arr.length && arr[idx] != null) ? arr[idx] : "?";
    }

    /**
     * Compares semantic versions ("1.8" vs "1.9", "2.4" vs "2.10", "1.3-beta" vs "1.3", etc.).
     */
    private boolean isNewerVersion(String current, String remote) {
        if (remote == null || remote.isEmpty() || current == null)
            return false;

        String v1 = current.trim().replaceFirst("^[vV]", "");
        String v2 = remote.trim().replaceFirst("^[vV]", "");

        int dash1 = indexOfPreRelease(v1);
        int dash2 = indexOfPreRelease(v2);

        boolean currentPreRelease = dash1 != -1;
        boolean remotePreRelease = dash2 != -1;

        String base1 = currentPreRelease ? v1.substring(0, dash1) : v1;
        String base2 = remotePreRelease ? v2.substring(0, dash2) : v2;

        String[] currentParts = base1.split("\\.");
        String[] remoteParts = base2.split("\\.");

        int length = Math.max(currentParts.length, remoteParts.length);
        for (int i = 0; i < length; i++) {
            int currentPart = i < currentParts.length ? parseLeadingInt(currentParts[i]) : 0;
            int remotePart = i < remoteParts.length ? parseLeadingInt(remoteParts[i]) : 0;

            if (remotePart > currentPart)
                return true;
            if (remotePart < currentPart)
                return false;
        }

        // Numeric parts are equal: stable release (e.g. 1.3) is newer than pre-release (e.g. 1.3-beta)
        return currentPreRelease && !remotePreRelease;
    }

    private static int indexOfPreRelease(String version) {
        int dash = version.indexOf('-');
        int plus = version.indexOf('+');
        if (dash == -1) return plus;
        if (plus == -1) return dash;
        return Math.min(dash, plus);
    }

    private static int parseLeadingInt(String part) {
        if (part == null || part.isEmpty()) return 0;
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < part.length(); i++) {
            char c = part.charAt(i);
            if (Character.isDigit(c)) {
                digits.append(c);
            } else {
                break;
            }
        }
        if (digits.length() == 0) return 0;
        try {
            return Integer.parseInt(digits.toString());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public boolean isUpdateAvailable() {
        return updateAvailable;
    }

    public String getLatestVersion() {
        return latestVersion;
    }

    public String getDownloadUrl() {
        return "https://www.spigotmc.org/resources/" + resourceId + "/";
    }
}

