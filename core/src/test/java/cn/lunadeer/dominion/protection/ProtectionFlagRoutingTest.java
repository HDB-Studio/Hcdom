package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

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
        assertEquals(Flags.WITHER_EXPLODE, ExplosionProtectionListener.explosionFlag("WITHER"));
        assertEquals(Flags.WITHER_EXPLODE, ExplosionProtectionListener.explosionFlag("WITHER_SKULL"));
        assertEquals(Flags.ENDER_CRYSTAL_EXPLODE, ExplosionProtectionListener.explosionFlag("ENDER_CRYSTAL"));
        assertEquals(Flags.FIREBALL_EXPLODE, ExplosionProtectionListener.explosionFlag("DRAGON_FIREBALL"));
        assertNull(ExplosionProtectionListener.explosionFlag("WIND_CHARGE"));
    }

    @Test
    void hangingEntityDamageFlagsAreMappedPerSource() {
        assertEquals(Flags.CREEPER_EXPLODE,
                EntityProtectionListener.explosionHangingFlag("SULFUR_CUBE"));
        assertEquals(Flags.TNT_DAMAGE_HANGING_ENTITY,
                EntityProtectionListener.explosionHangingFlag("TNT"));
        assertEquals(Flags.WITHER_EXPLODE,
                EntityProtectionListener.explosionHangingFlag("WITHER_SKULL"));
        assertEquals(Flags.ENDER_CRYSTAL_DAMAGE_HANGING_ENTITY,
                EntityProtectionListener.explosionHangingFlag("ENDER_CRYSTAL"));
        assertEquals(Flags.FIREBALL_DAMAGE_HANGING_ENTITY,
                EntityProtectionListener.explosionHangingFlag("SMALL_FIREBALL"));
    }

    @Test
    void nonExplosiveRemoversAreIgnored() {
        assertNull(EntityProtectionListener.explosionHangingFlag("ARROW"));
        assertNull(EntityProtectionListener.explosionHangingFlag("PLAYER"));
    }
}
