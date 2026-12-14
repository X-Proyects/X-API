package com.fabian.xapi.utils;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;

import java.lang.reflect.Method;
import java.util.Locale;

/**
 * Location serialization, comparison, centering, and safe-teleport utilities
 * compatible across Bukkit, Spigot, Paper, and Folia (1.8.8–26.3+).
 */
public final class LocationUtil {

    private static volatile Method blockIsPassableMethod;
    private static volatile boolean passableChecked = false;

    private LocationUtil() {
    }

    /**
     * Serializes a {@link Location} into {@code world,x,y,z,yaw,pitch} using invariant US decimal formatting.
     */
    public static String serialize(Location location) {
        if (location == null || location.getWorld() == null) {
            return null;
        }
        return String.format(Locale.ROOT, "%s,%.4f,%.4f,%.4f,%.2f,%.2f",
                location.getWorld().getName(),
                location.getX(),
                location.getY(),
                location.getZ(),
                location.getYaw(),
                location.getPitch());
    }

    /**
     * Serializes a block coordinate into {@code world,x,y,z}.
     */
    public static String serializeBlock(Location location) {
        if (location == null || location.getWorld() == null) {
            return null;
        }
        return location.getWorld().getName() + ","
                + location.getBlockX() + ","
                + location.getBlockY() + ","
                + location.getBlockZ();
    }

