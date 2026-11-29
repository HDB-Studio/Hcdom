package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.Ghast;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Guards the explosion-source routing that used to live in four version-specific listener
 * classes. Those classes were removed, so this test makes sure their coverage (including the
 * sulfur cube) stays in the shared listeners.
 */
class ProtectionFlagRoutingTest {

    @Test
    void sulfurCubeUsesTheCreeperBlockDamageFlag() {
        assertEquals(Flags.CREEPER_EXPLODE, ExplosionProtectionListener.explosionFlag("SULFUR_CUBE"));
        assertEquals(Flags.CREEPER_EXPLODE, ExplosionProtectionListener.explosionFlag("CREEPER"));
    }

    @Test
    void blockDamageFlagsAreMappedPerSource() {
        assertEquals(Flags.TNT_EXPLODE, ExplosionProtectionListener.explosionFlag("TNT"));
        assertEquals(Flags.TNT_EXPLODE, ExplosionProtectionListener.explosionFlag("TNT_MINECART"));
        assertEquals(Flags.WITHER_BREAK_BLOCK, ExplosionProtectionListener.explosionFlag("WITHER"));
        assertEquals(Flags.WITHER_BREAK_BLOCK, ExplosionProtectionListener.explosionFlag("WITHER_SKULL"));
        assertEquals(Flags.ENDER_CRYSTAL_EXPLODE, ExplosionProtectionListener.explosionFlag("ENDER_CRYSTAL"));
        assertEquals(Flags.FIREBALL_EXPLODE, ExplosionProtectionListener.explosionFlag("DRAGON_FIREBALL"));
        assertNull(ExplosionProtectionListener.explosionFlag("WIND_CHARGE"));
    }

    @Test
    void hangingEntityDamageFlagsAreMappedPerSource() {
        assertEquals(Flags.CREEPER_EXPLODE,
                EntityProtectionListener.explosionHangingFlag("SULFUR_CUBE"));
        assertEquals(Flags.TNT_DAMAGE_ENTITY,
                EntityProtectionListener.explosionHangingFlag("TNT"));
        assertEquals(Flags.WITHER_BREAK_BLOCK,
                EntityProtectionListener.explosionHangingFlag("WITHER_SKULL"));
        assertEquals(Flags.ENDER_CRYSTAL_DAMAGE_ENTITY,
                EntityProtectionListener.explosionHangingFlag("ENDER_CRYSTAL"));
        assertEquals(Flags.FIREBALL_DAMAGE_ENTITY,
                EntityProtectionListener.explosionHangingFlag("SMALL_FIREBALL"));
    }

    @Test
    void bedAndAnchorDamageAreSplitBySource() {
        assertEquals("bed", ExplosionProtectionListener.blockExplosionKind(org.bukkit.Material.RED_BED));
        assertEquals("anchor", ExplosionProtectionListener.blockExplosionKind(org.bukkit.Material.RESPAWN_ANCHOR));
        assertEquals("other", ExplosionProtectionListener.blockExplosionKind(org.bukkit.Material.STONE));

        assertEquals(Flags.BED_EXPLODE, ExplosionProtectionListener.blockExplosionFlag("bed"));
        assertEquals(Flags.ANCHOR_EXPLODE, ExplosionProtectionListener.blockExplosionFlag("anchor"));
        assertNull(ExplosionProtectionListener.blockExplosionFlag("other"),
                "an unknown block explosion must not be treated as a bed");
        assertEquals(Flags.BED_DAMAGE_ENTITY, ExplosionProtectionListener.entityDamageFlag("bed"));
        assertEquals(Flags.ANCHOR_DAMAGE_ENTITY, ExplosionProtectionListener.entityDamageFlag("anchor"));
        assertNull(ExplosionProtectionListener.entityDamageFlag("other"));
    }

    @Test
    void onlyAGhastShotFireballUsesTheGhastBranchSwitch() {
        Fireball ghastBall = mock(Fireball.class);
        when(ghastBall.getShooter()).thenReturn(mock(Ghast.class));
        Fireball playerBall = mock(Fireball.class);
        when(playerBall.getShooter()).thenReturn(mock(Player.class));

        assertTrue(ProtectionSupport.isGhastFireball(ghastBall));
        assertFalse(ProtectionSupport.isGhastFireball(playerBall),
                "a fire charge fired by a player is the same entity type as a ghast fireball");
        assertFalse(ProtectionSupport.isGhastFireball(null));
    }

    @Test
    void dedicatedExplosionSwitchIsSelectedBeforeGenericCreatureSwitches() {
        Player player = mock(Player.class);
        when(player.getType()).thenReturn(EntityType.PLAYER);
        Entity creeper = mock(Entity.class);
        when(creeper.getType()).thenReturn(EntityType.CREEPER);
        assertEquals(Flags.CREEPER_EXPLODE, EntityProtectionListener.explosionDamageFlag(player, creeper));

        ArmorStand armorStand = mock(ArmorStand.class);
        Entity crystal = mock(Entity.class);
        when(crystal.getType()).thenReturn(EntityType.ENDER_CRYSTAL);
        assertEquals(Flags.ENDER_CRYSTAL_DAMAGE_ENTITY,
                EntityProtectionListener.explosionDamageFlag(armorStand, crystal),
                "armor stand damage now shares the source's entity switch");

        Entity zombie = mock(Entity.class);
        when(zombie.getType()).thenReturn(EntityType.ZOMBIE);
        assertNull(EntityProtectionListener.explosionDamageFlag(player, zombie),
                "a plain monster hit stays with the generic switches");
    }

    @Test
    void fireworkDamageCoversDecorativeEntities() {
        ArmorStand armorStand = mock(ArmorStand.class);
        Entity firework = mock(Entity.class);
        when(firework.getType()).thenReturn(EntityType.FIREWORK);

        assertEquals(Flags.FIREWORK_DAMAGE_ENTITY,
                EntityProtectionListener.explosionDamageFlag(armorStand, firework),
                "a firework must not leave armor stands unprotected");
    }

    @Test
    void nonExplosiveRemoversAreIgnored() {
        assertNull(EntityProtectionListener.explosionHangingFlag("ARROW"));
        assertNull(EntityProtectionListener.explosionHangingFlag("PLAYER"));
    }
}
