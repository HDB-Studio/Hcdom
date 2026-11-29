package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class ExplosionSourceCacheTest {

    @AfterEach
    void clearCache() {
        ExplosionProtectionListener.clearBlockExplosionCache();
    }

    @Test
    void currentThreadReusesTheRecentSource() {
        World world = mock(World.class);
        Location center = new Location(world, 0, 64, 0);
        ExplosionProtectionListener.rememberBlockExplosion("bed", center, List.of(),
                System.currentTimeMillis());

        assertEquals(1, ExplosionProtectionListener.cachedBlockExplosions());
        assertEquals(Flags.BED_DAMAGE_ENTITY, ExplosionProtectionListener.entityDamageFlag(center));
    }

    @Test
    void expiredSourceIsReturnedAsNullAndRemoved() {
        World world = mock(World.class);
        Location center = new Location(world, 0, 64, 0);
        ExplosionProtectionListener.rememberBlockExplosion("bed", center, List.of(),
                System.currentTimeMillis() - 5000);

        assertNull(ExplosionProtectionListener.entityDamageFlag(center));
        assertEquals(0, ExplosionProtectionListener.cachedBlockExplosions());
    }

    @Test
    void otherThreadsDoNotSeeTheSource() throws Exception {
        World world = mock(World.class);
        Location center = new Location(world, 0, 64, 0);
        ExplosionProtectionListener.rememberBlockExplosion("bed", center, List.of(),
                System.currentTimeMillis());

        AtomicReference<Object> other = new AtomicReference<>();
        Thread thread = new Thread(() -> other.set(ExplosionProtectionListener.entityDamageFlag(center)));
        thread.start();
        thread.join(5000);

        assertNull(other.get());
    }

    @Test
    void cacheIsBounded() throws Exception {
        World world = mock(World.class);
        Location center = new Location(world, 0, 64, 0);
        for (int index = 0; index < 100; index++) {
            Thread thread = new Thread(() -> ExplosionProtectionListener.rememberBlockExplosion(
                    "bed", center, List.of(), System.currentTimeMillis()));
            thread.start();
            thread.join(5000);
        }
        assertTrue(ExplosionProtectionListener.cachedBlockExplosions() <= 64);
    }
}
