package com.fabian.xapi.utils;

import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

/**
 * Fluent cross-version {@link ItemStack} builder compatible across Spigot, Paper, and Folia
 * from MC 1.8.8 through 26.3+. Delegates display names, lores (disabling auto-italics),
 * multi-version materials, and Base64/player skull resolution to {@link InventoryUtil}.
 */
public class ItemBuilder {

    private static volatile Method setUnbreakableMethod;
    private static volatile boolean unbreakableChecked = false;
    private static volatile Method setGlintOverrideMethod;
    private static volatile boolean glintOverrideChecked = false;

    private final ItemStack item;
    private ItemMeta meta;
    private Enchantment fallbackGlowEnchantment;
    private boolean addedHideEnchantsForGlow = false;

    public ItemBuilder(Material material) {
        this(new ItemStack(material != null ? material : Material.STONE, 1));
    }

    public ItemBuilder(String materialSpec) {
        this(InventoryUtil.createItem(materialSpec, 1));
    }

    public ItemBuilder(ItemStack base) {
        this.item = base != null ? base.clone() : new ItemStack(Material.STONE, 1);
        this.meta = this.item.getItemMeta();
    }

    public static ItemBuilder of(Material material) {
        return new ItemBuilder(material);
    }

    public static ItemBuilder of(String materialSpec) {
        return new ItemBuilder(materialSpec);
    }

    public static ItemBuilder of(ItemStack item) {
        return new ItemBuilder(item);
    }

    public static ItemBuilder skull() {
        return new ItemBuilder(InventoryUtil.createHead());
    }

    public static ItemBuilder skull(String textureOrBase64) {
        return skull(textureOrBase64, true);
    }

    public static ItemBuilder skull(String textureOrBase64, boolean useCache) {
        return new ItemBuilder(InventoryUtil.createTexturedHead(textureOrBase64, useCache));
    }

    public static ItemBuilder skull(OfflinePlayer owner) {
        return skull(owner, true);
    }

    public static ItemBuilder skull(OfflinePlayer owner, boolean useCache) {
        return new ItemBuilder(InventoryUtil.createPlayerHead(owner, useCache));
    }

    public static ItemBuilder playerSkull(OfflinePlayer owner) {
        return playerSkull(owner, true);
    }

    public static ItemBuilder playerSkull(OfflinePlayer owner, boolean useCache) {
        return new ItemBuilder(InventoryUtil.createPlayerHead(owner, useCache));
    }

    public static ItemBuilder playerSkull(String playerName) {
        return playerSkull(playerName, true);
    }

    public static ItemBuilder playerSkull(String playerName, boolean useCache) {
        return new ItemBuilder(InventoryUtil.createPlayerHead(playerName, useCache));
    }

    public ItemBuilder amount(int amount) {
        item.setAmount(Math.max(1, amount));
        return this;
    }

    @SuppressWarnings("deprecation")
    public ItemBuilder durability(short durability) {
        if (meta != null) {
            item.setItemMeta(meta);
        }
        item.setDurability(durability);
        this.meta = item.getItemMeta();
        return this;
    }

    public ItemBuilder name(String displayName) {
        if (meta != null) {
            InventoryUtil.setDisplayName(meta, displayName);
        }
        return this;
    }

    public ItemBuilder lore(String... lines) {
        return lore(lines != null ? Arrays.asList(lines) : null);
    }

    public ItemBuilder lore(List<String> lines) {
        if (meta != null) {
            InventoryUtil.setLore(meta, lines);
        }
        return this;
    }

    public ItemBuilder addLore(String... extraLines) {
        if (meta == null || extraLines == null || extraLines.length == 0) {
            return this;
        }
        List<String> current = InventoryUtil.getLore(meta);
        current.addAll(Arrays.asList(extraLines));
        InventoryUtil.setLore(meta, current);
        return this;
    }

    public ItemBuilder enchant(Enchantment enchantment, int level) {
        if (meta != null && enchantment != null) {
            meta.addEnchant(enchantment, level, true);
        }
        return this;
    }

    public ItemBuilder flags(ItemFlag... flags) {
        if (meta != null && flags != null && flags.length > 0) {
            try {
                meta.addItemFlags(flags);
            } catch (Throwable ignored) {
            }
        }
        return this;
    }

    public ItemBuilder hideAttributes() {
        if (meta != null) {
            try {
                meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            } catch (Throwable ignored) {
            }
        }
        return this;
    }

