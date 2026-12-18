package com.fabian.xapi.utils;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.lang.reflect.Method;

/**
 * Optional reflection-based Vault Economy bridge for X-Projects plugins.
 * Requires no hard compile-time or plugin.yml dependency on Vault.
 */
public final class EconomyUtil {

    private static volatile Object economyProvider;
    private static volatile Class<?> economyClass;
    private static volatile boolean checked = false;
    private static volatile long nextRetryAt = 0L;

    private static volatile Method getBalanceMethod;
    private static volatile Method hasMethod;
    private static volatile Method withdrawPlayerMethod;
    private static volatile Method depositPlayerMethod;
    private static volatile Method formatMethod;
    private static volatile Method currencyNamePluralMethod;
    private static volatile Method currencyNameSingularMethod;
    private static volatile Method responseSuccessMethod;

    private EconomyUtil() {
    }

    private static void ensureHooked() {
        if (checked) return;
        if (System.currentTimeMillis() < nextRetryAt) return;
        synchronized (EconomyUtil.class) {
            if (checked) return;
            long now = System.currentTimeMillis();
            if (now < nextRetryAt) return;
            if (resolveProvider(now)) {
                checked = true;
                nextRetryAt = 0L;
            }
        }
    }

    /**
     * Re-scans Bukkit's {@code ServicesManager} for a Vault {@code Economy} provider.
     */
    public static synchronized boolean refresh() {
        nextRetryAt = 0L;
        boolean found = resolveProvider(System.currentTimeMillis());
        if (found) {
            checked = true;
            nextRetryAt = 0L;
        }
        return found;
    }

    private static boolean resolveProvider(long now) {
        economyProvider = null;
        try {
            if (Bukkit.getServer() == null) return false;
            Plugin vault = Bukkit.getPluginManager().getPlugin("Vault");
            if (vault == null) {
                checked = true;
                return false;
            }
            if (!vault.isEnabled()) {
                checked = false;
                nextRetryAt = now + 1000L;
                return false;
            }

            Class<?> ecoClass = Class.forName("net.milkbowl.vault.economy.Economy");
            RegisteredServiceProvider<?> rsp = Bukkit.getServicesManager().getRegistration(ecoClass);
            if (rsp == null || rsp.getProvider() == null) {
                checked = false;
                nextRetryAt = now + 5000L;
                return false;
            }

            Object provider = rsp.getProvider();
            economyClass = ecoClass;
            getBalanceMethod = ecoClass.getMethod("getBalance", OfflinePlayer.class);
            hasMethod = ecoClass.getMethod("has", OfflinePlayer.class, double.class);
            withdrawPlayerMethod = ecoClass.getMethod("withdrawPlayer", OfflinePlayer.class, double.class);
            depositPlayerMethod = ecoClass.getMethod("depositPlayer", OfflinePlayer.class, double.class);
            formatMethod = ecoClass.getMethod("format", double.class);
            currencyNamePluralMethod = ecoClass.getMethod("currencyNamePlural");
            currencyNameSingularMethod = ecoClass.getMethod("currencyNameSingular");

            Class<?> responseClass = Class.forName("net.milkbowl.vault.economy.EconomyResponse");
            responseSuccessMethod = responseClass.getMethod("transactionSuccess");

            economyProvider = provider;
            return true;
        } catch (Throwable ignored) {
            economyProvider = null;
            checked = false;
            nextRetryAt = now + 5000L;
            return false;
        }
    }

    public static boolean isAvailable() {
        ensureHooked();
        return economyProvider != null;
    }

    public static double getBalance(OfflinePlayer player) {
        if (player == null || !isAvailable() || getBalanceMethod == null) return 0.0;
        try {
            Object res = getBalanceMethod.invoke(economyProvider, player);
            return res instanceof Number ? ((Number) res).doubleValue() : 0.0;
        } catch (Throwable ignored) {
            return 0.0;
        }
    }

    public static boolean has(OfflinePlayer player, double amount) {
        if (amount <= 0.0) return true;
        if (player == null || !isAvailable() || hasMethod == null) return false;
        try {
            Object res = hasMethod.invoke(economyProvider, player, amount);
            return res instanceof Boolean && (Boolean) res;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean withdraw(OfflinePlayer player, double amount) {
        if (amount <= 0.0) return true;
        if (player == null || !isAvailable() || withdrawPlayerMethod == null) return false;
        try {
            Object response = withdrawPlayerMethod.invoke(economyProvider, player, amount);
            return isSuccess(response);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean deposit(OfflinePlayer player, double amount) {
        if (amount <= 0.0) return true;
        if (player == null || !isAvailable() || depositPlayerMethod == null) return false;
        try {
            Object response = depositPlayerMethod.invoke(economyProvider, player, amount);
            return isSuccess(response);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static String format(double amount) {
        if (isAvailable() && formatMethod != null) {
            try {
                Object res = formatMethod.invoke(economyProvider, amount);
                if (res != null) {
                    return res.toString();
                }
            } catch (Throwable ignored) {
            }
        }
        return String.format(java.util.Locale.ROOT, "%.2f", amount);
    }

    public static String getCurrencyName(boolean plural) {
        if (!isAvailable()) return "";
        try {
            Method m = plural ? currencyNamePluralMethod : currencyNameSingularMethod;
            if (m != null) {
                Object res = m.invoke(economyProvider);
                return res != null ? res.toString() : "";
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static boolean isSuccess(Object response) {
        if (response == null || responseSuccessMethod == null) return false;
        try {
            Object res = responseSuccessMethod.invoke(response);
            return res instanceof Boolean && (Boolean) res;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
