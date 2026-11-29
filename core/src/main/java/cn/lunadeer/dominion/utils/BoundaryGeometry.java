package cn.lunadeer.dominion.utils;

import cn.lunadeer.dominion.api.dtos.CuboidDTO;
import org.bukkit.Location;
import org.bukkit.World;
import org.jetbrains.annotations.NotNull;

/**
 * Boundary helpers shared by the boundary protection and the boundary particle effects.
 * <p>
 * {@link CuboidDTO#contain(int, int, int)} is half-open, which is correct for block
 * ownership but misses the upper boundary plane. Entity and projectile positions are
 * continuous, so the helpers here use inclusive bounds where the callers need to treat
 * "exactly on the border line" as inside.
 */
public final class BoundaryGeometry {

    /** Tolerance used to accept floating point positions that sit on a border plane. */
    public static final double EPSILON = 1.0E-3;

    private BoundaryGeometry() {
    }

    /** Block-coordinate containment with the half-open convention used by the cache. */
    public static boolean containsBlock(@NotNull CuboidDTO cuboid, int x, int y, int z) {
        return cuboid.contain(x, y, z);
    }

    /** Horizontal (x/z) containment with the half-open block convention, ignoring height. */
    public static boolean containsHorizontally(@NotNull CuboidDTO cuboid, @NotNull Location location) {
        double x = location.getX();
        double z = location.getZ();
        return x >= cuboid.x1() && x < cuboid.x2()
                && z >= cuboid.z1() && z < cuboid.z2();
    }

    /** Full containment treating every border plane as inside. */
    public static boolean containsInclusive(@NotNull CuboidDTO cuboid, @NotNull Location location) {
        double x = location.getX();
        double y = location.getY();
        double z = location.getZ();
        return x >= cuboid.x1() && x <= cuboid.x2()
                && y >= cuboid.y1() && y <= cuboid.y2()
                && z >= cuboid.z1() && z <= cuboid.z2();
    }

    /**
     * Returns whether the position lies exactly on one of the vertical border planes while
     * still being inside the cuboid height range.
     */
    public static boolean onVerticalBoundary(@NotNull CuboidDTO cuboid, @NotNull Location location) {
        if (location.getY() < cuboid.y1() || location.getY() > cuboid.y2()) {
            return false;
        }
        double x = location.getX();
        double z = location.getZ();
        boolean onX = nearlyEqual(x, cuboid.x1()) || nearlyEqual(x, cuboid.x2());
        boolean onZ = nearlyEqual(z, cuboid.z1()) || nearlyEqual(z, cuboid.z2());
        if (!onX && !onZ) {
            return false;
        }
        return x >= cuboid.x1() - EPSILON && x <= cuboid.x2() + EPSILON
                && z >= cuboid.z1() - EPSILON && z <= cuboid.z2() + EPSILON;
    }

    /** Returns whether the location is on a border plane or inside the cuboid. */
    public static boolean onOrInside(@NotNull CuboidDTO cuboid, @NotNull Location location) {
        return containsInclusive(cuboid, location) || onVerticalBoundary(cuboid, location);
    }

    /**
     * Pushes a position out of the cuboid through the nearest horizontal face.
     *
     * @param location the position to move
     * @param cuboid   the cuboid to leave
     * @param margin   extra distance kept outside the face
     * @return the relocated position, never {@code null}
     */
    public static @NotNull Location pushOutside(@NotNull Location location, @NotNull CuboidDTO cuboid,
                                                double margin) {
        World world = location.getWorld();
        double centerX = (cuboid.x1() + cuboid.x2()) / 2.0;
        double centerZ = (cuboid.z1() + cuboid.z2()) / 2.0;
        double dx = location.getX() - centerX;
        double dz = location.getZ() - centerZ;
        if (Math.abs(dx) >= Math.abs(dz)) {
            double x = dx >= 0 ? cuboid.x2() + margin : cuboid.x1() - margin;
            return new Location(world, x, location.getY(), location.getZ(),
                    location.getYaw(), location.getPitch());
        }
        double z = dz >= 0 ? cuboid.z2() + margin : cuboid.z1() - margin;
        return new Location(world, location.getX(), location.getY(), z,
                location.getYaw(), location.getPitch());
    }

    /**
     * Returns the point on the nearest vertical face that is closest to the location.
     * Used by the crossing frame so the particles appear where the player crossed.
     */
    public static @NotNull Location nearestFacePoint(@NotNull Location location, @NotNull CuboidDTO cuboid) {
        World world = location.getWorld();
        double x = location.getX();
        double z = location.getZ();
        double west = Math.abs(x - cuboid.x1());
        double east = Math.abs(x - cuboid.x2());
        double north = Math.abs(z - cuboid.z1());
        double south = Math.abs(z - cuboid.z2());
        double nearest = Math.min(Math.min(west, east), Math.min(north, south));
        if (nearest == west || nearest == east) {
            return new Location(world, nearest == west ? cuboid.x1() : cuboid.x2(), location.getY(), z,
                    location.getYaw(), location.getPitch());
        }
        return new Location(world, x, location.getY(),
                nearest == north ? cuboid.z1() : cuboid.z2(),
                location.getYaw(), location.getPitch());
    }

    /** Returns whether the two coordinates are within {@link #EPSILON} of each other. */
    public static boolean nearlyEqual(double a, double b) {
        return Math.abs(a - b) <= EPSILON;
    }
}