    public ItemBuilder hideAllFlags() {
        if (meta != null) {
            try {
                meta.addItemFlags(ItemFlag.values());
            } catch (Throwable ignored) {
            }
        }
        return this;
    }

    public ItemBuilder glow() {
        return glow(true);
    }

    @SuppressWarnings("deprecation")
    public ItemBuilder glow(boolean enabled) {
        if (meta == null) return this;
        if (!glintOverrideChecked) {
            synchronized (ItemBuilder.class) {
                if (!glintOverrideChecked) {
                    try {
                        setGlintOverrideMethod = ItemMeta.class.getMethod("setEnchantmentGlintOverride", Boolean.class);
                    } catch (Throwable ignored) {
                        setGlintOverrideMethod = null;
                    } finally {
                        glintOverrideChecked = true;
                    }
                }
            }
        }
        if (setGlintOverrideMethod != null) {
            try {
                setGlintOverrideMethod.invoke(meta, enabled ? Boolean.TRUE : null);
                return this;
            } catch (Throwable ignored) {
            }
        }
        if (enabled) {
            Enchantment fallback = findGlowEnchantment();
            if (fallback != null) {
                if (!meta.hasEnchant(fallback)) {
                    meta.addEnchant(fallback, 1, true);
                    this.fallbackGlowEnchantment = fallback;
                }
                if (!meta.hasItemFlag(ItemFlag.HIDE_ENCHANTS)) {
                    flags(ItemFlag.HIDE_ENCHANTS);
                    this.addedHideEnchantsForGlow = true;
                }
            }
        } else {
            if (this.fallbackGlowEnchantment != null) {
                meta.removeEnchant(this.fallbackGlowEnchantment);
                this.fallbackGlowEnchantment = null;
            }
            if (this.addedHideEnchantsForGlow) {
                try {
                    meta.removeItemFlags(ItemFlag.HIDE_ENCHANTS);
                } catch (Throwable ignored) {
                }
                this.addedHideEnchantsForGlow = false;
            }
        }
        return this;
    }

    @SuppressWarnings("deprecation")
    private static Enchantment findGlowEnchantment() {
        for (String name : new String[]{"UNBREAKING", "DURABILITY", "LURE", "MENDING"}) {
            try {
                Enchantment ench = Enchantment.getByName(name);
                if (ench != null) return ench;
            } catch (Throwable ignored) {
            }
        }
        Enchantment[] all = Enchantment.values();
        return all.length > 0 ? all[0] : null;
    }

    public ItemBuilder customModelData(Integer data) {
        InventoryUtil.setCustomModelData(meta, data);
        return this;
    }

    public ItemBuilder unbreakable(boolean unbreakable) {
        if (meta == null) return this;
        if (!unbreakableChecked) {
            synchronized (ItemBuilder.class) {
                if (!unbreakableChecked) {
                    try {
                        setUnbreakableMethod = ItemMeta.class.getMethod("setUnbreakable", boolean.class);
                    } catch (Throwable ignored) {
                        setUnbreakableMethod = null;
                    } finally {
                        unbreakableChecked = true;
                    }
                }
            }
        }
        if (setUnbreakableMethod != null) {
            try {
                setUnbreakableMethod.invoke(meta, unbreakable);
                return this;
            } catch (Throwable ignored) {
            }
        }
        // Spigot 1.8.8 - 1.10.2 fallback via meta.spigot().setUnbreakable(boolean)
        try {
            Object spigot = meta.getClass().getMethod("spigot").invoke(meta);
            spigot.getClass().getMethod("setUnbreakable", boolean.class).invoke(spigot, unbreakable);
        } catch (Throwable ignored) {
        }
        return this;
    }

    public ItemBuilder skullTexture(String textureOrBase64) {
        if (meta != null) {
            item.setItemMeta(meta);
        }
        InventoryUtil.applySkullTexture(item, textureOrBase64);
        this.meta = item.getItemMeta();
        return this;
    }

    public ItemBuilder skullOwner(OfflinePlayer owner) {
        if (meta != null) {
            item.setItemMeta(meta);
        }
        InventoryUtil.applySkullOwner(item, owner);
        this.meta = item.getItemMeta();
        return this;
    }

    public ItemBuilder skullOwner(String playerName) {
        if (meta != null) {
            item.setItemMeta(meta);
        }
        InventoryUtil.applySkullOwner(item, playerName);
        this.meta = item.getItemMeta();
        return this;
    }

    public ItemStack build() {
        if (meta != null) {
            item.setItemMeta(meta);
        }
        return item.clone();
    }
}
