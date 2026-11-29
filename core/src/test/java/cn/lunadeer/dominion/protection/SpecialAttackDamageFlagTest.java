package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.bukkit.entity.Cow;
import org.bukkit.entity.EvokerFangs;
import org.bukkit.entity.Guardian;
import org.bukkit.entity.Player;
import org.bukkit.entity.Warden;
import org.bukkit.event.entity.EntityDamageEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;

class SpecialAttackDamageFlagTest {

    @Test
    void evokerFangsUseTheirOwnSwitch() {
        assertEquals(Flags.EVOKER_FANGS_DAMAGE, EntityProtectionListener.specialAttackDamageFlag(
                EntityDamageEvent.DamageCause.ENTITY_ATTACK, mock(EvokerFangs.class)));
    }

    @Test
    void wardenSonicBoomUsesItsOwnSwitch() {
        assertEquals(Flags.WARDEN_SONIC_BOOM_DAMAGE, EntityProtectionListener.specialAttackDamageFlag(
                EntityDamageEvent.DamageCause.SONIC_BOOM, mock(Warden.class)));
        assertEquals(Flags.WARDEN_SONIC_BOOM_DAMAGE, EntityProtectionListener.specialAttackDamageFlag(
                EntityDamageEvent.DamageCause.SONIC_BOOM, null),
                "the sonic boom cause is unique to the warden");
    }

    @Test
    void guardianLaserUsesItsOwnSwitch() {
        assertEquals(Flags.GUARDIAN_LASER_DAMAGE, EntityProtectionListener.specialAttackDamageFlag(
                EntityDamageEvent.DamageCause.MAGIC, mock(Guardian.class)));
    }

    @Test
    void ordinaryCreatureDamageKeepsTheGeneralSwitches() {
        assertNull(EntityProtectionListener.specialAttackDamageFlag(
                EntityDamageEvent.DamageCause.ENTITY_ATTACK, mock(Cow.class)));
        assertNull(EntityProtectionListener.specialAttackDamageFlag(
                EntityDamageEvent.DamageCause.ENTITY_ATTACK, mock(Player.class)));
    }
}
