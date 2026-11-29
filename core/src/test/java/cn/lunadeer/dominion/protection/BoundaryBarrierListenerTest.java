package cn.lunadeer.dominion.protection;

import org.bukkit.entity.Arrow;
import org.bukkit.entity.Cow;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.entity.Trident;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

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

    @Test
    void potionsAreLeftToTheirOwnBoundaryListener() {
        assertFalse(BoundaryBarrierListener.isBoundaryEntity(mock(ThrownPotion.class)),
                "potions must not be frozen by the item barrier");
    }

    @Test
    void persistentProjectilesAreStoppedWhileImpactProjectilesAreRemoved() {
        Arrow arrow = mock(Arrow.class);
        when(arrow.getType()).thenReturn(EntityType.ARROW);
        assertTrue(BoundaryBarrierListener.leavesEntityBehind(arrow));

        Trident trident = mock(Trident.class);
        when(trident.getType()).thenReturn(EntityType.TRIDENT);
        assertTrue(BoundaryBarrierListener.leavesEntityBehind(trident));

        Fireball fireball = mock(Fireball.class);
        when(fireball.getType()).thenReturn(EntityType.FIREBALL);
        assertFalse(BoundaryBarrierListener.leavesEntityBehind(fireball),
                "a fireball disappears on impact and must not hover at the border");

        Snowball snowball = mock(Snowball.class);
        when(snowball.getType()).thenReturn(EntityType.SNOWBALL);
        assertFalse(BoundaryBarrierListener.leavesEntityBehind(snowball));
    }
}
