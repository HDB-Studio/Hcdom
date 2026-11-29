package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;

class PressurePlateProtectionListenerTest {

    @Test
    void pressurePlateEntitiesAreClassifiedByType() {
        assertEquals(Flags.TRIG_PRESSURE_PROJ,
                PressurePlateProtectionListener.pressureFlagFor(mock(Arrow.class)));
        assertEquals(Flags.TRIG_PRESSURE_DROP,
                PressurePlateProtectionListener.pressureFlagFor(mock(Item.class)));
        assertEquals(Flags.TRIG_PRESSURE_MOB,
                PressurePlateProtectionListener.pressureFlagFor(mock(Zombie.class)));
    }

    @Test
    void playersAndUnknownEntitiesKeepTheirExistingHandling() {
        assertNull(PressurePlateProtectionListener.pressureFlagFor(mock(Player.class)),
                "players are handled by PlayerInteractEvent");
        assertNull(PressurePlateProtectionListener.pressureFlagFor(null));
    }
}
