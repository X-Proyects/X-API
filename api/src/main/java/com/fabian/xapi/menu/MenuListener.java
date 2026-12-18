package com.fabian.xapi.menu;

import com.fabian.xapi.utils.InventoryUtil;
import org.bukkit.entity.Player;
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

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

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
    private final Map<UUID, Long> clickDebounceMap = new ConcurrentHashMap<>();

    public static synchronized void register(Plugin plugin) {
        if (plugin == null || !plugin.isEnabled()) return;
        if (registeredHost != null && registeredHost.isEnabled()) {
            return;
        }
        plugin.getServer().getPluginManager().registerEvents(new MenuListener(), plugin);
        registeredHost = plugin;
    }

    public static Inventory getTopInventory(InventoryEvent event) {
        return InventoryUtil.getTopInventory(event);
    }

    public static Inventory getOpenTopInventory(Player player) {
        return InventoryUtil.getOpenTopInventory(player);
    }

    public static ItemStack getViewCursor(InventoryEvent event) {
        return InventoryUtil.getViewCursor(event);
    }

    public static ItemStack getViewCursor(Player player) {
        return InventoryUtil.getViewCursor(player);
    }

    public static void setViewCursor(InventoryEvent event, ItemStack item) {
        InventoryUtil.setViewCursor(event, item);
    }

    public static void setViewCursor(Player player, ItemStack item) {
        InventoryUtil.setViewCursor(player, item);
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

        if (menu.isClickDebounceEnabled() && event.getWhoClicked() instanceof Player) {
            UUID uuid = event.getWhoClicked().getUniqueId();
            long now = System.currentTimeMillis();
            Long last = clickDebounceMap.get(uuid);
            long threshold = Math.max(0L, menu.getClickDebounceMillis());
            if (last != null && threshold > 0L && (now - last) < threshold) {
                event.setCancelled(true);
                return;
            }
            clickDebounceMap.put(uuid, now);
        }

        int topSize = top.getSize();
        int rawSlot = event.getRawSlot();
        Inventory clicked = getClickedInventory(event, top, rawSlot, topSize);

        if (menu.cancelAllClicks()) {
            if (!menu.allowBottomInventoryClicks()) {
                event.setCancelled(true);
            } else if (rawSlot < topSize || event.isShiftClick()) {
                event.setCancelled(true);
            } else if (event.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
                ItemStack cursor = event.getCursor();
                if (!InventoryUtil.isAir(cursor)) {
                    for (int i = 0; i < topSize; i++) {
                        ItemStack slotItem = top.getItem(i);
                        if (slotItem != null && slotItem.isSimilar(cursor)) {
                            event.setCancelled(true);
                            break;
                        }
                    }
                }
            }
        } else if (rawSlot >= 0 && rawSlot < topSize && menu.isProtectedSlot(rawSlot)) {
            event.setCancelled(true);
        } else if (event.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
            ItemStack cursor = event.getCursor();
            if (!InventoryUtil.isAir(cursor)) {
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
            if (rawSlot >= 0 && rawSlot < topSize) {
                return top;
            }
            return rawSlot >= topSize ? event.getWhoClicked().getInventory() : null;
        }
    }

    private static boolean wouldShiftClickTouchProtectedSlot(Menu menu, Inventory top, ItemStack moving) {
        if (InventoryUtil.isAir(moving)) return false;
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

        // Pass 2: vanilla places remainder into the very first empty slot; cancel if that slot is protected
        if (remaining > 0) {
            for (int i = 0; i < topSize; i++) {
                if (InventoryUtil.isAir(top.getItem(i))) {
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
            Menu menu = (Menu) holder;
            if (!menu.consumeSuppressClose()) {
                menu.handleClose(event);
            }
        }
        clickDebounceMap.remove(event.getPlayer().getUniqueId());
    }
}
