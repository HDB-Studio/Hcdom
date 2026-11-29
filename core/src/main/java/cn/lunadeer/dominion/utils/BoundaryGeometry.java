package cn.lunadeer.dominion.utils;

import cn.lunadeer.dominion.api.dtos.CuboidDTO;
import org.bukkit.Location;
import org.bukkit.World;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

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
     * Returns the last position along {@code from -> to} that is still strictly outside the
     * cuboid, or {@code null} when the segment does not enter it.
     * <p>
     * The entry point is computed with the slab method on all three axes, then pushed out of
     * the entered face by {@code margin}. Unlike restoring the previous position, the result
     * sits on the border, so an entity stopped here does not visibly bounce back.
     *
     * @param from   the previous, allowed position
     * @param to     the new position that enters the cuboid
     * @param cuboid the claim to stay outside of
     * @param margin extra distance kept outside the entered face
     */
    public static @Nullable Location clampBeforeEntry(@NotNull Location from, @NotNull Location to,
                                                      @NotNull CuboidDTO cuboid, double margin) {
        if (containsInclusive(cuboid, from)) {
            return null;
        }
        SlabHit hit = slabEntry(from, to,
                cuboid.x1(), cuboid.x2(), cuboid.y1(), cuboid.y2(), cuboid.z1(), cuboid.z2(), true);
        if (hit == null) {
            return null;
        }
        return clampOnAxis(from, to, hit.axis(), hit.entry(),
                cuboid.x1(), cuboid.x2(), cuboid.y1(), cuboid.y2(), cuboid.z1(), cuboid.z2(), margin);
    }

    /**
     * Horizontal variant of {@link #clampBeforeEntry(Location, Location, CuboidDTO, double)}
     * that ignores the Y axis. The cuboid is padded by the given half extents, which lets a
     * vehicle with a collision box be stopped with its whole footprint outside.
     */
    public static @Nullable Location clampBeforeHorizontalEntry(@NotNull Location from, @NotNull Location to,
                                                                @NotNull CuboidDTO cuboid,
                                                                double paddingX, double paddingZ,
                                                                double margin) {
        double x1 = cuboid.x1() - paddingX;
        double x2 = cuboid.x2() + paddingX;
        double z1 = cuboid.z1() - paddingZ;
        double z2 = cuboid.z2() + paddingZ;
        if (horizontallyInside(from, x1, x2, z1, z2)) {
            return null;
        }
        SlabHit hit = slabEntry(from, to, x1, x2, 0, 0, z1, z2, false);
        if (hit == null) {
            return null;
        }
        Location clamped = clampOnAxis(from, to, hit.axis(), hit.entry(),
                x1, x2, 0, 0, z1, z2, margin);
        return new Location(clamped.getWorld(), clamped.getX(), to.getY(), clamped.getZ(),
                to.getYaw(), to.getPitch());
    }

    /** The axis through which a segment enters a box and the entry fraction along it. */
    private record SlabHit(int axis, double entry) {
    }

    /**
     * Runs the slab test for the segment. The entry fraction is the maximum of the per-axis
     * entry times; the segment is considered an entry when the entry is within the segment
     * and happens before the exit. Works even when the segment ends outside again, which a
     * fast projectile crossing a claim in one tick does.
     */
    private static @Nullable SlabHit slabEntry(@NotNull Location from, @NotNull Location to,
                                               double x1, double x2, double y1, double y2,
                                               double z1, double z2, boolean useY) {
        double entry = Double.NEGATIVE_INFINITY;
        double exit = Double.POSITIVE_INFINITY;
        int axis = -1;

        double[] x = slab(from.getX(), to.getX(), x1, x2);
        if (x == null) return null;
        if (x[0] > entry) {
            entry = x[0];
            axis = 0;
        }
        exit = Math.min(exit, x[1]);

        if (useY) {
            double[] y = slab(from.getY(), to.getY(), y1, y2);
            if (y == null) return null;
            if (y[0] > entry) {
                entry = y[0];
                axis = 1;
            }
            exit = Math.min(exit, y[1]);
        }

        double[] z = slab(from.getZ(), to.getZ(), z1, z2);
        if (z == null) return null;
        if (z[0] > entry) {
            entry = z[0];
            axis = 2;
        }
        exit = Math.min(exit, z[1]);

        if (axis < 0 || entry > exit || entry > 1.0 || exit < 0.0) {
            return null;
        }
        return new SlabHit(axis, Math.max(0.0, entry));
    }

    /**
     * Entry and exit fractions for one axis, or {@code null} when the segment never reaches
     * the slab. A value of {@link Double#NEGATIVE_INFINITY} means the axis does not constrain
     * the entry (the segment already runs inside the slab).
     */
    private static double @Nullable [] slab(double from, double to, double min, double max) {
        double delta = to - from;
        if (Math.abs(delta) <= EPSILON) {
            if (from < min - EPSILON || from > max + EPSILON) {
                return null;
            }
            return new double[]{Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY};
        }
        double first = (min - from) / delta;
        double second = (max - from) / delta;
        return new double[]{Math.min(first, second), Math.max(first, second)};
    }

    private static @NotNull Location clampOnAxis(@NotNull Location from, @NotNull Location to,
                                                 int axis, double entry, double x1, double x2,
                                                 double y1, double y2, double z1, double z2,
                                                 double margin) {
        double dx = to.getX() - from.getX();
        double dy = to.getY() - from.getY();
        double dz = to.getZ() - from.getZ();
        double x = from.getX() + dx * entry;
        double y = from.getY() + dy * entry;
        double z = from.getZ() + dz * entry;
        if (axis == 0) {
            x = dx > 0 ? x1 - margin : x2 + margin;
        } else if (axis == 1) {
            y = dy > 0 ? y1 - margin : y2 + margin;
        } else {
            z = dz > 0 ? z1 - margin : z2 + margin;
        }
        return new Location(to.getWorld(), x, y, z, to.getYaw(), to.getPitch());
    }

    private static boolean horizontallyInside(@NotNull Location location,
                                              double x1, double x2, double z1, double z2) {
        double x = location.getX();
        double z = location.getZ();
        return x >= x1 - EPSILON && x <= x2 + EPSILON
                && z >= z1 - EPSILON && z <= z2 + EPSILON;
    }

    /**
     * Pushes a position out of a horizontally padded cuboid through the nearest horizontal
     * face. Used to keep a vehicle whose collision box already touches the border at a stable
     * outside position instead of snapping back to a previous position every tick.
     */
    public static @NotNull Location pushOutsideHorizontally(@NotNull Location location,
                                                            @NotNull CuboidDTO cuboid,
                                                            double paddingX, double paddingZ,
                                                            double margin) {
        World world = location.getWorld();
        double x1 = cuboid.x1() - paddingX;
        double x2 = cuboid.x2() + paddingX;
        double z1 = cuboid.z1() - paddingZ;
        double z2 = cuboid.z2() + paddingZ;
        double centerX = (x1 + x2) / 2.0;
        double centerZ = (z1 + z2) / 2.0;
        double dx = location.getX() - centerX;
        double dz = location.getZ() - centerZ;
        if (Math.abs(dx) >= Math.abs(dz)) {
            double x = dx >= 0 ? x2 + margin : x1 - margin;
            return new Location(world, x, location.getY(), location.getZ(),
                    location.getYaw(), location.getPitch());
        }
        double z = dz >= 0 ? z2 + margin : z1 - margin;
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
