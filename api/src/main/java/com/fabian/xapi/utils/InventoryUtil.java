package com.fabian.xapi.utils;

import com.fabian.xapi.colors.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
    private static volatile Method setCustomModelDataMethod;
    private static volatile boolean customModelDataChecked = false;
    private static volatile Method setOwningPlayerMethod;
    private static volatile boolean owningPlayerChecked = false;

    private static final int MAX_SKULL_CACHE_SIZE = 512;
    private static final Map<String, ItemStack> SKULL_CACHE = new ConcurrentHashMap<>();
    private static final Pattern SKIN_URL_PATTERN = Pattern.compile("\"url\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern TEXTURE_HASH_PATTERN = Pattern.compile("^[0-9a-fA-F]{32,128}$");
    private static final Pattern LEGACY_SPEC_PATTERN = Pattern.compile("^([A-Z0-9_]+):(\\d+)$");

    private static final Map<String, LegacyMaterialSpec> MODERN_TO_LEGACY = buildModernToLegacyMap();
    private static final Map<String, String> LEGACY_TO_MODERN = buildLegacyToModernMap();
    private static final Map<String, String[]> MATERIAL_FALLBACKS = buildMaterialFallbacks();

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

    // =========================================================================
    //  Multi-Version Material & ItemMeta Helpers (1.8.8 - 26.3+)
    // =========================================================================

    public static ItemBuilder builder(Material material) {
        return ItemBuilder.of(material);
    }

    public static ItemBuilder builder(String materialSpec) {
        return ItemBuilder.of(materialSpec);
    }

    public static ItemBuilder builder(ItemStack base) {
        return ItemBuilder.of(base);
    }

    /**
     * Resolves a {@link Material} across 1.8.8–26.3+ material renames (with optional {@code :data} suffix).
     */
    public static Material matchMaterial(String materialSpec) {
        ItemStack probe = createItem(materialSpec, 1, null);
        return probe != null ? probe.getType() : null;
    }

    public static ItemStack createItem(String materialSpec) {
        return createItem(materialSpec, 1);
    }

    public static ItemStack createItem(String materialSpec, int amount) {
        return createItem(materialSpec, amount, Material.STONE);
    }

    @SuppressWarnings("deprecation")
    public static ItemStack createItem(String materialSpec, int amount, Material fallback) {
        int safeAmount = Math.max(1, amount);
        if (materialSpec != null && !materialSpec.trim().isEmpty()) {
            String normalized = materialSpec.trim()
                    .toUpperCase(Locale.ROOT)
                    .replace('-', '_')
                    .replace(' ', '_');
            if (normalized.startsWith("MINECRAFT:")) {
                normalized = normalized.substring("MINECRAFT:".length());
            }

            Short explicitData = null;
            Matcher m = LEGACY_SPEC_PATTERN.matcher(normalized);
            if (m.matches()) {
                normalized = m.group(1);
                try {
                    explicitData = Short.parseShort(m.group(2));
                } catch (NumberFormatException ignored) {
                }
            }

            // 1. If legacy spec with data (e.g. STAINED_GLASS_PANE:15 or SKULL_ITEM:3), try modern name first
            if (explicitData != null) {
                String modernName = LEGACY_TO_MODERN.get(normalized + ":" + explicitData);
                if (modernName != null) {
                    Material modernMat = Material.matchMaterial(modernName);
                    if (modernMat != null) {
                        return new ItemStack(modernMat, safeAmount);
                    }
                }
            }

            // 2. Direct lookup (with explicit legacy data on 1.8-1.12 if present)
            Material direct = Material.matchMaterial(normalized);
            if (direct != null) {
                if (explicitData != null && explicitData != 0) {
                    return new ItemStack(direct, safeAmount, explicitData);
                }
                return new ItemStack(direct, safeAmount);
            }

            // 3. Modern name -> legacy Material + durability (for 1.8.8-1.12.2 servers)
            LegacyMaterialSpec legacySpec = MODERN_TO_LEGACY.get(normalized);
            if (legacySpec != null) {
                Material legacyMat = Material.matchMaterial(legacySpec.material);
                if (legacyMat != null) {
                    return legacySpec.data != 0
                            ? new ItemStack(legacyMat, safeAmount, legacySpec.data)
                            : new ItemStack(legacyMat, safeAmount);
                }
            }

            // 4. Alternative cross-version names (e.g. SHORT_GRASS <-> GRASS, OAK_SIGN <-> SIGN)
            String[] fallbacks = MATERIAL_FALLBACKS.get(normalized);
            if (fallbacks != null) {
                for (String alt : fallbacks) {
                    Material altMat = Material.matchMaterial(alt);
                    if (altMat != null) {
                        return new ItemStack(altMat, safeAmount);
                    }
                }
            }

            // 5. Try Bukkit LEGACY_<name> lookup only as last resort
            try {
                Material legacyEnum = Material.matchMaterial(normalized, true);
                if (legacyEnum != null) {
                    return (explicitData != null && explicitData != 0)
                            ? new ItemStack(legacyEnum, safeAmount, explicitData)
                            : new ItemStack(legacyEnum, safeAmount);
                }
            } catch (Throwable ignored) {
            }
        }
        return fallback != null ? new ItemStack(fallback, safeAmount) : null;
    }

    @SuppressWarnings("deprecation")
    public static ItemStack createItem(Material material, int amount, short legacyData) {
        Material safeMat = material != null ? material : Material.STONE;
        int safeAmount = Math.max(1, amount);
        return legacyData != 0
                ? new ItemStack(safeMat, safeAmount, legacyData)
                : new ItemStack(safeMat, safeAmount);
    }

    public static void setCustomModelData(ItemMeta meta, Integer data) {
        if (meta == null) return;
        if (!customModelDataChecked) {
            synchronized (InventoryUtil.class) {
                if (!customModelDataChecked) {
                    try {
                        setCustomModelDataMethod = ItemMeta.class.getMethod("setCustomModelData", Integer.class);
                    } catch (Throwable ignored) {
                        setCustomModelDataMethod = null;
                    } finally {
                        customModelDataChecked = true;
                    }
                }
            }
        }
        if (setCustomModelDataMethod != null) {
            try {
                setCustomModelDataMethod.invoke(meta, data);
            } catch (Throwable ignored) {
            }
        }
    }

    // =========================================================================
    //  Multi-Version Player Head & Base64 Texture Helpers (1.8.8 - 26.3+)
    // =========================================================================

    /**
     * Creates a base player head {@link ItemStack} ({@code PLAYER_HEAD} on 1.13+, {@code SKULL_ITEM:3} on 1.8–1.12).
     */
    @SuppressWarnings("deprecation")
    public static ItemStack createHead() {
        Material head = Material.matchMaterial("PLAYER_HEAD");
        if (head != null) {
            return new ItemStack(head, 1);
        }
        Material legacyHead = Material.matchMaterial("SKULL_ITEM");
        if (legacyHead != null) {
            return new ItemStack(legacyHead, 1, (short) 3);
        }
        return new ItemStack(Material.STONE, 1);
    }

    public static ItemStack createTexturedHead(String textureOrBase64) {
        return createTexturedHead(textureOrBase64, true);
    }

    public static ItemStack createTexturedHead(String textureOrBase64, boolean useCache) {
        String normalizedBase64 = normalizeToBase64(textureOrBase64);
        if (normalizedBase64 == null) {
            return createHead();
        }
        String cacheKey = "b64:" + normalizedBase64;
        if (useCache) {
            ItemStack cached = SKULL_CACHE.get(cacheKey);
            if (cached != null) {
                return cached.clone();
            }
        }
        ItemStack head = createHead();
        applySkullTexture(head, normalizedBase64);
        if (useCache) {
            cacheSkull(cacheKey, head);
        }
        return head;
    }

    public static ItemStack createPlayerHead(OfflinePlayer owner) {
        return createPlayerHead(owner, true);
    }

    public static ItemStack createPlayerHead(OfflinePlayer owner, boolean useCache) {
        if (owner == null) {
            return createHead();
        }
        String cacheKey = "uuid:" + owner.getUniqueId();
        if (useCache) {
            ItemStack cached = SKULL_CACHE.get(cacheKey);
            if (cached != null) {
                return cached.clone();
            }
        }
        ItemStack head = createHead();
        applySkullOwner(head, owner);
        if (useCache) {
            cacheSkull(cacheKey, head);
        }
        return head;
    }

    public static ItemStack createPlayerHead(String playerName) {
        return createPlayerHead(playerName, true);
    }

    public static ItemStack createPlayerHead(String playerName, boolean useCache) {
        if (playerName == null || playerName.trim().isEmpty()) {
            return createHead();
        }
        String trimmed = playerName.trim();
        String cacheKey = "name:" + trimmed.toLowerCase(Locale.ROOT);
        if (useCache) {
            ItemStack cached = SKULL_CACHE.get(cacheKey);
            if (cached != null) {
                return cached.clone();
            }
        }
        ItemStack head = createHead();
        applySkullOwner(head, trimmed);
        if (useCache) {
            cacheSkull(cacheKey, head);
        }
        return head;
    }

    public static boolean applySkullTexture(ItemStack item, String textureOrBase64) {
        if (item == null) return false;
        ItemMeta meta = item.getItemMeta();
        if (!(meta instanceof SkullMeta)) return false;
        String base64 = normalizeToBase64(textureOrBase64);
        if (base64 == null) return false;
        boolean applied = SkullSupport.applyTexture((SkullMeta) meta, base64);
        if (applied) {
            item.setItemMeta(meta);
        }
        return applied;
    }

    public static boolean applySkullOwner(ItemStack item, OfflinePlayer owner) {
        if (item == null || owner == null) return false;
        ItemMeta meta = item.getItemMeta();
        if (!(meta instanceof SkullMeta)) return false;
        boolean applied = applySkullOwnerMeta((SkullMeta) meta, owner);
        if (applied) {
            item.setItemMeta(meta);
        }
        return applied;
    }

    @SuppressWarnings("deprecation")
    public static boolean applySkullOwner(ItemStack item, String playerName) {
        if (item == null || playerName == null || playerName.trim().isEmpty()) return false;
        ItemMeta meta = item.getItemMeta();
        if (!(meta instanceof SkullMeta)) return false;
        SkullMeta skull = (SkullMeta) meta;
        Player online = Bukkit.getPlayerExact(playerName.trim());
        boolean applied;
        if (online != null) {
            applied = applySkullOwnerMeta(skull, online);
        } else {
            applied = skull.setOwner(playerName.trim());
        }
        item.setItemMeta(skull);
        return applied;
    }

    @SuppressWarnings("deprecation")
    private static boolean applySkullOwnerMeta(SkullMeta meta, OfflinePlayer owner) {
        if (!owningPlayerChecked) {
            synchronized (InventoryUtil.class) {
                if (!owningPlayerChecked) {
                    try {
                        setOwningPlayerMethod = SkullMeta.class.getMethod("setOwningPlayer", OfflinePlayer.class);
                    } catch (Throwable ignored) {
                        setOwningPlayerMethod = null;
                    } finally {
                        owningPlayerChecked = true;
                    }
                }
            }
        }
        if (setOwningPlayerMethod != null) {
            try {
                Object res = setOwningPlayerMethod.invoke(meta, owner);
                return !(res instanceof Boolean) || (Boolean) res;
            } catch (Throwable ignored) {
            }
        }
        String name = owner.getName();
        return name != null && meta.setOwner(name);
    }

    public static void clearSkullCache() {
        SKULL_CACHE.clear();
    }

    private static void cacheSkull(String key, ItemStack item) {
        if (SKULL_CACHE.size() >= MAX_SKULL_CACHE_SIZE) {
            SKULL_CACHE.clear();
        }
        SKULL_CACHE.put(key, item.clone());
    }

    private static String normalizeToBase64(String input) {
        if (input == null) return null;
        String trimmed = input.trim();
        if (trimmed.isEmpty()) return null;

        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            String json = "{\"textures\":{\"SKIN\":{\"url\":\"" + trimmed + "\"}}}";
            return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        }
        if (TEXTURE_HASH_PATTERN.matcher(trimmed).matches()) {
            String json = "{\"textures\":{\"SKIN\":{\"url\":\"https://textures.minecraft.net/texture/" + trimmed + "\"}}}";
            return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        }
        return trimmed;
    }

    private static final class SkullSupport {
        private static final Method PAPER_CREATE_PROFILE = findMethod(Bukkit.class, "createProfile", UUID.class, String.class);
        private static final Class<?> PAPER_PROFILE_CLASS = findClass("com.destroystokyo.paper.profile.PlayerProfile");
        private static final Class<?> PAPER_PROPERTY_CLASS = findClass("com.destroystokyo.paper.profile.ProfileProperty");
        private static final Method PAPER_SET_PROPERTY = findMethod(PAPER_PROFILE_CLASS, "setProperty", PAPER_PROPERTY_CLASS);
        private static final Method META_SET_PAPER_PROFILE = findMethod(SkullMeta.class, "setPlayerProfile", PAPER_PROFILE_CLASS);

        private static final Method SPIGOT_CREATE_PROFILE = findMethod(Bukkit.class, "createPlayerProfile", UUID.class);
        private static final Class<?> SPIGOT_PROFILE_CLASS = findClass("org.bukkit.profile.PlayerProfile");
        private static final Method SPIGOT_GET_TEXTURES = findMethod(SPIGOT_PROFILE_CLASS, "getTextures");
        private static final Method SPIGOT_SET_TEXTURES = findMethod(SPIGOT_PROFILE_CLASS, "setTextures", findClass("org.bukkit.profile.PlayerTextures"));
        private static final Method TEXTURES_SET_SKIN = findMethod(findClass("org.bukkit.profile.PlayerTextures"), "setSkin", URL.class);
        private static final Method META_SET_OWNER_PROFILE = findMethod(SkullMeta.class, "setOwnerProfile", SPIGOT_PROFILE_CLASS);

        private static Class<?> findClass(String name) {
            try {
                return Class.forName(name);
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static Method findMethod(Class<?> owner, String name, Class<?>... params) {
            if (owner == null) return null;
            for (Class<?> p : params) {
                if (p == null) return null;
            }
            try {
                return owner.getMethod(name, params);
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static boolean applyTexture(SkullMeta meta, String base64) {
            UUID id = UUID.nameUUIDFromBytes(("xapi-skull:" + base64).getBytes(StandardCharsets.UTF_8));

            // 1. Paper PlayerProfile API (1.12.2 - 26.3+, Folia-safe, zero NMS)
            if (PAPER_CREATE_PROFILE != null && PAPER_PROPERTY_CLASS != null
                    && PAPER_SET_PROPERTY != null && META_SET_PAPER_PROFILE != null) {
                try {
                    Object profile = PAPER_CREATE_PROFILE.invoke(null, id, null);
                    Constructor<?> propCtor = PAPER_PROPERTY_CLASS.getConstructor(String.class, String.class);
                    Object prop = propCtor.newInstance("textures", base64);
                    PAPER_SET_PROPERTY.invoke(profile, prop);
                    META_SET_PAPER_PROFILE.invoke(meta, profile);
                    return true;
                } catch (Throwable ignored) {
                }
            }

            // 2. Spigot PlayerProfile API (1.18.1 - 26.3+)
            if (SPIGOT_CREATE_PROFILE != null && SPIGOT_GET_TEXTURES != null
                    && SPIGOT_SET_TEXTURES != null && TEXTURES_SET_SKIN != null && META_SET_OWNER_PROFILE != null) {
                try {
                    String skinUrl = extractSkinUrl(base64);
                    if (skinUrl != null) {
                        Object profile = SPIGOT_CREATE_PROFILE.invoke(null, id);
                        Object textures = SPIGOT_GET_TEXTURES.invoke(profile);
                        TEXTURES_SET_SKIN.invoke(textures, new URL(skinUrl));
                        SPIGOT_SET_TEXTURES.invoke(profile, textures);
                        META_SET_OWNER_PROFILE.invoke(meta, profile);
                        return true;
                    }
                } catch (Throwable ignored) {
                }
            }

            // 3. Authlib GameProfile reflection fallback (1.8.8 - 1.20.4)
            try {
                Class<?> gameProfileClass = Class.forName("com.mojang.authlib.GameProfile");
                Class<?> propertyClass = Class.forName("com.mojang.authlib.properties.Property");
                Object profile = gameProfileClass.getConstructor(UUID.class, String.class).newInstance(id, "");
                Object properties = gameProfileClass.getMethod("getProperties").invoke(profile);
                Object property = propertyClass.getConstructor(String.class, String.class).newInstance("textures", base64);
                Method putMethod = properties.getClass().getMethod("put", Object.class, Object.class);
                putMethod.invoke(properties, "textures", property);

                try {
                    Method setProfile = meta.getClass().getDeclaredMethod("setProfile", gameProfileClass);
                    setProfile.setAccessible(true);
                    setProfile.invoke(meta, profile);
                    return true;
                } catch (Throwable ignored) {
                }

                Field profileField = meta.getClass().getDeclaredField("profile");
                profileField.setAccessible(true);
                profileField.set(meta, profile);
                return true;
            } catch (Throwable ignored) {
                return false;
            }
        }

        private static String extractSkinUrl(String base64) {
            try {
                byte[] decoded = Base64.getDecoder().decode(base64);
                String json = new String(decoded, StandardCharsets.UTF_8);
                Matcher m = SKIN_URL_PATTERN.matcher(json);
                if (m.find()) {
                    return m.group(1);
                }
            } catch (Throwable ignored) {
            }
            return null;
        }
    }

    private static final class LegacyMaterialSpec {
        final String material;
        final short data;

        LegacyMaterialSpec(String material, int data) {
            this.material = material;
            this.data = (short) data;
        }
    }

    private static Map<String, LegacyMaterialSpec> buildModernToLegacyMap() {
        Map<String, LegacyMaterialSpec> map = new HashMap<>();
        String[] colors = {
                "WHITE", "ORANGE", "MAGENTA", "LIGHT_BLUE", "YELLOW", "LIME", "PINK", "GRAY",
                "LIGHT_GRAY", "CYAN", "PURPLE", "BLUE", "BROWN", "GREEN", "RED", "BLACK"
        };
        for (int i = 0; i < colors.length; i++) {
            String c = colors[i];
            map.put(c + "_WOOL", new LegacyMaterialSpec("WOOL", i));
            map.put(c + "_STAINED_GLASS", new LegacyMaterialSpec("STAINED_GLASS", i));
            map.put(c + "_STAINED_GLASS_PANE", new LegacyMaterialSpec("STAINED_GLASS_PANE", i));
            map.put(c + "_TERRACOTTA", new LegacyMaterialSpec("STAINED_CLAY", i));
            map.put(c + "_CARPET", new LegacyMaterialSpec("CARPET", i));
            map.put(c + "_BED", new LegacyMaterialSpec("BED", i));
            map.put(c + "_CONCRETE", new LegacyMaterialSpec("CONCRETE", i));
            map.put(c + "_CONCRETE_POWDER", new LegacyMaterialSpec("CONCRETE_POWDER", i));
            map.put(c + "_DYE", new LegacyMaterialSpec("INK_SACK", 15 - i));
            map.put(c + "_BANNER", new LegacyMaterialSpec("BANNER", 15 - i));
        }
        map.put("PLAYER_HEAD", new LegacyMaterialSpec("SKULL_ITEM", 3));
        map.put("SKELETON_SKULL", new LegacyMaterialSpec("SKULL_ITEM", 0));
        map.put("WITHER_SKELETON_SKULL", new LegacyMaterialSpec("SKULL_ITEM", 1));
        map.put("ZOMBIE_HEAD", new LegacyMaterialSpec("SKULL_ITEM", 2));
        map.put("CREEPER_HEAD", new LegacyMaterialSpec("SKULL_ITEM", 4));
        map.put("DRAGON_HEAD", new LegacyMaterialSpec("SKULL_ITEM", 5));
        map.put("CHARCOAL", new LegacyMaterialSpec("COAL", 1));
        map.put("ENCHANTED_GOLDEN_APPLE", new LegacyMaterialSpec("GOLDEN_APPLE", 1));
        map.put("COARSE_DIRT", new LegacyMaterialSpec("DIRT", 1));
        map.put("PODZOL", new LegacyMaterialSpec("DIRT", 2));
        map.put("OAK_PLANKS", new LegacyMaterialSpec("WOOD", 0));
        map.put("SPRUCE_PLANKS", new LegacyMaterialSpec("WOOD", 1));
        map.put("BIRCH_PLANKS", new LegacyMaterialSpec("WOOD", 2));
        map.put("JUNGLE_PLANKS", new LegacyMaterialSpec("WOOD", 3));
        map.put("ACACIA_PLANKS", new LegacyMaterialSpec("WOOD", 4));
        map.put("DARK_OAK_PLANKS", new LegacyMaterialSpec("WOOD", 5));
        map.put("OAK_LOG", new LegacyMaterialSpec("LOG", 0));
        map.put("OAK_SAPLING", new LegacyMaterialSpec("SAPLING", 0));
        map.put("OAK_SIGN", new LegacyMaterialSpec("SIGN", 0));
        map.put("OAK_DOOR", new LegacyMaterialSpec("WOOD_DOOR", 0));
        map.put("OAK_BOAT", new LegacyMaterialSpec("BOAT", 0));
        map.put("OAK_FENCE", new LegacyMaterialSpec("FENCE", 0));
        map.put("CLOCK", new LegacyMaterialSpec("WATCH", 0));
        map.put("CRAFTING_TABLE", new LegacyMaterialSpec("WORKBENCH", 0));
        map.put("ENCHANTING_TABLE", new LegacyMaterialSpec("ENCHANTMENT_TABLE", 0));
        map.put("ENDER_EYE", new LegacyMaterialSpec("EYE_OF_ENDER", 0));
        map.put("EXPERIENCE_BOTTLE", new LegacyMaterialSpec("EXP_BOTTLE", 0));
        map.put("FIREWORK_ROCKET", new LegacyMaterialSpec("FIREWORK", 0));
        map.put("FIRE_CHARGE", new LegacyMaterialSpec("FIREBALL", 0));
        map.put("GUNPOWDER", new LegacyMaterialSpec("SULPHUR", 0));
        map.put("WRITABLE_BOOK", new LegacyMaterialSpec("BOOK_AND_QUILL", 0));
        map.put("MAP", new LegacyMaterialSpec("EMPTY_MAP", 0));
        map.put("FILLED_MAP", new LegacyMaterialSpec("MAP", 0));
        map.put("GRASS_BLOCK", new LegacyMaterialSpec("GRASS", 0));
        map.put("SHORT_GRASS", new LegacyMaterialSpec("LONG_GRASS", 1));
        map.put("FERN", new LegacyMaterialSpec("LONG_GRASS", 2));
        map.put("SPAWNER", new LegacyMaterialSpec("MOB_SPAWNER", 0));
        map.put("IRON_BARS", new LegacyMaterialSpec("IRON_FENCE", 0));
        map.put("STONE_BRICKS", new LegacyMaterialSpec("SMOOTH_BRICK", 0));
        map.put("CHISELED_STONE_BRICKS", new LegacyMaterialSpec("SMOOTH_BRICK", 3));
        map.put("END_STONE", new LegacyMaterialSpec("ENDER_STONE", 0));
        map.put("NETHER_WART", new LegacyMaterialSpec("NETHER_STALK", 0));
        map.put("SUGAR_CANE", new LegacyMaterialSpec("SUGAR_CANE", 0));
        map.put("LILY_PAD", new LegacyMaterialSpec("WATER_LILY", 0));
        map.put("PORKCHOP", new LegacyMaterialSpec("PORK", 0));
        map.put("COOKED_PORKCHOP", new LegacyMaterialSpec("GRILLED_PORK", 0));
        map.put("CHEST_MINECART", new LegacyMaterialSpec("STORAGE_MINECART", 0));
        map.put("FURNACE_MINECART", new LegacyMaterialSpec("POWERED_MINECART", 0));
        map.put("TNT_MINECART", new LegacyMaterialSpec("EXPLOSIVE_MINECART", 0));
        map.put("TOTEM_OF_UNDYING", new LegacyMaterialSpec("TOTEM", 0));
        map.put("SHULKER_BOX", new LegacyMaterialSpec("PURPLE_SHULKER_BOX", 0));
        return Collections.unmodifiableMap(map);
    }

    private static Map<String, String> buildLegacyToModernMap() {
        Map<String, String> map = new HashMap<>();
        for (Map.Entry<String, LegacyMaterialSpec> entry : MODERN_TO_LEGACY.entrySet()) {
            LegacyMaterialSpec spec = entry.getValue();
            map.putIfAbsent(spec.material + ":" + spec.data, entry.getKey());
        }
        return Collections.unmodifiableMap(map);
    }

    private static Map<String, String[]> buildMaterialFallbacks() {
        Map<String, String[]> map = new HashMap<>();
        map.put("OAK_SIGN", new String[]{"SIGN"});
        map.put("SIGN", new String[]{"OAK_SIGN"});
        map.put("SHORT_GRASS", new String[]{"GRASS", "LONG_GRASS"});
        map.put("GRASS", new String[]{"SHORT_GRASS", "GRASS_BLOCK"});
        map.put("GRASS_BLOCK", new String[]{"GRASS"});
        map.put("CLOCK", new String[]{"WATCH"});
        map.put("WATCH", new String[]{"CLOCK"});
        map.put("CRAFTING_TABLE", new String[]{"WORKBENCH"});
        map.put("WORKBENCH", new String[]{"CRAFTING_TABLE"});
        map.put("ENCHANTING_TABLE", new String[]{"ENCHANTMENT_TABLE"});
        map.put("ENCHANTMENT_TABLE", new String[]{"ENCHANTING_TABLE"});
        map.put("ENDER_EYE", new String[]{"EYE_OF_ENDER"});
        map.put("EYE_OF_ENDER", new String[]{"ENDER_EYE"});
        map.put("EXPERIENCE_BOTTLE", new String[]{"EXP_BOTTLE"});
        map.put("EXP_BOTTLE", new String[]{"EXPERIENCE_BOTTLE"});
        map.put("FIREWORK_ROCKET", new String[]{"FIREWORK"});
        map.put("FIREWORK", new String[]{"FIREWORK_ROCKET"});
        map.put("TOTEM_OF_UNDYING", new String[]{"TOTEM"});
        map.put("TOTEM", new String[]{"TOTEM_OF_UNDYING"});
        map.put("SPAWNER", new String[]{"MOB_SPAWNER"});
        map.put("MOB_SPAWNER", new String[]{"SPAWNER"});
        map.put("LILY_PAD", new String[]{"WATER_LILY"});
        map.put("WATER_LILY", new String[]{"LILY_PAD"});
        map.put("INK_SACK", new String[]{"INK_SAC"});
        map.put("INK_SAC", new String[]{"INK_SACK"});
        map.put("WOOD_DOOR", new String[]{"OAK_DOOR"});
        map.put("IRON_FENCE", new String[]{"IRON_BARS"});
        map.put("STORAGE_MINECART", new String[]{"CHEST_MINECART"});
        return Collections.unmodifiableMap(map);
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
