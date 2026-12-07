package com.fabian.xapi.menu;

import com.fabian.xapi.colors.TextUtil;
import com.fabian.xapi.scheduler.SchedulerUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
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
     * For semi-editable menus ({@link #cancelAllClicks()} == {@code false}), returns whether
     * the given top-inventory raw slot is a protected UI slot (buttons/borders) whose clicks,
     * drags, shift-clicks, and item collections should be cancelled automatically.
     */
    public boolean isProtectedSlot(int rawSlot) {
        return false;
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
        String title = TextUtil.translateColors(getTitle() != null ? getTitle() : "");
        try {
            this.inventory = Bukkit.createInventory(this, size, title);
        } catch (IllegalArgumentException e) {
            // Spigot/Bukkit 1.8.8 enforces a 32-character limit on chest titles
            String safeTitle = title.length() > 32 ? title.substring(0, 32) : title;
            if (safeTitle.endsWith("\u00a7") && safeTitle.length() > 1) {
                safeTitle = safeTitle.substring(0, safeTitle.length() - 1);
            }
            this.inventory = Bukkit.createInventory(this, size, safeTitle);
        }
        setMenuItems();
        player.openInventory(this.inventory);
    }

    public void refresh() {
        if (inventory == null) return;
        inventory.clear();
        setMenuItems();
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
                meta.setDisplayName(TextUtil.translateColors(name));
            }
            if (lore != null && !lore.isEmpty()) {
                List<String> coloredLore = new ArrayList<>(lore.size());
                for (String line : lore) {
                    coloredLore.add(TextUtil.translateColors(line));
                }
                meta.setLore(coloredLore);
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
