package com.fabian.xapi.menu;

import com.fabian.xapi.scheduler.SchedulerUtil;
import com.fabian.xapi.utils.InventoryUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

/**
 * Base class for GUI menus in X-Projects plugins.
 * Implements {@link InventoryHolder} for safe identification in {@link MenuListener}
 * and provides border/filler/item creation helpers.
 */
public abstract class Menu implements InventoryHolder {

    protected final Plugin plugin;
    protected final Player viewer;
    protected Inventory inventory;
    private volatile boolean suppressNextClose = false;

    public Menu(Plugin plugin) {
        this(plugin, null);
    }

    public Menu(Plugin plugin, Player viewer) {
        this.plugin = plugin;
        this.viewer = viewer;
    }

    public abstract String getTitle();

    public abstract int getSize();

    public abstract void setMenuItems();

    public abstract void handleClick(InventoryClickEvent event);

    public void handleClose(InventoryCloseEvent event) {
        // Optional override
    }

    public void handleDrag(InventoryDragEvent event) {
        // Optional override
    }

    /**
     * Whether clicks inside the menu (and top-inventory drags) should be cancelled automatically.
     */
    public boolean cancelAllClicks() {
        return true;
    }

    /**
     * When {@link #cancelAllClicks()} is {@code true}, returns whether clicks strictly inside
     * the player's own bottom inventory should still be allowed (while still blocking
     * shift-clicks and item collections into the menu). Defaults to {@code false}.
     */
    public boolean allowBottomInventoryClicks() {
        return false;
    }

    /**
     * For semi-editable menus ({@link #cancelAllClicks()} == {@code false}), returns whether
     * the given top-inventory raw slot is a protected UI slot (buttons/borders) whose clicks,
     * drags, shift-clicks, and item collections should be cancelled automatically.
     */
    public boolean isProtectedSlot(int rawSlot) {
        return false;
    }

    /**
     * Whether client click debouncing / anti-dupe protection is enabled.
     * When enabled, rapid clicks faster than {@link #getClickDebounceMillis()} are cancelled.
     */
    public boolean isClickDebounceEnabled() {
        return true;
    }

    /**
     * Minimum interval in milliseconds between clicks allowed from the same player in this menu.
     * Defaults to 150ms.
     */
    public long getClickDebounceMillis() {
        return 150L;
    }

    public void open() {
        if (viewer != null) {
            open(viewer);
        }
    }

    public void open(Player player) {
        if (player == null) return;
        MenuListener.register(plugin);

        if (plugin != null && (SchedulerUtil.isFolia() || !Bukkit.isPrimaryThread())) {
            SchedulerUtil.runEntity(plugin, player, () -> {
                if (player.isOnline()) {
                    buildAndOpenInventory(player);
                }
            });
        } else {
            buildAndOpenInventory(player);
        }
    }

    private void buildAndOpenInventory(Player player) {
        int size = normalizeSize(getSize());
        String title = getTitle() != null ? getTitle() : "";
        this.inventory = InventoryUtil.createInventory(this, size, title);
        setMenuItems();
        try {
            player.openInventory(this.inventory);
        } finally {
            this.suppressNextClose = false;
        }
    }

    protected void setSuppressNextClose(boolean suppress) {
        this.suppressNextClose = suppress;
    }

    boolean consumeSuppressClose() {
        if (this.suppressNextClose) {
            this.suppressNextClose = false;
            return true;
        }
        return false;
    }

    private static volatile Method isOwnedByRegionMethod;
    private static volatile boolean isOwnedChecked = false;

    public void refresh() {
        if (inventory == null) return;
        Player target = this.viewer;
        if (target == null) {
            try {
                if (!inventory.getViewers().isEmpty()) {
                    HumanEntity first = inventory.getViewers().get(0);
                    if (first instanceof Player) {
                        target = (Player) first;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (plugin != null) {
            if (SchedulerUtil.isFolia()) {
                if (target != null) {
                    if (isOwnedByCurrentRegion(target)) {
                        doRefresh();
                    } else {
                        Player finalTarget = target;
                        SchedulerUtil.runEntity(plugin, finalTarget, () -> {
                            if (finalTarget.isOnline()) {
                                doRefresh();
                            }
                        });
                    }
                } else {
                    SchedulerUtil.runTask(plugin, this::doRefresh);
                }
                return;
            }
            if (!Bukkit.isPrimaryThread()) {
                SchedulerUtil.runTask(plugin, this::doRefresh);
                return;
            }
        }
        doRefresh();
    }

    private void doRefresh() {
        if (inventory == null) return;
        inventory.clear();
        setMenuItems();
    }

    private static boolean isOwnedByCurrentRegion(Entity entity) {
        if (!isOwnedChecked) {
            synchronized (Menu.class) {
                if (!isOwnedChecked) {
                    try {
                        isOwnedByRegionMethod = Bukkit.class.getMethod("isOwnedByCurrentRegion", Entity.class);
                    } catch (Throwable ignored) {
                        isOwnedByRegionMethod = null;
                    } finally {
                        isOwnedChecked = true;
                    }
                }
            }
        }
        if (isOwnedByRegionMethod != null) {
            try {
                Object res = isOwnedByRegionMethod.invoke(null, entity);
                return res instanceof Boolean && (Boolean) res;
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public Plugin getPlugin() {
        return plugin;
    }

    public Player getViewer() {
        return viewer;
    }

    protected void setItem(int slot, ItemStack item) {
        if (inventory != null && slot >= 0 && slot < inventory.getSize()) {
            inventory.setItem(slot, item);
        }
    }

    protected void fillBorder(ItemStack filler) {
        if (inventory == null || filler == null) return;
        int size = inventory.getSize();
        int rows = size / 9;
        for (int slot = 0; slot < size; slot++) {
            int row = slot / 9;
            int col = slot % 9;
            if (row == 0 || row == rows - 1 || col == 0 || col == 8) {
                if (inventory.getItem(slot) == null) {
                    inventory.setItem(slot, filler);
                }
            }
        }
    }

    protected void fillEmpty(ItemStack filler) {
        if (inventory == null || filler == null) return;
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            if (inventory.getItem(slot) == null) {
                inventory.setItem(slot, filler);
            }
        }
    }

    protected ItemStack createItem(Material material, String name, String... lore) {
        return createItem(material, name, lore != null ? Arrays.asList(lore) : null);
    }

    protected ItemStack createItem(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material != null ? material : Material.STONE);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            if (name != null) {
                InventoryUtil.setDisplayName(meta, name);
            }
            if (lore != null && !lore.isEmpty()) {
                InventoryUtil.setLore(meta, lore);
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    private static int normalizeSize(int requested) {
        if (requested <= 9) return 9;
        if (requested >= 54) return 54;
        int rem = requested % 9;
        return rem == 0 ? requested : requested + (9 - rem);
    }
}
