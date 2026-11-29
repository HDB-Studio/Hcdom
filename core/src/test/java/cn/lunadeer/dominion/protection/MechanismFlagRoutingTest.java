package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MechanismFlagRoutingTest {

    @Test
    void listedProjectilesCanActivateTargets() {
        for (String type : List.of("ARROW", "SPECTRAL_ARROW", "TRIDENT", "SNOWBALL", "EGG",
                "ENDER_PEARL", "EXPERIENCE_BOTTLE", "SPLASH_POTION", "LINGERING_POTION",
                "FIREBALL", "FIREWORK", "LLAMA_SPIT", "EYE_OF_ENDER")) {
            assertTrue(MechanismTriggerProtectionListener.isTargetProjectile(type), type);
        }
        assertFalse(MechanismTriggerProtectionListener.isTargetProjectile("ZOMBIE"));
        assertFalse(MechanismTriggerProtectionListener.isTargetProjectile("ITEM"));
    }

    @Test
    void breezeWindChargeUsesItsOwnInteractionSwitch() {
        assertEquals(Flags.BREEZE_WIND_CHARGE_INTERACT,
                MechanismTriggerProtectionListener.windChargeFlag("WIND_CHARGE", "BREEZE"));
        assertEquals(Flags.BREEZE_WIND_CHARGE_INTERACT,
                MechanismTriggerProtectionListener.windChargeFlag("BREEZE_WIND_CHARGE", "BREEZE"));
        assertEquals(Flags.WIND_CHARGE_INTERACT,
                MechanismTriggerProtectionListener.windChargeFlag("WIND_CHARGE", "PLAYER"));
        assertEquals(Flags.WIND_CHARGE_INTERACT,
                MechanismTriggerProtectionListener.windChargeFlag("WIND_CHARGE", null));
        assertNull(MechanismTriggerProtectionListener.windChargeFlag("ARROW", "SKELETON"));
    }

    @Test
    void interactableBlocksAreDetected() {
        assertTrue(MechanismTriggerProtectionListener.isInteractable(Material.STONE_BUTTON));
        assertTrue(MechanismTriggerProtectionListener.isInteractable(Material.LEVER));
        assertTrue(MechanismTriggerProtectionListener.isInteractable(Material.OAK_DOOR));
        assertTrue(MechanismTriggerProtectionListener.isInteractable(Material.OAK_PRESSURE_PLATE));
        assertTrue(MechanismTriggerProtectionListener.isInteractable(Material.BELL));
        assertTrue(MechanismTriggerProtectionListener.isInteractable(Material.CANDLE));
        assertTrue(MechanismTriggerProtectionListener.isInteractable(Material.WHITE_CANDLE_CAKE));
        assertFalse(MechanismTriggerProtectionListener.isInteractable(Material.STONE));
        assertFalse(MechanismTriggerProtectionListener.isInteractable(Material.TARGET));
    }
}
