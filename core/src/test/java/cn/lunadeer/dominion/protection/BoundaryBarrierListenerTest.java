package cn.lunadeer.dominion.protection;

import org.bukkit.entity.Cow;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class BoundaryBarrierListenerTest {

    @Test
    void boundarySwitchCoversItemsProjectilesTntAndFallingBlocks() {
        assertTrue(BoundaryBarrierListener.isBoundaryEntity(mock(Item.class)));
        assertTrue(BoundaryBarrierListener.isBoundaryEntity(mock(Projectile.class)));
        assertTrue(BoundaryBarrierListener.isBoundaryEntity(mock(TNTPrimed.class)),
                "ignited TNT must be pushed back like a projectile");
        assertTrue(BoundaryBarrierListener.isBoundaryEntity(mock(FallingBlock.class)),
                "falling blocks (for example a falling needle) must be pushed back");
    }

    @Test
    void livingEntitiesAndPlayersAreNotPartOfTheBarrier() {
        assertFalse(BoundaryBarrierListener.isBoundaryEntity(mock(Player.class)));
        assertFalse(BoundaryBarrierListener.isBoundaryEntity(mock(Cow.class)));
        assertFalse(BoundaryBarrierListener.isBoundaryEntity(null));
    }
}
