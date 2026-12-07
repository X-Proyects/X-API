package com.fabian.xapi.menu;

import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;

/**
 * Shared Bukkit listener for {@link Menu} instances.
 * Automatically cancels clicks when {@link Menu#cancelAllClicks()} is enabled,
 * protects individual slots via {@link Menu#isProtectedSlot(int)} in semi-editable menus,
 * and delegates click, drag, and close events to the owning {@link Menu}.
 * <p>
 * Uses reflection to access {@code InventoryView#getTopInventory()} so the compiled
 * bytecode works across both Spigot/Paper 1.13–1.20.6 ({@code InventoryView} class)
 * and 1.21+ ({@code InventoryView} interface) without {@link IncompatibleClassChangeError}.
 */
public class MenuListener implements Listener {

    private static volatile Plugin registeredHost;
    private static volatile Method getViewMethod;
    private static volatile Method getTopInventoryMethod;

    public static synchronized void register(Plugin plugin) {
        if (plugin == null || !plugin.isEnabled()) return;
        if (registeredHost != null && registeredHost.isEnabled()) {
            return;
        }
        plugin.getServer().getPluginManager().registerEvents(new MenuListener(), plugin);
        registeredHost = plugin;
    }

    private static Inventory getTopInventory(InventoryEvent event) {
        try {
            if (getViewMethod == null) {
                getViewMethod = InventoryEvent.class.getMethod("getView");
            }
            Object view = getViewMethod.invoke(event);
            if (view == null) {
                return event.getInventory();
            }
            if (getTopInventoryMethod == null) {
                Class<?> viewClass = Class.forName("org.bukkit.inventory.InventoryView");
                getTopInventoryMethod = viewClass.getMethod("getTopInventory");
            }
            Object top = getTopInventoryMethod.invoke(view);
            return top instanceof Inventory ? (Inventory) top : event.getInventory();
        } catch (Throwable ignored) {
            return event.getInventory();
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory top = getTopInventory(event);
        if (top == null) {
            return;
        }
        InventoryHolder holder = top.getHolder();
        if (!(holder instanceof Menu)) {
            return;
        }

        Menu menu = (Menu) holder;
        int topSize = top.getSize();
        int rawSlot = event.getRawSlot();
        Inventory clicked = getClickedInventory(event, top, rawSlot, topSize);

        if (menu.cancelAllClicks()) {
            event.setCancelled(true);
        } else if (rawSlot >= 0 && rawSlot < topSize && menu.isProtectedSlot(rawSlot)) {
            event.setCancelled(true);
        } else if (event.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
            ItemStack cursor = event.getCursor();
            if (!isAirOrEmpty(cursor)) {
                for (int i = 0; i < topSize; i++) {
                    if (menu.isProtectedSlot(i)) {
                        ItemStack slotItem = top.getItem(i);
                        if (slotItem != null && slotItem.isSimilar(cursor)) {
                            event.setCancelled(true);
                            break;
                        }
                    }
                }
            }
        } else if (event.isShiftClick() && clicked != null && !clicked.equals(top)) {
            if (wouldShiftClickTouchProtectedSlot(menu, top, event.getCurrentItem())) {
                event.setCancelled(true);
            }
        }

        if (clicked != null && clicked.equals(top)) {
            menu.handleClick(event);
        }
    }

    private static Inventory getClickedInventory(InventoryClickEvent event, Inventory top, int rawSlot, int topSize) {
        try {
            return event.getClickedInventory();
        } catch (NoSuchMethodError ignored) {
            return (rawSlot >= 0 && rawSlot < topSize) ? top : null;
        }
    }

    private static Inventory getClickedInventory(InventoryClickEvent event, Inventory top, int rawSlot, int topSize) {
        try {
            return event.getClickedInventory();
        } catch (NoSuchMethodError ignored) {
            return (rawSlot >= 0 && rawSlot < topSize) ? top : null;
        }
    }

    private static boolean isAirOrEmpty(ItemStack item) {
        if (item == null) return true;
        Material type = item.getType();
        return type == Material.AIR || "CAVE_AIR".equals(type.name()) || "VOID_AIR".equals(type.name());
    }

    private static boolean wouldShiftClickTouchProtectedSlot(Menu menu, Inventory top, ItemStack moving) {
        if (isAirOrEmpty(moving)) return false;
        int topSize = top.getSize();
        int remaining = moving.getAmount();

        // Pass 1: stack onto existing similar items
        for (int i = 0; i < topSize && remaining > 0; i++) {
            ItemStack existing = top.getItem(i);
            if (existing != null && existing.isSimilar(moving)) {
                int space = existing.getMaxStackSize() - existing.getAmount();
                if (space > 0) {
                    if (menu.isProtectedSlot(i)) {
                        return true;
                    }
                    remaining -= space;
                }
            }
        }

        // Pass 2: place remainder into first empty slot
        if (remaining > 0) {
            for (int i = 0; i < topSize; i++) {
                if (top.getItem(i) == null) {
                    return menu.isProtectedSlot(i);
                }
            }
        }
        return false;
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        Inventory top = getTopInventory(event);
        if (top == null) {
            return;
        }
        InventoryHolder holder = top.getHolder();
        if (!(holder instanceof Menu)) {
            return;
        }

        Menu menu = (Menu) holder;
        int topSize = top.getSize();
        if (menu.cancelAllClicks()) {
            for (int rawSlot : event.getRawSlots()) {
                if (rawSlot < topSize) {
                    event.setCancelled(true);
                    break;
                }
            }
        } else {
            for (int rawSlot : event.getRawSlots()) {
                if (rawSlot >= 0 && rawSlot < topSize && menu.isProtectedSlot(rawSlot)) {
                    event.setCancelled(true);
                    break;
                }
            }
        }
        menu.handleDrag(event);
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        Inventory top = getTopInventory(event);
        if (top == null) {
            return;
        }
        InventoryHolder holder = top.getHolder();
        if (holder instanceof Menu) {
            ((Menu) holder).handleClose(event);
        }
    }
}
