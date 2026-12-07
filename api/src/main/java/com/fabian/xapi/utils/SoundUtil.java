package com.fabian.xapi.utils;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

/**
 * Utility for playing sounds safely across Bukkit/Paper versions.
 */
public final class SoundUtil {

    private SoundUtil() {
    }

    public static void play(Player player, String soundName, float volume, float pitch) {
        if (player == null || soundName == null || soundName.isEmpty()) return;
        try {
            Sound sound = Sound.valueOf(soundName.toUpperCase());
            player.playSound(player.getLocation(), sound, volume, pitch);
        } catch (Throwable ignored) {
        }
    }

    public static void play(Player player, Location location, String soundName, float volume, float pitch) {
        if (player == null || location == null || soundName == null || soundName.isEmpty()) return;
        try {
            Sound sound = Sound.valueOf(soundName.toUpperCase());
            player.playSound(location, sound, volume, pitch);
        } catch (Throwable ignored) {
        }
    }
}