    /**
     * Deserializes a location formatted as {@code world,x,y,z[,yaw,pitch]} or {@code world;x;y;z[;yaw;pitch]}.
     * Returns {@code null} if invalid or if the world is not currently loaded.
     */
    public static Location deserialize(String serialized) {
        if (serialized == null) return null;
        String trimmed = serialized.trim();
        if (trimmed.isEmpty()) return null;

        String delimiter = trimmed.indexOf(';') != -1 ? ";" : ",";
        String[] parts = trimmed.split(delimiter);
        if (parts.length < 4) return null;

        World world = Bukkit.getWorld(parts[0].trim());
        if (world == null) return null;

        try {
            double x = Double.parseDouble(parts[1].trim());
            double y = Double.parseDouble(parts[2].trim());
            double z = Double.parseDouble(parts[3].trim());
            float yaw = parts.length >= 5 ? Float.parseFloat(parts[4].trim()) : 0.0F;
            float pitch = parts.length >= 6 ? Float.parseFloat(parts[5].trim()) : 0.0F;
            return new Location(world, x, y, z, yaw, pitch);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    /**
     * Saves a {@link Location} into a YAML {@link ConfigurationSection}.
     */
    public static void save(ConfigurationSection section, Location location) {
        if (section == null || location == null || location.getWorld() == null) return;
        section.set("world", location.getWorld().getName());
        section.set("x", location.getX());
        section.set("y", location.getY());
        section.set("z", location.getZ());
        section.set("yaw", (double) location.getYaw());
        section.set("pitch", (double) location.getPitch());
    }

    /**
     * Loads a {@link Location} from a YAML {@link ConfigurationSection}.
     */
    public static Location load(ConfigurationSection section) {
        if (section == null) return null;
        String worldName = section.getString("world");
        if (worldName == null || worldName.isEmpty()) return null;
        World world = Bukkit.getWorld(worldName);
        if (world == null) return null;

        double x = section.getDouble("x");
        double y = section.getDouble("y");
        double z = section.getDouble("z");
        float yaw = (float) section.getDouble("yaw", 0.0);
        float pitch = (float) section.getDouble("pitch", 0.0);
        return new Location(world, x, y, z, yaw, pitch);
    }

    /**
     * Returns a new {@link Location} centered horizontally ({@code blockX + 0.5, y, blockZ + 0.5})
     * preserving {@code yaw} and {@code pitch}.
     */
    public static Location center(Location location) {
        if (location == null) return null;
        return new Location(
                location.getWorld(),
                location.getBlockX() + 0.5,
                location.getY(),
                location.getBlockZ() + 0.5,
                location.getYaw(),
                location.getPitch()
        );
    }

    /**
     * Checks whether two locations refer to the exact same block in the same world.
     */
    public static boolean isSameBlock(Location a, Location b) {
        if (a == null || b == null) return false;
        if (a.getWorld() == null || b.getWorld() == null) return false;
        if (!a.getWorld().equals(b.getWorld())) return false;
        return a.getBlockX() == b.getBlockX()
                && a.getBlockY() == b.getBlockY()
                && a.getBlockZ() == b.getBlockZ();
    }

    /**
     * Returns squared distance between two locations, or {@code Double.MAX_VALUE} if either is null or in a different world.
     */
    public static double distanceSquaredSafe(Location a, Location b) {
        if (a == null || b == null || a.getWorld() == null || b.getWorld() == null) {
            return Double.MAX_VALUE;
        }
        if (!a.getWorld().equals(b.getWorld())) {
            return Double.MAX_VALUE;
        }
        return a.distanceSquared(b);
    }

    /**
     * Checks whether a location is safe for teleportation: solid non-hazardous ground beneath,
     * and two passable non-hazardous blocks for the feet and head.
     */
    public static boolean isSafeLocation(Location location) {
        if (location == null || location.getWorld() == null) return false;
        World world = location.getWorld();
        int x = location.getBlockX();
        int y = location.getBlockY();
        int z = location.getBlockZ();

        if (y <= getMinWorldHeight(world) || y >= world.getMaxHeight() - 1) {
            return false;
        }

        Block ground = world.getBlockAt(x, y - 1, z);
        Block feet = world.getBlockAt(x, y, z);
        Block head = world.getBlockAt(x, y + 1, z);

        return isSolidSafeGround(ground) && isPassableSafe(feet) && isPassableSafe(head);
    }

    /**
     * Searches around {@code origin} within {@code radius} (clamped to 0..8) for the nearest safe location,
     * preserving orientation and centering X/Z. Returns {@code null} if none is found.
     */
    public static Location findSafeLocation(Location origin, int radius) {
        if (origin == null || origin.getWorld() == null) return null;
        if (isSafeLocation(origin)) {
            return center(origin);
        }

        int maxRadius = Math.max(0, Math.min(8, radius));
        World world = origin.getWorld();
        int ox = origin.getBlockX();
        int oy = origin.getBlockY();
        int oz = origin.getBlockZ();
        float yaw = origin.getYaw();
        float pitch = origin.getPitch();

        for (int r = 0; r <= maxRadius; r++) {
            for (int dy = 0; dy <= Math.min(4, maxRadius + 1); dy++) {
                int[] yOffsets = dy == 0 ? new int[]{0} : new int[]{dy, -dy};
                for (int yOff : yOffsets) {
                    int y = oy + yOff;
                    for (int dx = -r; dx <= r; dx++) {
                        for (int dz = -r; dz <= r; dz++) {
                            if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                            Location candidate = new Location(world, ox + dx + 0.5, y, oz + dz + 0.5, yaw, pitch);
                            if (isSafeLocation(candidate)) {
                                return candidate;
                            }
                        }
                    }
                }
            }
        }
        return null;
    }

    private static int getMinWorldHeight(World world) {
        try {
            Method m = World.class.getMethod("getMinHeight");
            Object res = m.invoke(world);
            if (res instanceof Integer) {
                return (Integer) res;
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private static boolean isSolidSafeGround(Block block) {
        if (block == null) return false;
        Material type = block.getType();
        if (InventoryUtil.isAir(type) || isHazardous(type)) {
            return false;
        }
        return type.isSolid();
    }

    private static boolean isPassableSafe(Block block) {
        if (block == null) return false;
        Material type = block.getType();
        if (InventoryUtil.isAir(type)) {
            return true;
        }
        if (isHazardous(type)) {
            return false;
        }
        if (!passableChecked) {
            synchronized (LocationUtil.class) {
                if (!passableChecked) {
                    try {
                        blockIsPassableMethod = Block.class.getMethod("isPassable");
                    } catch (Throwable ignored) {
                        blockIsPassableMethod = null;
                    } finally {
                        passableChecked = true;
                    }
                }
            }
        }
        if (blockIsPassableMethod != null) {
            try {
                Object res = blockIsPassableMethod.invoke(block);
                if (res instanceof Boolean) {
                    return (Boolean) res;
                }
            } catch (Throwable ignored) {
            }
        }
        return !type.isSolid();
    }

    private static boolean isHazardous(Material type) {
        if (type == null) return true;
        String name = type.name();
        return "LAVA".equals(name)
                || "STATIONARY_LAVA".equals(name)
                || "WATER".equals(name)
                || "STATIONARY_WATER".equals(name)
                || "FIRE".equals(name)
                || "SOUL_FIRE".equals(name)
                || "MAGMA".equals(name)
                || "MAGMA_BLOCK".equals(name)
                || "CAMPFIRE".equals(name)
                || "SOUL_CAMPFIRE".equals(name)
                || "CACTUS".equals(name)
                || "SWEET_BERRY_BUSH".equals(name)
                || "WITHER_ROSE".equals(name)
                || "POWDER_SNOW".equals(name);
    }
}
