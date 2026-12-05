package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Cow;
import org.bukkit.entity.DragonFireball;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.entity.Trident;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    @Test
    void droppedEntitiesAndProjectilesUseDifferentBoundarySwitches() {
        assertEquals(Flags.DROP_BOUNDARY, BoundaryBarrierListener.boundaryFlag(mock(Item.class)));
        assertEquals(Flags.DROP_BOUNDARY, BoundaryBarrierListener.boundaryFlag(mock(ExperienceOrb.class)));
        assertEquals(Flags.ITEM_BOUNDARY, BoundaryBarrierListener.boundaryFlag(mock(Arrow.class)));
        assertEquals(Flags.ITEM_BOUNDARY, BoundaryBarrierListener.boundaryFlag(mock(TNTPrimed.class)));
    }

    @Test
    void explosiveProjectilesAreDetonatedWhileImpactProjectilesKeepTheirOwnEffect() {
        Fireball fireball = mock(Fireball.class);
        when(fireball.getType()).thenReturn(EntityType.FIREBALL);
        assertTrue(BoundaryBarrierListener.isExplosiveProjectile(fireball));

        Firework firework = mock(Firework.class);
        when(firework.getType()).thenReturn(EntityType.FIREWORK);
        assertTrue(BoundaryBarrierListener.isExplosiveProjectile(firework));

        Snowball snowball = mock(Snowball.class);
        when(snowball.getType()).thenReturn(EntityType.SNOWBALL);
        assertFalse(BoundaryBarrierListener.isExplosiveProjectile(snowball));

        DragonFireball dragonFireball = mock(DragonFireball.class);
        when(dragonFireball.getType()).thenReturn(EntityType.DRAGON_FIREBALL);
        assertFalse(BoundaryBarrierListener.isExplosiveProjectile(dragonFireball),
                "a dragon fireball must leave its breath cloud instead of a generic explosion");
    }
}
