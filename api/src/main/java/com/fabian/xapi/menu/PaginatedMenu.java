package com.fabian.xapi.menu;

import com.fabian.xapi.utils.InventoryUtil;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Reusable paginated {@link Menu} base class with automatic content-slot mapping,
 * previous/next navigation buttons, and per-slot {@link Consumer} click callbacks.
 */
public abstract class PaginatedMenu extends Menu {

    protected int page = 0;
    private final Map<Integer, Consumer<InventoryClickEvent>> slotActions = new HashMap<>();
    private int[] customContentSlots;
    private Integer previousSlotOverride;
    private Integer nextSlotOverride;
    private ItemStack borderItem;
    private ItemStack previousButtonItem;
    private ItemStack nextButtonItem;
    private transient List<MenuItem> pendingEntries;

    public PaginatedMenu(Plugin plugin) {
        super(plugin);
    }

    public PaginatedMenu(Plugin plugin, Player viewer) {
        super(plugin, viewer);
    }

    /**
     * Represents an item placed on a page along with its optional click callback.
     */
    public static final class MenuItem {
        private final ItemStack item;
        private final Consumer<InventoryClickEvent> action;

        public MenuItem(ItemStack item, Consumer<InventoryClickEvent> action) {
            this.item = item;
            this.action = action;
        }

        public static MenuItem of(ItemStack item) {
            return new MenuItem(item, null);
        }

        public static MenuItem of(ItemStack item, Consumer<InventoryClickEvent> action) {
            return new MenuItem(item, action);
        }

        public ItemStack getItem() {
            return item;
        }

        public Consumer<InventoryClickEvent> getAction() {
            return action;
        }
    }

    /**
     * Supplies all items to be paginated across pages in order.
     */
    protected abstract List<MenuItem> getEntries();

    /**
     * Optional hook called before rendering page items (default fills border if {@link #getBorderItem()} is set).
     */
    protected void setDecorations() {
        ItemStack border = getBorderItem();
        if (border != null) {
            fillBorder(border);
        }
    }

    /**
     * Optional hook called after page items and navigation buttons have been placed.
     */
    protected void onAfterRender() {
    }

    /**
     * Optional fallback handler when a top-inventory slot without a registered callback is clicked.
     */
    protected void handleOtherClick(InventoryClickEvent event) {
    }

    /**
     * Override to {@code true} if {@link #getTitle()} embeds the current page number and needs
     * the inventory reopened when turning pages instead of an in-place {@link #refresh()}.
     */
    protected boolean reopenOnPageChange() {
        return false;
    }

    public void setItem(int slot, ItemStack item, Consumer<InventoryClickEvent> action) {
        super.setItem(slot, item);
        if (item != null && action != null && inventory != null && slot >= 0 && slot < inventory.getSize()) {
            slotActions.put(slot, action);
        } else {
            slotActions.remove(slot);
        }
    }

    @Override
    protected void setItem(int slot, ItemStack item) {
        super.setItem(slot, item);
        slotActions.remove(slot);
    }

    public void clearSlotActions() {
        slotActions.clear();
    }

    @Override
    public void setMenuItems() {
        slotActions.clear();
        if (inventory == null) {
            return;
        }

        setDecorations();

        List<MenuItem> entries = this.pendingEntries;
        this.pendingEntries = null;
        if (entries == null) {
            entries = getEntries();
        }
        if (entries == null) {
            entries = Collections.emptyList();
        }
        int[] contentSlots = getContentSlots();
        int perPage = Math.max(1, contentSlots.length);
        int totalPages = computeTotalPages(entries.size(), perPage);

        if (this.page < 0) {
            this.page = 0;
        } else if (this.page >= totalPages) {
            this.page = totalPages - 1;
        }

        int start = this.page * perPage;
        int end = Math.min(start + contentSlots.length, entries.size());
        for (int i = 0; i < end - start; i++) {
            MenuItem entry = entries.get(start + i);
            if (entry != null) {
                setItem(contentSlots[i], entry.getItem(), entry.getAction());
            }
        }

        int invSize = inventory.getSize();
        int prevSlot = getPreviousButtonSlot();
        int nextSlot = getNextButtonSlot();
        int displayPage = this.page + 1;

        if (this.page > 0 && prevSlot >= 0 && prevSlot < invSize) {
            ItemStack prevBtn = createPreviousButton(displayPage, totalPages);
            if (prevBtn != null) {
                setItem(prevSlot, prevBtn, new Consumer<InventoryClickEvent>() {
                    @Override
                    public void accept(InventoryClickEvent event) {
                        previousPage();
                    }
                });
            }
        }

        if (this.page + 1 < totalPages && nextSlot >= 0 && nextSlot < invSize) {
            ItemStack nextBtn = createNextButton(displayPage, totalPages);
            if (nextBtn != null) {
                setItem(nextSlot, nextBtn, new Consumer<InventoryClickEvent>() {
                    @Override
                    public void accept(InventoryClickEvent event) {
                        nextPage();
                    }
                });
            }
        }

        onAfterRender();
    }

    @Override
    public void handleClick(InventoryClickEvent event) {
        if (event == null) return;
        Consumer<InventoryClickEvent> action = slotActions.get(event.getRawSlot());
        if (action != null) {
            action.accept(event);
        } else {
            handleOtherClick(event);
        }
    }

    public int getPage() {
        return page;
    }

    public int getDisplayPage() {
        return page + 1;
    }

    public int getTotalPages() {
        List<MenuItem> entries = getEntries();
        int count = entries != null ? entries.size() : 0;
        int[] contentSlots = getContentSlots();
        int perPage = Math.max(1, contentSlots.length);
        return computeTotalPages(count, perPage);
    }

