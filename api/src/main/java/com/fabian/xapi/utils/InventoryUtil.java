package com.fabian.xapi.utils;

import com.fabian.xapi.colors.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Reflection-safe {@code InventoryView}, inventory creation, and {@link ItemMeta}
 * utilities compatible across Spigot, Paper, and Folia from MC 1.8.8 through 26.3+.
 *
 * <p>Avoids direct bytecode references to {@code InventoryView} (which changed from a
 * class to an interface in MC 1.21) and uses Paper's Adventure methods via reflection
 * when available, disabling automatic item-name/lore italics by default.</p>
 */
public final class InventoryUtil {

    private static volatile Method eventGetViewMethod;
    private static volatile Method playerGetOpenInventoryMethod;
    private static volatile boolean viewMethodsChecked = false;
    private static volatile Method viewGetTopInventoryMethod;
    private static volatile Method viewGetBottomInventoryMethod;
    private static volatile Method viewGetCursorMethod;
    private static volatile Method viewSetCursorMethod;

    private InventoryUtil() {
    }

    private static void ensureViewMethods() {
        if (viewMethodsChecked) return;
        synchronized (InventoryUtil.class) {
            if (viewMethodsChecked) return;
            try {
                eventGetViewMethod = InventoryEvent.class.getMethod("getView");
            } catch (Throwable ignored) {
                eventGetViewMethod = null;
            }
            try {
                playerGetOpenInventoryMethod = Player.class.getMethod("getOpenInventory");
            } catch (Throwable ignored) {
                playerGetOpenInventoryMethod = null;
            }
            try {
                Class<?> viewClass = Class.forName("org.bukkit.inventory.InventoryView");
                viewGetTopInventoryMethod = viewClass.getMethod("getTopInventory");
                try {
                    viewGetBottomInventoryMethod = viewClass.getMethod("getBottomInventory");
                } catch (Throwable ignored) {
                }
                try {
                    viewGetCursorMethod = viewClass.getMethod("getCursor");
                } catch (Throwable ignored) {
                }
                try {
                    viewSetCursorMethod = viewClass.getMethod("setCursor", ItemStack.class);
                } catch (Throwable ignored) {
                }
            } catch (Throwable ignored) {
            } finally {
                viewMethodsChecked = true;
            }
        }
    }

