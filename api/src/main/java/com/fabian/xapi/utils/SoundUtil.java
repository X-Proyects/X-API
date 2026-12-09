package com.fabian.xapi.utils;

import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Utility for playing sounds safely across Bukkit/Paper versions (1.8.8–26.3+).
 * Resolves modern {@link Registry} keys (1.14–26.3+), static {@link Sound} fields
 * without calling {@code Sound.valueOf(...)} directly (preventing
 * {@link IncompatibleClassChangeError} on 1.21.3+), and legacy 1.8.8 / 1.9–1.12
 * enum names via cross-version aliases.
 */
public final class SoundUtil {

    private static final boolean HAS_REGISTRY;
    private static final Map<String, String[]> SOUND_ALIASES = new HashMap<>();
    private static Method soundValueOfMethod;

    static {
        boolean hasReg = false;
        try {
            Class.forName("org.bukkit.Registry");
            Class.forName("org.bukkit.NamespacedKey");
            hasReg = true;
        } catch (Throwable ignored) {
        }
        HAS_REGISTRY = hasReg;

        if (Sound.class.isEnum()) {
            try {
                soundValueOfMethod = Sound.class.getMethod("valueOf", String.class);
            } catch (Throwable ignored) {
                soundValueOfMethod = null;
            }
        }

        // Cross-version aliases across 1.8.8 <-> 1.9-1.12 <-> 1.13-26.3+
        registerAliasGroup("LEVEL_UP", "ENTITY_PLAYER_LEVELUP");
        registerAliasGroup("CLICK", "UI_BUTTON_CLICK");
        registerAliasGroup("NOTE_PLING", "BLOCK_NOTE_PLING", "BLOCK_NOTE_BLOCK_PLING");
        registerAliasGroup("NOTE_BASS", "BLOCK_NOTE_BASS", "BLOCK_NOTE_BLOCK_BASS");
        registerAliasGroup("NOTE_HARP", "BLOCK_NOTE_HARP", "BLOCK_NOTE_BLOCK_HARP");
        registerAliasGroup("ORB_PICKUP", "ENTITY_EXPERIENCE_ORB_PICKUP");
        registerAliasGroup("ANVIL_LAND", "BLOCK_ANVIL_LAND");
        registerAliasGroup("ANVIL_USE", "BLOCK_ANVIL_USE");
        registerAliasGroup("ANVIL_BREAK", "BLOCK_ANVIL_BREAK");
        registerAliasGroup("CHEST_OPEN", "BLOCK_CHEST_OPEN");
        registerAliasGroup("CHEST_CLOSE", "BLOCK_CHEST_CLOSE");
        registerAliasGroup("ENDERMAN_TELEPORT", "ENTITY_ENDERMEN_TELEPORT", "ENTITY_ENDERMAN_TELEPORT");
        registerAliasGroup("VILLAGER_NO", "ENTITY_VILLAGER_NO");
        registerAliasGroup("VILLAGER_YES", "ENTITY_VILLAGER_YES");
        registerAliasGroup("EXPLODE", "ENTITY_GENERIC_EXPLODE");
        registerAliasGroup("ITEM_PICKUP", "ENTITY_ITEM_PICKUP");
        registerAliasGroup("ITEM_BREAK", "ENTITY_ITEM_BREAK");
        registerAliasGroup("ARROW_HIT", "ENTITY_ARROW_HIT");
        registerAliasGroup("SUCCESSFUL_HIT", "ENTITY_ARROW_HIT_PLAYER");
        registerAliasGroup("FIZZ", "BLOCK_FIRE_EXTINGUISH");
        registerAliasGroup("WITHER_SPAWN", "ENTITY_WITHER_SPAWN");
        registerAliasGroup("ENDERDRAGON_GROWL", "ENTITY_ENDERDRAGON_GROWL", "ENTITY_ENDER_DRAGON_GROWL");
        registerAliasGroup("GLASS", "BLOCK_GLASS_BREAK");
        registerAliasGroup("WOOD_CLICK", "BLOCK_WOOD_BUTTON_CLICK_ON", "BLOCK_WOODEN_BUTTON_CLICK_ON");
        registerAliasGroup("HURT_FLESH", "ENTITY_PLAYER_HURT");
        registerAliasGroup("SPLASH", "ENTITY_GENERIC_SPLASH");
        registerAliasGroup("PISTON_EXTEND", "BLOCK_PISTON_EXTEND");
        registerAliasGroup("PISTON_RETRACT", "BLOCK_PISTON_CONTRACT");
        registerAliasGroup("DOOR_OPEN", "BLOCK_WOODEN_DOOR_OPEN");
        registerAliasGroup("DOOR_CLOSE", "BLOCK_WOODEN_DOOR_CLOSE");
        registerAliasGroup("BURP", "ENTITY_PLAYER_BURP");
        registerAliasGroup("DRINK", "ENTITY_GENERIC_DRINK");
        registerAliasGroup("EAT", "ENTITY_GENERIC_EAT");
        registerAliasGroup("FIREWORK_LAUNCH", "ENTITY_FIREWORK_LAUNCH", "ENTITY_FIREWORK_ROCKET_LAUNCH");
        registerAliasGroup("FIREWORK_BLAST", "ENTITY_FIREWORK_BLAST", "ENTITY_FIREWORK_ROCKET_BLAST");
        registerAliasGroup("BAT_TAKEOFF", "ENTITY_BAT_TAKEOFF");
        registerAliasGroup("LAVA_POP", "BLOCK_LAVA_POP");
        registerAliasGroup("FUSE", "ENTITY_TNT_PRIMED");
    }

