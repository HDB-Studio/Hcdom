package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ExplosionSourceCacheTest {

    @AfterEach
    void clearCache() {
        ExplosionProtectionListener.clearBlockExplosionCache();
    }

    private static World world() {
        World world = mock(World.class);
        when(world.getUID()).thenReturn(UUID.randomUUID());
        return world;
    }

    @Test
    void recentSourceIsReused() {
        World world = world();
        Location center = new Location(world, 0, 64, 0);
        ExplosionProtectionListener.rememberBlockExplosion("bed", center, List.of(),
                System.currentTimeMillis());

        assertEquals(1, ExplosionProtectionListener.cachedBlockExplosions());
        assertEquals(Flags.BED_DAMAGE_ENTITY, ExplosionProtectionListener.entityDamageFlag(center));
    }

    @Test
    void expiredSourceIsReturnedAsNullAndRemoved() {
        World world = world();
        Location center = new Location(world, 0, 64, 0);
        ExplosionProtectionListener.rememberBlockExplosion("bed", center, List.of(),
                System.currentTimeMillis() - 5000);

        assertNull(ExplosionProtectionListener.entityDamageFlag(center));
        assertEquals(0, ExplosionProtectionListener.cachedBlockExplosions());
    }

    @Test
    void anyRegionThreadSeesTheRecentSource() throws Exception {
        World world = world();
        Location center = new Location(world, 0, 64, 0);
        ExplosionProtectionListener.rememberBlockExplosion("anchor", center, List.of(),
                System.currentTimeMillis());

        // Folia fires the entity damage on another region thread; the source must still match.
        AtomicReference<Object> other = new AtomicReference<>();
        Thread thread = new Thread(() -> other.set(ExplosionProtectionListener.entityDamageFlag(center)));
        thread.start();
        thread.join(5000);

        assertEquals(Flags.ANCHOR_DAMAGE_ENTITY, other.get());
    }

    @Test
    void damageOutsideTheBlastRadiusIsNotMatched() {
        World world = world();
        Location center = new Location(world, 0, 64, 0);
        ExplosionProtectionListener.rememberBlockExplosion("bed", center, List.of(),
                System.currentTimeMillis());

        assertNull(ExplosionProtectionListener.entityDamageFlag(new Location(world, 200, 64, 200)));
    }

    @Test
    void cacheIsBounded() {
        for (int index = 0; index < 100; index++) {
            World world = world();
            ExplosionProtectionListener.rememberBlockExplosion("bed",
                    new Location(world, 0, 64, 0), List.of(), System.currentTimeMillis());
        }
        assertTrue(ExplosionProtectionListener.cachedBlockExplosions() <= 64);
    }
}
