package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.CuboidDTO;
import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.cache.CacheManager;
import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PotionBoundaryProtectionTest {

    @Test
    void lingeringPotionThrownInsideTheSameClaimIsInternalUse() {
        withDominion(false, world -> assertTrue(PotionBoundaryProtectionListener.isInternalUse(
                new Location(world, 8, 10, 8), new Location(world, 8, 10, 8)),
                "a potion used inside the same claim is internal use"));
    }

    @Test
    void lingeringPotionThrownOutsideIsNotInternalUse() {
        withDominion(false, world -> assertFalse(PotionBoundaryProtectionListener.isInternalUse(
                new Location(world, 30, 10, 8), new Location(world, 8, 10, 8)),
                "a potion that entered from outside stays under the boundary rule"));
    }

    @Test
    void allowedPotionBoundaryHasNothingToExempt() {
        withDominion(true, world -> assertFalse(PotionBoundaryProtectionListener.isInternalUse(
                new Location(world, 8, 10, 8), new Location(world, 8, 10, 8)),
                "when the boundary allows potions there is no denial to exempt"));
    }

    private static void withDominion(boolean envAllowed, CheckedAssertion assertion) {
        World world = mock(World.class);
        DominionDTO dominion = mock(DominionDTO.class);
        when(dominion.getWorld()).thenReturn(world);
        when(dominion.getCuboid()).thenReturn(new CuboidDTO(0, 0, 0, 16, 64, 16));
        when(dominion.getEnvironmentFlagValue())
                .thenReturn(Map.of(Flags.ITEM_BOUNDARY, envAllowed));
        CacheManager manager = mock(CacheManager.class);
        when(manager.getDominion(any(Location.class))).thenReturn(dominion);
        CacheManager previous = CacheManager.instance;
        boolean previousEnable = Flags.ITEM_BOUNDARY.getEnable();
        CacheManager.instance = manager;
        Flags.ITEM_BOUNDARY.setEnable(true);
        try {
            assertion.run(world);
        } finally {
            CacheManager.instance = previous;
            Flags.ITEM_BOUNDARY.setEnable(previousEnable);
        }
    }

    @FunctionalInterface
    private interface CheckedAssertion {
        void run(World world);
    }
}
