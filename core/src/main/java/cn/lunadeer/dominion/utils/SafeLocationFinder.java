package cn.lunadeer.dominion.utils;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Finds a standable spot near a target location.
 * <p>
 * The search is bounded in every dimension: a horizontal radius, a vertical radius, a node
 * budget and a wall-clock budget. When no safe spot exists inside those bounds the method
 * returns {@code null} so callers can refuse the teleport instead of dropping the player
 * onto lava, into a wall or into thin air.
 */
public final class SafeLocationFinder {

    /** Horizontal search radius in blocks. */
    public static final int DEFAULT_RADIUS = 8;
    /**
     * Vertical search radius in blocks.
     * <p>
     * A dominion whose teleport point is {@code default} targets the Y midpoint of its cuboid,
     * which is around y=128 for a full-height dominion. The terrain surface can be far below
     * that, so the radius must span the whole modern world height (-64..320). The node and
     * time budgets still bound the search, and the vertical-first ordering keeps it cheap
     * because the column is explored before any sideways step.
     */
    public static final int DEFAULT_VERTICAL_RADIUS = 384;
    /** Maximum number of examined blocks. */
    public static final int DEFAULT_MAX_NODES = 4096;
    /** Maximum wall-clock time for one search. */
    public static final long DEFAULT_BUDGET_MILLIS = 50L;

    /** Blocks that stand on solid ground but still hurt or trap the player. */
    private static final Set<Material> DANGEROUS = EnumSet.of(
            Material.LAVA,
            Material.FIRE,
            Material.SOUL_FIRE,
            Material.MAGMA_BLOCK,
            Material.CACTUS,
            Material.SWEET_BERRY_BUSH,
            Material.POWDER_SNOW,
            Material.WITHER_ROSE,
            Material.CAMPFIRE,
            Material.SOUL_CAMPFIRE,
            Material.NETHER_PORTAL,
            Material.END_PORTAL,
            Material.COBWEB
    );

    private SafeLocationFinder() {
    }

    /**
     * Finds the nearest safe standing location using the default search budget.
     *
     * @param originalLocation the target location; its world must be non-null
     * @return a safe location, or {@code null} when nothing standable was found
     */
    public static @Nullable Location findNearestSafeLocation(@Nullable Location originalLocation) {
        return findNearestSafeLocation(originalLocation, DEFAULT_RADIUS, DEFAULT_VERTICAL_RADIUS,
                DEFAULT_MAX_NODES, DEFAULT_BUDGET_MILLIS);
    }

    /**
     * Finds the nearest safe standing location inside an explicit budget.
     *
     * @return a safe location, or {@code null} when the budget was exhausted without a hit
     */
    public static @Nullable Location findNearestSafeLocation(@Nullable Location originalLocation,
                                                             int horizontalRadius, int verticalRadius,
                                                             int maxNodes, long budgetMillis) {
        if (originalLocation == null) return null;
        World world = originalLocation.getWorld();
        if (world == null) return null;

        int startX = (int) Math.floor(originalLocation.getX());
        int startY = (int) Math.floor(originalLocation.getY());
        int startZ = (int) Math.floor(originalLocation.getZ());
        long deadline = System.nanoTime() + budgetMillis * 1_000_000L;

        // The dominant real case: a dominion teleport point defaults to the Y midpoint of its
        // cuboid, and the floor is almost always straight below. Walking the target column
        // first is deterministic and cheap, while a purely distance-ranked 3D flood would
        // spend its node budget fanning out sideways before reaching a deep floor.
        Location inColumn = findInColumn(world, originalLocation, startX, startY, startZ,
                verticalRadius, deadline);
        if (inColumn != null) return inColumn;
        if (System.nanoTime() > deadline) return null;

        PriorityQueue<BlockPosition> queue = new PriorityQueue<>(Comparator.comparingDouble(
                position -> priority(position, startX, startY, startZ)));
        Set<BlockPosition> visited = new HashSet<>();
        BlockPosition start = new BlockPosition(startX, startY, startZ);
        queue.add(start);
        visited.add(start);

        int examined = 0;
        while (!queue.isEmpty() && examined < maxNodes) {
            if ((examined & 0x3F) == 0 && System.nanoTime() > deadline) return null;
            BlockPosition current = queue.poll();
            examined++;

            Location standable = standableAt(world, originalLocation, current);
            if (standable != null) return standable;
            addNeighbors(current, queue, visited, world, startX, startY, startZ, horizontalRadius, verticalRadius);
        }
        return null;
    }

