package com.fabian.xapi.utils;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

/**
 * Utility for spawning particles safely across Bukkit/Paper versions.
 */
public final class ParticleUtil {

    private ParticleUtil() {
    }

    public static void spawn(Player player, String particleName, Location location, int count, double offsetX, double offsetY, double offsetZ, double extra) {
        if (player == null || location == null || particleName == null) return;
        try {
            Particle particle = Particle.valueOf(particleName.toUpperCase());
            player.spawnParticle(particle, location, count, offsetX, offsetY, offsetZ, extra);
        } catch (Throwable ignored) {
        }
    }
}
