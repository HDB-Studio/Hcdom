package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.cache.CacheManager;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.EvokerFangs;
import org.bukkit.entity.Guardian;
import org.bukkit.entity.Warden;
import org.bukkit.event.entity.EntityDamageEvent;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BoundarySpecialAttackTest {

    @Test
    void evokerFangsAreBlockedInsideADeniedClaim() {
        withDeniedClaim(true, world -> assertTrue(
                EntityProtectionListener.boundaryBlockedSpecialAttack(
                        mock(EvokerFangs.class),
                        EntityDamageEvent.DamageCause.ENTITY_ATTACK,
                        new Location(world, 8, 10, 8))));
    }

    @Test
    void sonicBoomAndGuardianLaserFollowTheSameBoundary() {
        withDeniedClaim(true, world -> {
            assertTrue(EntityProtectionListener.boundaryBlockedSpecialAttack(
                    mock(Warden.class),
                    EntityDamageEvent.DamageCause.SONIC_BOOM,
                    new Location(world, 8, 10, 8)));
            assertTrue(EntityProtectionListener.boundaryBlockedSpecialAttack(
                    mock(Guardian.class),
                    EntityDamageEvent.DamageCause.MAGIC,
                    new Location(world, 8, 10, 8)));
        });
    }

    @Test
    void specialAttacksWorkWhenTheBoundaryAllowsThem() {
        withDeniedClaim(false, world -> assertFalse(
                EntityProtectionListener.boundaryBlockedSpecialAttack(
                        mock(EvokerFangs.class),
                        EntityDamageEvent.DamageCause.ENTITY_ATTACK,
                        new Location(world, 8, 10, 8))));
    }

    private static void withDeniedClaim(boolean denied, CheckedAssertion assertion) {
        World world = mock(World.class);
        DominionDTO dominion = mock(DominionDTO.class);
        when(dominion.getEnvironmentFlagValue())
                .thenReturn(Map.of(Flags.ITEM_BOUNDARY, !denied));
        CacheManager manager = mock(CacheManager.class);
        when(manager.getDominion(any(Location.class))).thenReturn(dominion);
        CacheManager previous = CacheManager.instance;
        CacheManager.instance = manager;
        try {
            assertion.run(world);
        } finally {
            CacheManager.instance = previous;
        }
    }

    @FunctionalInterface
    private interface CheckedAssertion {
        void run(World world);
    }
}