    /**
     * Scans the column under the target, downward first and then upward.
     * <p>
     * Positions outside the world height are rejected without any block read, so the walk
     * stays cheap even when the requested vertical radius exceeds the world height.
     */
    private static @Nullable Location findInColumn(World world, Location originalLocation,
                                                   int x, int startY, int z,
                                                   int verticalRadius, long deadline) {
        Location start = standableAt(world, originalLocation, new BlockPosition(x, startY, z));
        if (start != null) return start;
        for (int step = 1; step <= verticalRadius; step++) {
            if ((step & 0x3F) == 0 && System.nanoTime() > deadline) return null;
            Location down = standableAt(world, originalLocation, new BlockPosition(x, startY - step, z));
            if (down != null) return down;
            Location up = standableAt(world, originalLocation, new BlockPosition(x, startY + step, z));
            if (up != null) return up;
        }
        return null;
    }

    private static @Nullable Location standableAt(World world, Location originalLocation, BlockPosition position) {
        if (!isStandable(world, position)) return null;
        return new Location(world, position.x + 0.5, position.y, position.z + 0.5,
                originalLocation.getYaw(), originalLocation.getPitch());
    }

    private static void addNeighbors(BlockPosition pos, PriorityQueue<BlockPosition> queue, Set<BlockPosition> visited,
                                     World world, int startX, int startY, int startZ,
                                     int horizontalRadius, int verticalRadius) {
        int[][] directions = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (int[] dir : directions) {
            int nx = pos.x + dir[0];
            int ny = pos.y + dir[1];
            int nz = pos.z + dir[2];

            if (ny < world.getMinHeight() || ny >= world.getMaxHeight()) continue;
            if (Math.abs(nx - startX) > horizontalRadius || Math.abs(nz - startZ) > horizontalRadius) continue;
            if (Math.abs(ny - startY) > verticalRadius) continue;

            BlockPosition neighbor = new BlockPosition(nx, ny, nz);
            if (visited.add(neighbor)) {
                queue.add(neighbor);
            }
        }
    }

    /**
     * A standing position needs solid, non-harmful ground, two passable blocks for the body
     * and the head, and no liquid or harmful block in either of them.
     */
    private static boolean isStandable(World world, BlockPosition position) {
        if (position.y - 1 < world.getMinHeight() || position.y + 1 >= world.getMaxHeight()) return false;
        Block ground = world.getBlockAt(position.x, position.y - 1, position.z);
        if (!isSafeGround(ground.getType())) return false;
        return isFreeSpace(world.getBlockAt(position.x, position.y, position.z).getType())
                && isFreeSpace(world.getBlockAt(position.x, position.y + 1, position.z).getType());
    }

    private static boolean isSafeGround(Material type) {
        if (!type.isSolid() || DANGEROUS.contains(type)) return false;
        // A block above the ground must not be a damaging floor either.
        return true;
    }

    private static boolean isFreeSpace(Material type) {
        if (DANGEROUS.contains(type)) return false;
        if (type == Material.WATER || type == Material.LAVA || type == Material.BUBBLE_COLUMN) return false;
        return !type.isSolid();
    }

    /**
     * Prefers exploring vertically first: the target is often the Y midpoint of a dominion,
     * so reaching the ground in the same column is cheaper than drifting sideways.
     */
    private static double priority(BlockPosition position, int startX, int startY, int startZ) {
        double dx = position.x - startX;
        double dz = position.z - startZ;
        double dy = position.y - startY;
        return (dx * dx + dz * dz) * 16.0 + dy * dy;
    }

    private record BlockPosition(int x, int y, int z) {
    }
}