    private static Object getView(InventoryEvent event) {
        if (event == null) return null;
        ensureViewMethods();
        if (eventGetViewMethod == null) return null;
        try {
            return eventGetViewMethod.invoke(event);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object getOpenView(Player player) {
        if (player == null) return null;
        ensureViewMethods();
        if (playerGetOpenInventoryMethod == null) return null;
        try {
            return playerGetOpenInventoryMethod.invoke(player);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static Inventory getTopInventory(InventoryEvent event) {
        if (event == null) return null;
        Object view = getView(event);
        if (view != null && viewGetTopInventoryMethod != null) {
            try {
                Object top = viewGetTopInventoryMethod.invoke(view);
                if (top instanceof Inventory) {
                    return (Inventory) top;
                }
            } catch (Throwable ignored) {
            }
        }
        return event.getInventory();
    }

    public static Inventory getBottomInventory(InventoryEvent event) {
        if (event == null) return null;
        Object view = getView(event);
        if (view != null && viewGetBottomInventoryMethod != null) {
            try {
                Object bottom = viewGetBottomInventoryMethod.invoke(view);
                if (bottom instanceof Inventory) {
                    return (Inventory) bottom;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    public static Inventory getOpenTopInventory(Player player) {
        if (player == null) return null;
        Object view = getOpenView(player);
        if (view != null && viewGetTopInventoryMethod != null) {
            try {
                Object top = viewGetTopInventoryMethod.invoke(view);
                if (top instanceof Inventory) {
                    return (Inventory) top;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    public static ItemStack getViewCursor(InventoryEvent event) {
        Object view = getView(event);
        if (view != null && viewGetCursorMethod != null) {
            try {
                Object item = viewGetCursorMethod.invoke(view);
                return item instanceof ItemStack ? (ItemStack) item : null;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    public static ItemStack getViewCursor(Player player) {
        Object view = getOpenView(player);
        if (view != null && viewGetCursorMethod != null) {
            try {
                Object item = viewGetCursorMethod.invoke(view);
                return item instanceof ItemStack ? (ItemStack) item : null;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    public static void setViewCursor(InventoryEvent event, ItemStack item) {
        Object view = getView(event);
        if (view != null && viewSetCursorMethod != null) {
            try {
                viewSetCursorMethod.invoke(view, item);
            } catch (Throwable ignored) {
            }
        }
    }

    public static void setViewCursor(Player player, ItemStack item) {
        Object view = getOpenView(player);
        if (view != null && viewSetCursorMethod != null) {
            try {
                viewSetCursorMethod.invoke(view, item);
            } catch (Throwable ignored) {
            }
        }
    }

    public static Inventory createInventory(InventoryHolder owner, int size, String title) {
        String rawTitle = title != null ? title : "";
        if (TextUtil.isAdventureAvailable()) {
            Inventory adv = AdventureInventoryBridge.createInventory(owner, size, rawTitle);
            if (adv != null) {
                return adv;
            }
        }
        String translated = TextUtil.translateColors(rawTitle);
        try {
            return Bukkit.createInventory(owner, size, translated);
        } catch (IllegalArgumentException e) {
            // Spigot/Bukkit 1.8.8 enforces a 32-character limit on chest titles
            String safeTitle = translated.length() > 32 ? translated.substring(0, 32) : translated;
            if (safeTitle.endsWith("\u00a7") && safeTitle.length() > 1) {
                safeTitle = safeTitle.substring(0, safeTitle.length() - 1);
            }
            return Bukkit.createInventory(owner, size, safeTitle);
        }
    }

    public static boolean isAir(ItemStack item) {
        return item == null || isAir(item.getType());
    }

    public static boolean isAir(Material type) {
        if (type == null || type == Material.AIR) {
            return true;
        }
        String name = type.name();
        return "CAVE_AIR".equals(name) || "VOID_AIR".equals(name);
    }

    public static String getPlayerDisplayName(Player player) {
        return PlayerUtil.getDisplayName(player);
    }

    @SuppressWarnings("deprecation")
    public static String getDisplayName(ItemMeta meta) {
        if (meta == null || !meta.hasDisplayName()) return "";
        if (TextUtil.isAdventureAvailable()) {
            String adv = AdventureInventoryBridge.getDisplayName(meta);
            if (adv != null) {
                return adv;
            }
        }
        String name = meta.getDisplayName();
        return name != null ? name : "";
    }

    @SuppressWarnings("deprecation")
    public static List<String> getLore(ItemMeta meta) {
        if (meta == null || !meta.hasLore()) return new ArrayList<>();
        if (TextUtil.isAdventureAvailable()) {
            List<String> adv = AdventureInventoryBridge.getLore(meta);
            if (adv != null) {
                return adv;
            }
        }
        List<String> lore = meta.getLore();
        return lore != null ? new ArrayList<>(lore) : new ArrayList<>();
    }

    @SuppressWarnings("deprecation")
    public static void setDisplayName(ItemMeta meta, String name) {
        if (meta == null) return;
        if (name == null) {
            meta.setDisplayName(null);
            return;
        }
        if (TextUtil.isAdventureAvailable() && AdventureInventoryBridge.setDisplayName(meta, name)) {
            return;
        }
        String translated = TextUtil.translateColors(name);
        if (!hasLeadingColorOrItalic(translated)) {
            translated = "\u00a7f" + translated;
        }
        meta.setDisplayName(translated);
    }

    @SuppressWarnings("deprecation")
    public static void setLore(ItemMeta meta, List<String> lore) {
        if (meta == null) return;
        if (lore == null) {
            meta.setLore(null);
            return;
        }
        if (TextUtil.isAdventureAvailable() && AdventureInventoryBridge.setLore(meta, lore)) {
            return;
        }
        List<String> legacyLore = new ArrayList<>(lore.size());
        for (String line : lore) {
            String translated = TextUtil.translateColors(line != null ? line : "");
            if (!hasLeadingColorOrItalic(translated)) {
                translated = "\u00a77" + translated;
            }
            legacyLore.add(translated);
        }
        meta.setLore(legacyLore);
    }

    private static boolean hasLeadingColorOrItalic(String legacy) {
        if (legacy == null || legacy.length() < 2 || legacy.charAt(0) != '\u00a7') {
            return false;
        }
        char code = Character.toLowerCase(legacy.charAt(1));
        return (code >= '0' && code <= '9')
                || (code >= 'a' && code <= 'f')
                || code == 'r' || code == 'x' || code == 'o';
    }

    private static final class AdventureInventoryBridge {
        private static final Method BUKKIT_CREATE_INVENTORY = findMethod(
                Bukkit.class, "createInventory", InventoryHolder.class, int.class, Component.class);
        private static final Method META_DISPLAY_NAME = findMethod(
                ItemMeta.class, "displayName", Component.class);
        private static final Method META_GET_DISPLAY_NAME = findMethod(
                ItemMeta.class, "displayName");
        private static final Method META_LORE = findMethod(
                ItemMeta.class, "lore", List.class);
        private static final Method META_GET_LORE = findMethod(
                ItemMeta.class, "lore");

        private static Method findMethod(Class<?> owner, String name, Class<?>... params) {
            try {
                return owner.getMethod(name, params);
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static Component stripAutoItalic(Component comp) {
            if (comp.decoration(TextDecoration.ITALIC) == TextDecoration.State.NOT_SET) {
                return comp.decoration(TextDecoration.ITALIC, false);
            }
            return comp;
        }

        private static Inventory createInventory(InventoryHolder owner, int size, String title) {
            if (BUKKIT_CREATE_INVENTORY == null) return null;
            try {
                Object inv = BUKKIT_CREATE_INVENTORY.invoke(null, owner, size, TextUtil.component(title));
                return inv instanceof Inventory ? (Inventory) inv : null;
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static String getDisplayName(ItemMeta meta) {
            if (META_GET_DISPLAY_NAME == null) return null;
            try {
                Object result = META_GET_DISPLAY_NAME.invoke(meta);
                if (result instanceof Component) {
                    return TextUtil.toLegacyString((Component) result);
                }
            } catch (Throwable ignored) {
            }
            return null;
        }

        private static List<String> getLore(ItemMeta meta) {
            if (META_GET_LORE == null) return null;
            try {
                Object result = META_GET_LORE.invoke(meta);
                if (result instanceof List) {
                    List<?> raw = (List<?>) result;
                    List<String> out = new ArrayList<>(raw.size());
                    for (Object entry : raw) {
                        if (entry instanceof Component) {
                            out.add(TextUtil.toLegacyString((Component) entry));
                        } else if (entry != null) {
                            out.add(String.valueOf(entry));
                        }
                    }
                    return out;
                }
            } catch (Throwable ignored) {
            }
            return null;
        }

        private static boolean setDisplayName(ItemMeta meta, String name) {
            if (META_DISPLAY_NAME == null) return false;
            try {
                Component comp = stripAutoItalic(TextUtil.component(name));
                META_DISPLAY_NAME.invoke(meta, comp);
                return true;
            } catch (Throwable ignored) {
                return false;
            }
        }

        private static boolean setLore(ItemMeta meta, List<String> lore) {
            if (META_LORE == null) return false;
            try {
                List<Component> components = new ArrayList<>(lore.size());
                for (String line : lore) {
                    components.add(stripAutoItalic(TextUtil.component(line != null ? line : "")));
                }
                META_LORE.invoke(meta, components);
                return true;
            } catch (Throwable ignored) {
                return false;
            }
        }
    }
}
