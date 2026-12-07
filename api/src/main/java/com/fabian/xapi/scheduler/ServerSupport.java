package com.fabian.xapi.scheduler;

import org.bukkit.Bukkit;

/**
 * Utility for detecting the server platform (Folia, Paper, Spigot).
 */
public final class ServerSupport {

    private static final boolean FOLIA;
    private static final boolean PAPER;

    static {
        boolean folia = false;
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            folia = true;
        } catch (ClassNotFoundException ignored) {
        }
        FOLIA = folia;

        boolean paper = false;
        try {
            Class.forName("com.destroystokyo.paper.PaperConfig");
            paper = true;
        } catch (ClassNotFoundException ignored) {
            try {
                Class.forName("io.papermc.paper.configuration.Configuration");
                paper = true;
            } catch (ClassNotFoundException ignored2) {
            }
        }
        PAPER = paper || folia;
    }

    private ServerSupport() {
    }

    public static boolean isFolia() {
        return FOLIA;
    }

    public static boolean isPaper() {
        return PAPER;
    }

    public static boolean isSpigot() {
        return !PAPER && !FOLIA;
    }

    public static String getServerType() {
        if (FOLIA) return "Folia";
        if (PAPER) return "Paper";
        return Bukkit.getName();
    }
}
