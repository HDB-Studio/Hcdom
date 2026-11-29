package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.bukkit.event.entity.EntityDamageEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class BurnProtectionListenerTest {

    @Test
    void fireDamageUsesTheFireSwitch() {
        assertEquals(Flags.BURN_ENTITY_FIRE,
                BurnProtectionListener.burnFlagFor(EntityDamageEvent.DamageCause.FIRE));
        assertEquals(Flags.BURN_ENTITY_FIRE,
                BurnProtectionListener.burnFlagFor(EntityDamageEvent.DamageCause.FIRE_TICK));
    }

    @Test
    void lavaAndHotFloorDamageUseTheLavaSwitch() {
        assertEquals(Flags.BURN_ENTITY_LAVA,
                BurnProtectionListener.burnFlagFor(EntityDamageEvent.DamageCause.LAVA));
        assertEquals(Flags.BURN_ENTITY_LAVA,
                BurnProtectionListener.burnFlagFor(EntityDamageEvent.DamageCause.HOT_FLOOR));
    }

    @Test
    void unrelatedDamageIsIgnored() {
        assertNull(BurnProtectionListener.burnFlagFor(EntityDamageEvent.DamageCause.FALL));
        assertNull(BurnProtectionListener.burnFlagFor(EntityDamageEvent.DamageCause.ENTITY_ATTACK));
    }
}