    public void setPage(int targetPage) {
        List<MenuItem> entries = getEntries();
        int count = entries != null ? entries.size() : 0;
        int perPage = Math.max(1, getContentSlots().length);
        int totalPages = computeTotalPages(count, perPage);
        int clamped = Math.max(0, Math.min(targetPage, totalPages - 1));
        if (clamped == this.page && inventory != null) {
            return;
        }
        this.page = clamped;
        onPageChanged(entries);
    }

    public boolean nextPage() {
        List<MenuItem> entries = getEntries();
        int count = entries != null ? entries.size() : 0;
        int perPage = Math.max(1, getContentSlots().length);
        int totalPages = computeTotalPages(count, perPage);
        if (this.page + 1 < totalPages) {
            this.page++;
            onPageChanged(entries);
            return true;
        }
        return false;
    }

    public boolean previousPage() {
        if (this.page > 0) {
            this.page--;
            onPageChanged(null);
            return true;
        }
        return false;
    }

    private void onPageChanged(List<MenuItem> preloadedEntries) {
        this.pendingEntries = preloadedEntries;
        if (reopenOnPageChange()) {
            Player active = resolveActivePlayer();
            if (active != null && active.isOnline()) {
                setSuppressNextClose(true);
                open(active);
                return;
            }
        }
        refresh();
    }

    private Player resolveActivePlayer() {
        if (viewer != null) {
            return viewer;
        }
        if (inventory != null) {
            try {
                for (HumanEntity entity : inventory.getViewers()) {
                    if (entity instanceof Player) {
                        return (Player) entity;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    protected void setContentSlots(int... slots) {
        this.customContentSlots = slots != null ? slots.clone() : null;
    }

    protected int[] getContentSlots() {
        if (customContentSlots != null && customContentSlots.length > 0) {
            return customContentSlots.clone();
        }
        int invSize = inventory != null ? inventory.getSize() : normalizePreviewSize(getSize());
        return defaultContentSlots(invSize);
    }

    protected void setPreviousButtonSlot(int slot) {
        this.previousSlotOverride = slot;
    }

    protected int getPreviousButtonSlot() {
        if (previousSlotOverride != null) {
            return previousSlotOverride;
        }
        int invSize = inventory != null ? inventory.getSize() : normalizePreviewSize(getSize());
        if (invSize <= 9) {
            return 0;
        }
        return invSize - 6;
    }

    protected void setNextButtonSlot(int slot) {
        this.nextSlotOverride = slot;
    }

    protected int getNextButtonSlot() {
        if (nextSlotOverride != null) {
            return nextSlotOverride;
        }
        int invSize = inventory != null ? inventory.getSize() : normalizePreviewSize(getSize());
        if (invSize <= 9) {
            return Math.max(0, invSize - 1);
        }
        return invSize - 4;
    }

    protected void setBorderItem(ItemStack borderItem) {
        this.borderItem = borderItem != null ? borderItem.clone() : null;
    }

    protected ItemStack getBorderItem() {
        return borderItem != null ? borderItem.clone() : null;
    }

    protected void setPreviousButtonItem(ItemStack item) {
        this.previousButtonItem = item != null ? item.clone() : null;
    }

    protected void setNextButtonItem(ItemStack item) {
        this.nextButtonItem = item != null ? item.clone() : null;
    }

    /**
     * Builds the "previous page" navigation button.
     *
     * @param currentPage 1-based current page number ({@link #getDisplayPage()})
     * @param totalPages  total page count (1-based)
     */
    protected ItemStack createPreviousButton(int currentPage, int totalPages) {
        if (previousButtonItem != null) {
            return previousButtonItem.clone();
        }
        int targetPage = Math.max(1, currentPage - 1);
        return InventoryUtil.builder("ARROW")
                .name("&ePrevious Page &7(" + targetPage + "/" + totalPages + ")")
                .build();
    }

    /**
     * Builds the "next page" navigation button.
     *
     * @param currentPage 1-based current page number ({@link #getDisplayPage()})
     * @param totalPages  total page count (1-based)
     */
    protected ItemStack createNextButton(int currentPage, int totalPages) {
        if (nextButtonItem != null) {
            return nextButtonItem.clone();
        }
        int targetPage = Math.min(totalPages, currentPage + 1);
        return InventoryUtil.builder("ARROW")
                .name("&eNext Page &7(" + targetPage + "/" + totalPages + ")")
                .build();
    }

    private static int computeTotalPages(int entryCount, int perPage) {
        if (entryCount <= 0) {
            return 1;
        }
        return (entryCount + perPage - 1) / perPage;
    }

    private static int normalizePreviewSize(int requested) {
        if (requested <= 9) return 9;
        if (requested >= 54) return 54;
        int rem = requested % 9;
        return rem == 0 ? requested : requested + (9 - rem);
    }

    private static int[] defaultContentSlots(int invSize) {
        int rows = Math.max(1, invSize / 9);
        if (rows >= 3) {
            int innerRows = rows - 2;
            int[] slots = new int[innerRows * 7];
            int idx = 0;
            for (int r = 1; r <= rows - 2; r++) {
                for (int c = 1; c <= 7; c++) {
                    slots[idx++] = r * 9 + c;
                }
            }
            return slots;
        }
        if (rows == 2) {
            int[] slots = new int[9];
            for (int i = 0; i < 9; i++) {
                slots[i] = i;
            }
            return slots;
        }
        // Single-row (9-slot) layout: slot 0 = previous, slots 1..7 = content, slot 8 = next
        return new int[]{1, 2, 3, 4, 5, 6, 7};
    }
}
