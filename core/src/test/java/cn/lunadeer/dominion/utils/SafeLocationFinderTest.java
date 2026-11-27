package cn.lunadeer.dominion.utils;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * R11 acceptance coverage: the safe teleport search must never hand back a known-dangerous
 * coordinate, must respect the world bounds, and must stay inside its node budget.
 */
class SafeLocationFinderTest {

    /** Minimal in-memory world: only explicitly placed blocks are non-air. */
    private static final class FakeWorld {
        private final World world = mock(World.class);
        private final Map<String, Material> placed = new HashMap<>();
        private final EnumMap<Material, Block> blockMocks = new EnumMap<>(Material.class);
        private final AtomicInteger reads = new AtomicInteger();
        private final int minY;
        private final int maxY;

        private FakeWorld(int minY, int maxY) {
            this.minY = minY;
            this.maxY = maxY;
            when(world.getMinHeight()).thenReturn(minY);
            when(world.getMaxHeight()).thenReturn(maxY);
            when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenAnswer(invocation -> {
                reads.incrementAndGet();
                int x = invocation.getArgument(0);
                int y = invocation.getArgument(1);
                int z = invocation.getArgument(2);
                Material type = placed.getOrDefault(x + ":" + y + ":" + z, Material.AIR);
                return blockMocks.computeIfAbsent(type, material -> {
                    Block block = mock(Block.class);
                    when(block.getType()).thenReturn(material);
                    return block;
                });
            });
        }

        /** Fills a full horizontal layer so the search has a consistent test fixture. */
        private FakeWorld layer(int y, Material type, int radius) {
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    placed.put(x + ":" + y + ":" + z, type);
                }
            }
            return this;
        }

        private FakeWorld solid(Material type) {
            for (int y = minY; y < maxY; y++) {
                layer(y, type, SafeLocationFinder.DEFAULT_RADIUS + 2);
            }
            return this;
        }
    }

    @Test
    void airTargetIsRejectedInsteadOfReturningTheDangerousOrigin() {
        FakeWorld fake = new FakeWorld(-64, 320);
        Location target = new Location(fake.world, 0, 100, 0);

        assertNull(SafeLocationFinder.findNearestSafeLocation(target),
                "a target with no standable spot must be refused, never echoed back");
        assertTrue(fake.reads.get() <= readBudget(),
                "an all-air world must be bounded by the node budget, read " + fake.reads.get());
    }

    @Test
    void groundFarBelowTheDominionMidpointIsStillFound() {
        // A full-height dominion reports its cuboid Y midpoint as the default teleport point,
        // while the terrain surface can be much lower than the old 64-block vertical budget.
        FakeWorld fake = new FakeWorld(-64, 320).layer(20, Material.STONE, SafeLocationFinder.DEFAULT_RADIUS + 2);
        Location target = new Location(fake.world, 0, 128, 0);

        Location safe = SafeLocationFinder.findNearestSafeLocation(target);

        assertNotNull(safe, "ground 108 blocks below the target must still be reachable");
        assertEquals(21, safe.getBlockY(), "the player must stand on top of the y=20 stone layer");
        assertTrue(safe.getBlockY() - 1 >= fake.minY && safe.getBlockY() + 1 < fake.maxY,
                "the result must stay inside the world height");
    }

    @Test
    void voidTargetIsRejected() {
        FakeWorld fake = new FakeWorld(0, 320);
        Location target = new Location(fake.world, 0, 0, 0);

        assertNull(SafeLocationFinder.findNearestSafeLocation(target),
                "there is no floor below the world minimum, so the teleport must be refused");
    }

    @Test
    void lavaBodySpaceIsNeverChosen() {
        FakeWorld fake = new FakeWorld(-64, 320)
                .layer(63, Material.STONE, SafeLocationFinder.DEFAULT_RADIUS + 2)
                .layer(64, Material.LAVA, SafeLocationFinder.DEFAULT_RADIUS + 2)
                .layer(65, Material.LAVA, SafeLocationFinder.DEFAULT_RADIUS + 2);
        Location target = new Location(fake.world, 0, 64, 0);

        assertNull(SafeLocationFinder.findNearestSafeLocation(target),
                "standing inside lava must never be reported as safe");
    }

    @Test
    void dangerousGroundIsNeverChosen() {
        FakeWorld fake = new FakeWorld(-64, 320)
                .layer(63, Material.MAGMA_BLOCK, SafeLocationFinder.DEFAULT_RADIUS + 2);
        Location target = new Location(fake.world, 0, 64, 0);

        assertNull(SafeLocationFinder.findNearestSafeLocation(target),
                "magma blocks deal damage and must not count as safe ground");
    }

    @Test
    void sealedRockIsBoundedAndRejected() {
        // A small fully solid world keeps the fixture cheap: there is no free space anywhere.
        FakeWorld fake = new FakeWorld(0, 8).solid(Material.STONE);
        Location target = new Location(fake.world, 0, 4, 0);

        assertNull(SafeLocationFinder.findNearestSafeLocation(target),
                "a fully solid volume has no standable spot");
        assertTrue(fake.reads.get() <= readBudget(),
                "the sealed-rock search must stay inside the node budget, read " + fake.reads.get());
    }

    @Test
    void nullAndWorldlessTargetsAreRejected() {
        assertNull(SafeLocationFinder.findNearestSafeLocation(null));
        assertNull(SafeLocationFinder.findNearestSafeLocation(new Location(null, 0, 0, 0)));
    }

    /** Column walk plus 3D flood, three block reads per examined position. */
    private static long readBudget() {
        long positions = SafeLocationFinder.DEFAULT_MAX_NODES
                + 2L * SafeLocationFinder.DEFAULT_VERTICAL_RADIUS + 8;
        return positions * 3;
    }
}
