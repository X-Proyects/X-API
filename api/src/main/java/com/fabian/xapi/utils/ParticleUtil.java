package com.fabian.xapi.utils;

import org.bukkit.Color;
import org.bukkit.Effect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Utility for spawning particles safely across Bukkit/Paper versions (1.8.8–26.3+).
 * On 1.9–26.3+, resolves modern {@link Registry} keys, bidirectional 1.16.5–1.20.5+
 * particle names, and supplies default particle data when needed.
 * On 1.8.8 (where {@code org.bukkit.Particle} does not exist), falls back to Spigot's
 * {@code Player.Spigot#playEffect} / {@link Effect}.
 */
public final class ParticleUtil {

    private static final boolean HAS_PARTICLE_API;
    private static final Map<String, String> LEGACY_EFFECT_ALIASES = new HashMap<>();

    static {
        boolean hasParticle = false;
        try {
            Class.forName("org.bukkit.Particle");
            hasParticle = true;
        } catch (Throwable ignored) {
        }
        HAS_PARTICLE_API = hasParticle;

        // 1.9+ / 1.20.5+ particle name -> 1.8.8 org.bukkit.Effect name
        LEGACY_EFFECT_ALIASES.put("REDSTONE", "COLOURED_DUST");
        LEGACY_EFFECT_ALIASES.put("DUST", "COLOURED_DUST");
        LEGACY_EFFECT_ALIASES.put("VILLAGER_HAPPY", "HAPPY_VILLAGER");
        LEGACY_EFFECT_ALIASES.put("VILLAGER_ANGRY", "VILLAGER_THUNDERCLOUD");
        LEGACY_EFFECT_ALIASES.put("ANGRY_VILLAGER", "VILLAGER_THUNDERCLOUD");
        LEGACY_EFFECT_ALIASES.put("CRIT_MAGIC", "MAGIC_CRIT");
        LEGACY_EFFECT_ALIASES.put("ENCHANTED_HIT", "MAGIC_CRIT");
        LEGACY_EFFECT_ALIASES.put("SMOKE_NORMAL", "SMOKE");
        LEGACY_EFFECT_ALIASES.put("SMOKE_LARGE", "LARGE_SMOKE");
        LEGACY_EFFECT_ALIASES.put("EXPLOSION_NORMAL", "CLOUD");
        LEGACY_EFFECT_ALIASES.put("POOF", "CLOUD");
        LEGACY_EFFECT_ALIASES.put("EXPLOSION", "EXPLOSION_LARGE");
        LEGACY_EFFECT_ALIASES.put("EXPLOSION_EMITTER", "EXPLOSION_HUGE");
        LEGACY_EFFECT_ALIASES.put("FIREWORK", "FIREWORKS_SPARK");
        LEGACY_EFFECT_ALIASES.put("DRIP_WATER", "WATERDRIP");
        LEGACY_EFFECT_ALIASES.put("DRIPPING_WATER", "WATERDRIP");
        LEGACY_EFFECT_ALIASES.put("DRIP_LAVA", "LAVADRIP");
        LEGACY_EFFECT_ALIASES.put("DRIPPING_LAVA", "LAVADRIP");
        LEGACY_EFFECT_ALIASES.put("SPELL_WITCH", "WITCH_MAGIC");
        LEGACY_EFFECT_ALIASES.put("WITCH", "WITCH_MAGIC");
        LEGACY_EFFECT_ALIASES.put("SPELL_INSTANT", "INSTANT_SPELL");
        LEGACY_EFFECT_ALIASES.put("INSTANT_EFFECT", "INSTANT_SPELL");
        LEGACY_EFFECT_ALIASES.put("EFFECT", "SPELL");
        LEGACY_EFFECT_ALIASES.put("SPELL_MOB", "POTION_SWIRL");
        LEGACY_EFFECT_ALIASES.put("ENTITY_EFFECT", "POTION_SWIRL");
        LEGACY_EFFECT_ALIASES.put("ENCHANTMENT_TABLE", "FLYING_GLYPH");
        LEGACY_EFFECT_ALIASES.put("ENCHANT", "FLYING_GLYPH");
        LEGACY_EFFECT_ALIASES.put("LAVA", "LAVA_POP");
        LEGACY_EFFECT_ALIASES.put("SNOWBALL", "SNOWBALL_BREAK");
        LEGACY_EFFECT_ALIASES.put("ITEM_SNOWBALL", "SNOWBALL_BREAK");
        LEGACY_EFFECT_ALIASES.put("ITEM_SLIME", "SLIME");
        LEGACY_EFFECT_ALIASES.put("WATER_SPLASH", "SPLASH");
    }

    private ParticleUtil() {
    }

    public static Particle resolve(String particleName) {
        if (!HAS_PARTICLE_API) {
            return null;
        }
        return ModernSupport.resolve(particleName);
    }

    public static void spawn(Player player, String particleName, Location location, int count,
                             double offsetX, double offsetY, double offsetZ, double extra) {
        spawn(player, particleName, location, count, offsetX, offsetY, offsetZ, extra, null);
    }

    public static void spawn(Player player, String particleName, Location location, int count,
                             double offsetX, double offsetY, double offsetZ, double extra, Object data) {
        if (player == null || location == null || particleName == null) return;
        if (HAS_PARTICLE_API) {
            ModernSupport.spawn(player, particleName, location, count, offsetX, offsetY, offsetZ, extra, data);
        } else {
            LegacyEffectSupport.spawn(player, particleName, location, count, offsetX, offsetY, offsetZ, extra);
        }
    }

    public static void spawn(Location location, String particleName, int count,
                             double offsetX, double offsetY, double offsetZ, double extra) {
        spawn(location, particleName, count, offsetX, offsetY, offsetZ, extra, null);
    }

    public static void spawn(Location location, String particleName, int count,
                             double offsetX, double offsetY, double offsetZ, double extra, Object data) {
        if (location == null || location.getWorld() == null || particleName == null) return;
        if (HAS_PARTICLE_API) {
            ModernSupport.spawn(location, particleName, count, offsetX, offsetY, offsetZ, extra, data);
        } else {
            LegacyEffectSupport.spawn(location, particleName, count, offsetX, offsetY, offsetZ, extra);
        }
    }

    private static final class LegacyEffectSupport {
        private static Method spigotMethod;
        private static Method playEffectMethod;
        private static boolean checked = false;
        private static Method worldSpigotMethod;
        private static Method worldPlayEffectMethod;
        private static boolean worldChecked = false;

        private static void ensureMethods(Player player) {
            if (checked) return;
            checked = true;
            try {
                spigotMethod = Player.class.getMethod("spigot");
                Object spigot = spigotMethod.invoke(player);
                if (spigot != null) {
                    playEffectMethod = spigot.getClass().getMethod("playEffect",
                            Location.class, Effect.class, int.class, int.class,
                            float.class, float.class, float.class, float.class, int.class, int.class);
                }
            } catch (Throwable ignored) {
                playEffectMethod = null;
            }
        }

        private static void ensureWorldMethods(org.bukkit.World world) {
            if (worldChecked) return;
            worldChecked = true;
            try {
                worldSpigotMethod = org.bukkit.World.class.getMethod("spigot");
                Object spigot = worldSpigotMethod.invoke(world);
                if (spigot != null) {
                    worldPlayEffectMethod = spigot.getClass().getMethod("playEffect",
                            Location.class, Effect.class, int.class, int.class,
                            float.class, float.class, float.class, float.class, int.class, int.class);
                }
            } catch (Throwable ignored) {
                worldPlayEffectMethod = null;
            }
        }

        private static Effect resolveEffect(String name) {
            String normalized = name.trim().toUpperCase(Locale.ROOT).replace("MINECRAFT:", "").replace('.', '_');
            Effect direct = findEffectField(normalized);
            if (direct != null) return direct;

            String mapped = LEGACY_EFFECT_ALIASES.get(normalized);
            if (mapped != null) {
                return findEffectField(mapped);
            }
            return null;
        }

        private static Effect findEffectField(String enumName) {
            try {
                Field f = Effect.class.getField(enumName);
                if (Modifier.isStatic(f.getModifiers()) && Effect.class.isAssignableFrom(f.getType())) {
                    return (Effect) f.get(null);
                }
            } catch (Throwable ignored) {
            }
            return null;
        }

        @SuppressWarnings("deprecation")
        private static void spawn(Player player, String particleName, Location location, int count,
                                  double offsetX, double offsetY, double offsetZ, double extra) {
            Effect effect = resolveEffect(particleName);
            if (effect == null) return;

            ensureMethods(player);
            if (spigotMethod != null && playEffectMethod != null) {
                try {
                    Object spigot = spigotMethod.invoke(player);
                    playEffectMethod.invoke(spigot, location, effect, 0, 0,
                            (float) offsetX, (float) offsetY, (float) offsetZ, (float) extra,
                            Math.max(1, count), 32);
                    return;
                } catch (Throwable ignored) {
                }
            }
            try {
                player.playEffect(location, effect, 0);
            } catch (Throwable ignored) {
            }
        }

        @SuppressWarnings("deprecation")
        private static void spawn(Location location, String particleName, int count,
                                  double offsetX, double offsetY, double offsetZ, double extra) {
            Effect effect = resolveEffect(particleName);
            if (effect == null || location.getWorld() == null) return;

            ensureWorldMethods(location.getWorld());
            if (worldSpigotMethod != null && worldPlayEffectMethod != null) {
                try {
                    Object spigot = worldSpigotMethod.invoke(location.getWorld());
                    worldPlayEffectMethod.invoke(spigot, location, effect, 0, 0,
                            (float) offsetX, (float) offsetY, (float) offsetZ, (float) extra,
                            Math.max(1, count), 32);
                    return;
                } catch (Throwable ignored) {
                }
            }
            try {
                location.getWorld().playEffect(location, effect, 0);
            } catch (Throwable ignored) {
            }
        }
    }

    private static final class ModernSupport {
        private static final Map<String, String> LEGACY_TO_MODERN = new HashMap<>();
        private static final Map<String, String> MODERN_TO_LEGACY = new HashMap<>();
        private static final boolean HAS_REGISTRY;
        private static Method particleValueOfMethod;

        private static final Class<?> DUST_OPTIONS_CLASS = findClass("org.bukkit.Particle$DustOptions");
        private static final Class<?> DUST_TRANSITION_CLASS = findClass("org.bukkit.Particle$DustTransition");
        private static final Class<?> BLOCK_DATA_CLASS = findClass("org.bukkit.block.data.BlockData");
        private static final Class<?> MATERIAL_DATA_CLASS = findClass("org.bukkit.material.MaterialData");
        private static final Method CREATE_BLOCK_DATA_METHOD = findMethod(Material.class, "createBlockData");

        static {
            registerAlias("REDSTONE", "DUST");
            registerAlias("SPELL_MOB", "ENTITY_EFFECT");
            registerAlias("SPELL_MOB_AMBIENT", "ENTITY_EFFECT");
            registerAlias("EXPLOSION_NORMAL", "POOF");
            registerAlias("EXPLOSION_LARGE", "EXPLOSION");
            registerAlias("EXPLOSION_HUGE", "EXPLOSION_EMITTER");
            registerAlias("FIREWORKS_SPARK", "FIREWORK");
            registerAlias("WATER_BUBBLE", "BUBBLE");
            registerAlias("WATER_SPLASH", "SPLASH");
            registerAlias("WATER_WAKE", "FISHING");
            registerAlias("SUSPENDED", "UNDERWATER");
            registerAlias("SUSPENDED_DEPTH", "UNDERWATER");
            registerAlias("CRIT_MAGIC", "ENCHANTED_HIT");
            registerAlias("SMOKE_NORMAL", "SMOKE");
            registerAlias("SMOKE_LARGE", "LARGE_SMOKE");
            registerAlias("SPELL", "EFFECT");
            registerAlias("SPELL_INSTANT", "INSTANT_EFFECT");
            registerAlias("SPELL_WITCH", "WITCH");
            registerAlias("DRIP_WATER", "DRIPPING_WATER");
            registerAlias("DRIP_LAVA", "DRIPPING_LAVA");
            registerAlias("VILLAGER_ANGRY", "ANGRY_VILLAGER");
            registerAlias("VILLAGER_HAPPY", "HAPPY_VILLAGER");
            registerAlias("TOWN_AURA", "MYCELIUM");
            registerAlias("ENCHANTMENT_TABLE", "ENCHANT");
            registerAlias("SNOWBALL", "ITEM_SNOWBALL");
            registerAlias("SNOW_SHOVEL", "ITEM_SNOWBALL");
            registerAlias("SLIME", "ITEM_SLIME");
            registerAlias("ITEM_CRACK", "ITEM");
            registerAlias("BLOCK_CRACK", "BLOCK");
            registerAlias("BLOCK_DUST", "BLOCK");
            registerAlias("WATER_DROP", "RAIN");
            registerAlias("MOB_APPEARANCE", "ELDER_GUARDIAN");
            registerAlias("TOTEM", "TOTEM_OF_UNDYING");

            boolean hasReg = false;
            try {
                Class.forName("org.bukkit.Registry");
                Class.forName("org.bukkit.NamespacedKey");
                hasReg = ParticleRegistryLookup.isAvailable();
            } catch (Throwable ignored) {
            }
            HAS_REGISTRY = hasReg;

            if (Particle.class.isEnum()) {
                try {
                    particleValueOfMethod = Particle.class.getMethod("valueOf", String.class);
                } catch (Throwable ignored) {
                    particleValueOfMethod = null;
                }
            }
        }

        private static Class<?> findClass(String name) {
            try {
                return Class.forName(name);
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static Method findMethod(Class<?> owner, String name, Class<?>... params) {
            try {
                return owner.getMethod(name, params);
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static void registerAlias(String legacyName, String modernName) {
            LEGACY_TO_MODERN.put(legacyName, modernName);
            MODERN_TO_LEGACY.putIfAbsent(modernName, legacyName);
        }

        private static Particle resolve(String particleName) {
            if (particleName == null) return null;
            String trimmed = particleName.trim();
            if (trimmed.isEmpty()) return null;

            Particle direct = resolveDirect(trimmed);
            if (direct != null) {
                return direct;
            }

            String normalized = trimmed.toUpperCase(Locale.ROOT).replace("MINECRAFT:", "").replace('.', '_');
            String modernAlias = LEGACY_TO_MODERN.get(normalized);
            if (modernAlias != null) {
                Particle resolved = resolveDirect(modernAlias);
                if (resolved != null) return resolved;
            }

            String legacyAlias = MODERN_TO_LEGACY.get(normalized);
            if (legacyAlias != null) {
                Particle resolved = resolveDirect(legacyAlias);
                if (resolved != null) return resolved;
            }

            return null;
        }

        private static Particle resolveDirect(String name) {
            if (HAS_REGISTRY) {
                String keyPart = name.toLowerCase(Locale.ROOT);
                if (keyPart.startsWith("minecraft:")) {
                    keyPart = keyPart.substring("minecraft:".length());
                }
                Particle found = ParticleRegistryLookup.lookup(keyPart);
                if (found != null) return found;

                if (keyPart.contains(".")) {
                    found = ParticleRegistryLookup.lookup(keyPart.replace('.', '_'));
                    if (found != null) return found;
                }
            }

            String enumName = name.toUpperCase(Locale.ROOT).replace("MINECRAFT:", "").replace('.', '_');
            try {
                Field field = Particle.class.getField(enumName);
                if (Modifier.isStatic(field.getModifiers()) && Particle.class.isAssignableFrom(field.getType())) {
                    Object val = field.get(null);
                    if (val instanceof Particle) {
                        return (Particle) val;
                    }
                }
            } catch (Throwable ignored) {
            }

            if (particleValueOfMethod != null) {
                try {
                    Object val = particleValueOfMethod.invoke(null, enumName);
                    if (val instanceof Particle) {
                        return (Particle) val;
                    }
                } catch (Throwable ignored) {
                }
            }
            return null;
        }

        private static void spawn(Player player, String particleName, Location location, int count,
                                  double offsetX, double offsetY, double offsetZ, double extra, Object data) {
            Particle particle = resolve(particleName);
            if (particle == null) return;

            try {
                Class<?> dataType = particle.getDataType();
                if (dataType == null || dataType == Void.class) {
                    player.spawnParticle(particle, location, count, offsetX, offsetY, offsetZ, extra);
                    return;
                }
                Object effectiveData = (data != null && dataType.isInstance(data)) ? data : defaultDataFor(dataType);
                if (effectiveData != null) {
                    player.spawnParticle(particle, location, count, offsetX, offsetY, offsetZ, extra, effectiveData);
                }
            } catch (Throwable ignored) {
            }
        }

        private static void spawn(Location location, String particleName, int count,
                                  double offsetX, double offsetY, double offsetZ, double extra, Object data) {
            if (location.getWorld() == null) return;
            Particle particle = resolve(particleName);
            if (particle == null) return;

            try {
                Class<?> dataType = particle.getDataType();
                if (dataType == null || dataType == Void.class) {
                    location.getWorld().spawnParticle(particle, location, count, offsetX, offsetY, offsetZ, extra);
                    return;
                }
                Object effectiveData = (data != null && dataType.isInstance(data)) ? data : defaultDataFor(dataType);
                if (effectiveData != null) {
                    location.getWorld().spawnParticle(particle, location, count, offsetX, offsetY, offsetZ, extra, effectiveData);
                }
            } catch (Throwable ignored) {
            }
        }

        private static Object defaultDataFor(Class<?> dataType) {
            if (DUST_OPTIONS_CLASS != null && DUST_OPTIONS_CLASS.isAssignableFrom(dataType)) {
                try {
                    Constructor<?> ctor = DUST_OPTIONS_CLASS.getConstructor(Color.class, float.class);
                    return ctor.newInstance(Color.RED, 1.0F);
                } catch (Throwable ignored) {
                    return null;
                }
            }
            if (DUST_TRANSITION_CLASS != null && DUST_TRANSITION_CLASS.isAssignableFrom(dataType)) {
                try {
                    Constructor<?> ctor = DUST_TRANSITION_CLASS.getConstructor(Color.class, Color.class, float.class);
                    return ctor.newInstance(Color.RED, Color.WHITE, 1.0F);
                } catch (Throwable ignored) {
                    return null;
                }
            }
            if (BLOCK_DATA_CLASS != null && BLOCK_DATA_CLASS.isAssignableFrom(dataType) && CREATE_BLOCK_DATA_METHOD != null) {
                try {
                    return CREATE_BLOCK_DATA_METHOD.invoke(Material.STONE);
                } catch (Throwable ignored) {
                    return null;
                }
            }
            if (MATERIAL_DATA_CLASS != null && MATERIAL_DATA_CLASS.isAssignableFrom(dataType)) {
                try {
                    Constructor<?> ctor = MATERIAL_DATA_CLASS.getConstructor(Material.class);
                    return ctor.newInstance(Material.STONE);
                } catch (Throwable ignored) {
                    return null;
                }
            }
            if (ItemStack.class.isAssignableFrom(dataType)) {
                return new ItemStack(Material.STONE);
            }
            if (Color.class.isAssignableFrom(dataType)) {
                return Color.WHITE;
            }
            if (dataType == Float.class || dataType == float.class) {
                return 0.0F;
            }
            if (dataType == Integer.class || dataType == int.class) {
                return 0;
            }
            return null;
        }
    }

    private static final class ParticleRegistryLookup {
        private static org.bukkit.Registry<?> particleRegistry;

        static {
            try {
                Field particleField = org.bukkit.Registry.class.getField("PARTICLE_TYPE");
                Object reg = particleField.get(null);
                if (reg instanceof org.bukkit.Registry) {
                    particleRegistry = (org.bukkit.Registry<?>) reg;
                }
            } catch (Throwable ignored) {
                particleRegistry = null;
            }
        }

        private static boolean isAvailable() {
            return particleRegistry != null;
        }

        @SuppressWarnings("deprecation")
        private static Particle lookup(String key) {
            if (particleRegistry == null) return null;
            try {
                org.bukkit.NamespacedKey nsKey = org.bukkit.NamespacedKey.minecraft(key);
                Object val = particleRegistry.get(nsKey);
                if (val instanceof Particle) {
                    return (Particle) val;
                }
            } catch (Throwable ignored) {
            }
            return null;
        }
    }
}