    private static void registerAliasGroup(String... names) {
        for (String name : names) {
            SOUND_ALIASES.put(name, names);
        }
    }

    private SoundUtil() {
    }

    public static Sound resolve(String soundName) {
        if (soundName == null) return null;
        String trimmed = soundName.trim();
        if (trimmed.isEmpty()) return null;

        Sound direct = resolveSingle(trimmed);
        if (direct != null) {
            return direct;
        }

        String normalized = trimmed.toUpperCase(Locale.ROOT).replace("MINECRAFT:", "").replace('.', '_');
        String[] aliases = SOUND_ALIASES.get(normalized);
        if (aliases != null) {
            for (String candidate : aliases) {
                if (!candidate.equals(normalized)) {
                    Sound resolved = resolveSingle(candidate);
                    if (resolved != null) {
                        return resolved;
                    }
                }
            }
        }
        return null;
    }

    private static Sound resolveSingle(String name) {
        // 1. Try Registry.SOUND_EVENT / Registry.SOUNDS (1.14–26.3+)
        if (HAS_REGISTRY) {
            Sound regSound = RegistryLookup.resolve(name);
            if (regSound != null) {
                return regSound;
            }
        }

        // 2. Try static constant field on org.bukkit.Sound (1.8.8–26.3+ enum & interface)
        String enumName = name.toUpperCase(Locale.ROOT).replace("MINECRAFT:", "").replace('.', '_');
        try {
            Field field = Sound.class.getField(enumName);
            if (Modifier.isStatic(field.getModifiers()) && Sound.class.isAssignableFrom(field.getType())) {
                Object val = field.get(null);
                if (val instanceof Sound) {
                    return (Sound) val;
                }
            }
        } catch (Throwable ignored) {
        }

        // 3. Fallback: dotted registry conversion & normalized registry index for underscore names
        if (HAS_REGISTRY) {
            String keyPart = name.toLowerCase(Locale.ROOT);
            if (keyPart.startsWith("minecraft:")) {
                keyPart = keyPart.substring("minecraft:".length());
            }
            if (!keyPart.contains(".") && keyPart.contains("_")) {
                Sound found = RegistryLookup.lookup(toRegistryKeyFallback(keyPart));
                if (found != null) return found;
            }
            Sound indexed = RegistryLookup.lookupNormalized(keyPart);
            if (indexed != null) return indexed;
        }

        // 4. Reflective Enum.valueOf fallback (only on < 1.21.3 where Sound is an enum)
        if (soundValueOfMethod != null) {
            try {
                Object val = soundValueOfMethod.invoke(null, enumName);
                if (val instanceof Sound) {
                    return (Sound) val;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static String toRegistryKeyFallback(String underscoreKey) {
        String normalized = underscoreKey
                .replace("note_block", "note\u0000block")
                .replace("music_disc", "music\u0000disc")
                .replace("armor_stand", "armor\u0000stand")
                .replace("item_frame", "item\u0000frame")
                .replace("glow_item_frame", "glow\u0000item\u0000frame")
                .replace("ender_dragon", "ender\u0000dragon")
                .replace("wither_skeleton", "wither\u0000skeleton")
                .replace("zombie_villager", "zombie\u0000villager")
                .replace("elder_guardian", "elder\u0000guardian")
                .replace("iron_golem", "iron\u0000golem")
                .replace("snow_golem", "snow\u0000golem")
                .replace("polar_bear", "polar\u0000bear")
                .replace("magma_cube", "magma\u0000cube")
                .replace("cave_spider", "cave\u0000spider")
                .replace("fishing_bobber", "fishing\u0000bobber")
                .replace("glow_squid", "glow\u0000squid");
        return normalized.replace('_', '.').replace('\u0000', '_');
    }

    public static void play(Player player, String soundName, float volume, float pitch) {
        if (player == null) return;
        play(player, player.getLocation(), soundName, volume, pitch);
    }

    public static void play(Player player, Location location, String soundName, float volume, float pitch) {
        if (player == null || location == null || soundName == null) return;
        String trimmed = soundName.trim();
        if (trimmed.isEmpty()) return;
        Sound sound = resolve(trimmed);
        if (sound != null) {
            try {
                player.playSound(location, sound, volume, pitch);
                return;
            } catch (Throwable ignored) {
            }
        }
        try {
            player.playSound(location, trimmed, volume, pitch);
        } catch (Throwable ignored) {
        }
    }

    public static void play(Location location, String soundName, float volume, float pitch) {
        if (location == null || location.getWorld() == null || soundName == null) return;
        String trimmed = soundName.trim();
        if (trimmed.isEmpty()) return;
        Sound sound = resolve(trimmed);
        if (sound != null) {
            try {
                location.getWorld().playSound(location, sound, volume, pitch);
                return;
            } catch (Throwable ignored) {
            }
        }
        try {
            location.getWorld().playSound(location, trimmed, volume, pitch);
        } catch (NoSuchMethodError e) {
            double range = Math.max(16.0, 16.0 * volume);
            double rangeSq = range * range;
            for (Player p : location.getWorld().getPlayers()) {
                try {
                    if (p.getLocation().distanceSquared(location) <= rangeSq) {
                        p.playSound(location, trimmed, volume, pitch);
                    }
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static final class RegistryLookup {
        private static Registry<?> soundRegistry;
        private static Method registryMatchMethod;
        private static volatile Map<String, Sound> normalizedIndex;

        static {
            try {
                Field field;
                try {
                    field = Registry.class.getField("SOUND_EVENT");
                } catch (NoSuchFieldException ignored) {
                    field = Registry.class.getField("SOUNDS");
                }
                Object reg = field.get(null);
                if (reg instanceof Registry) {
                    soundRegistry = (Registry<?>) reg;
                    try {
                        registryMatchMethod = Registry.class.getMethod("match", String.class);
                    } catch (NoSuchMethodException ignored) {
                    }
                }
            } catch (Throwable ignored) {
                soundRegistry = null;
            }
        }

        private static Sound resolve(String trimmed) {
            if (soundRegistry == null) return null;
            if (registryMatchMethod != null) {
                try {
                    Object matched = registryMatchMethod.invoke(soundRegistry, trimmed);
                    if (matched instanceof Sound) {
                        return (Sound) matched;
                    }
                } catch (Throwable ignored) {
                }
            }
            String keyPart = trimmed.toLowerCase(Locale.ROOT);
            if (keyPart.startsWith("minecraft:")) {
                keyPart = keyPart.substring("minecraft:".length());
            }
            return lookup(keyPart);
        }

        @SuppressWarnings("deprecation")
        private static Sound lookup(String key) {
            if (soundRegistry == null) return null;
            try {
                NamespacedKey nsKey = NamespacedKey.minecraft(key);
                Object val = soundRegistry.get(nsKey);
                if (val instanceof Sound) {
                    return (Sound) val;
                }
            } catch (Throwable ignored) {
            }
            return null;
        }

        private static Sound lookupNormalized(String keyPart) {
            if (soundRegistry == null || keyPart == null) return null;
            String stripped = keyPart.replace(".", "").replace("_", "");
            if (stripped.isEmpty()) return null;
            return getNormalizedIndex().get(stripped);
        }

        private static Map<String, Sound> getNormalizedIndex() {
            Map<String, Sound> cached = normalizedIndex;
            if (cached != null) {
                return cached;
            }
            synchronized (RegistryLookup.class) {
                if (normalizedIndex != null) {
                    return normalizedIndex;
                }
                Map<String, Sound> map = new HashMap<>();
                if (soundRegistry instanceof Iterable<?>) {
                    try {
                        Class<?> keyedClass = Class.forName("org.bukkit.Keyed");
                        Method getKeyMethod = keyedClass.getMethod("getKey");
                        for (Object entry : (Iterable<?>) soundRegistry) {
                            if (entry instanceof Sound && keyedClass.isInstance(entry)) {
                                Object keyObj = getKeyMethod.invoke(entry);
                                if (keyObj instanceof NamespacedKey) {
                                    String rawKey = ((NamespacedKey) keyObj).getKey().toLowerCase(Locale.ROOT);
                                    map.putIfAbsent(rawKey.replace(".", "").replace("_", ""), (Sound) entry);
                                }
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
                normalizedIndex = map;
                return map;
            }
        }
    }
}
