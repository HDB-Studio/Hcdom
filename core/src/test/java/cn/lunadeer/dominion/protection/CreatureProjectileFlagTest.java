package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CreatureProjectileFlagTest {

    @Test
    void breezeWindChargeUsesTheBreezeSwitch() {
        assertEquals(Flags.BREEZE_SHOOT_WIND_CHARGE,
                CreatureProtectionListener.projectileLaunchFlag("WIND_CHARGE", "BREEZE"));
        assertEquals(Flags.BREEZE_SHOOT_WIND_CHARGE,
                CreatureProtectionListener.projectileLaunchFlag("BREEZE_WIND_CHARGE", "BREEZE"));
    }

    @Test
    void otherCreatureProjectilesUseTheGenericSwitch() {
        assertEquals(Flags.MOB_PROJECTILE,
                CreatureProtectionListener.projectileLaunchFlag("ARROW", "SKELETON"));
        assertEquals(Flags.MOB_PROJECTILE,
                CreatureProtectionListener.projectileLaunchFlag("FIREBALL", "BLAZE"));
        assertEquals(Flags.MOB_PROJECTILE,
                CreatureProtectionListener.projectileLaunchFlag("WIND_CHARGE", "PLAYER"));
    }
}
