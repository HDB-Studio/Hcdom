package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.bukkit.Material;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PlayerFlagRoutingTest {

    @Test
    void launchFlagsCoverEverySupportedPlayerProjectile() {
        assertEquals(Flags.ARROW_LAUNCH,
                PlayerProjectileFlagProtectionListener.launchFlag("ARROW"));
        assertEquals(Flags.ARROW_LAUNCH,
                PlayerProjectileFlagProtectionListener.launchFlag("SPECTRAL_ARROW"));
        assertEquals(Flags.TRIDENT_LAUNCH,
                PlayerProjectileFlagProtectionListener.launchFlag("TRIDENT"));
        assertEquals(Flags.FIREBALL_LAUNCH,
                PlayerProjectileFlagProtectionListener.launchFlag("FIREBALL"));
        assertEquals(Flags.EGG, PlayerProjectileFlagProtectionListener.launchFlag("EGG"));
        assertEquals(Flags.ENDER_PEARL,
                PlayerProjectileFlagProtectionListener.launchFlag("ENDER_PEARL"));
        assertEquals(Flags.POTION,
                PlayerProjectileFlagProtectionListener.launchFlag("SPLASH_POTION"),
                "thrown splash potions use the potion switch");
        assertEquals(Flags.POTION,
                PlayerProjectileFlagProtectionListener.launchFlag("LINGERING_POTION"),
                "thrown lingering potions use the potion switch");
        assertNull(PlayerProjectileFlagProtectionListener.launchFlag("WIND_CHARGE"));
    }

    @Test
    void hitFlagsOnlyCoverProjectilesWithImpactSwitches() {
        assertEquals(Flags.ARROW_HIT, PlayerProjectileFlagProtectionListener.hitFlag("ARROW"));
        assertEquals(Flags.TRIDENT_HIT, PlayerProjectileFlagProtectionListener.hitFlag("TRIDENT"));
        assertEquals(Flags.FIREBALL_HIT, PlayerProjectileFlagProtectionListener.hitFlag("SMALL_FIREBALL"));
        assertNull(PlayerProjectileFlagProtectionListener.hitFlag("EGG"));
        assertTrue(PlayerProjectileFlagProtectionListener.isArrow("SPECTRAL_ARROW"));
        assertFalse(PlayerProjectileFlagProtectionListener.isArrow("TRIDENT"));
    }

    @Test
    void placementFlagsSeparateVehiclesFromArmorStands() {
        EntityPlaceEvent armorStand = placeEvent(mock(ArmorStand.class));
        assertEquals(Flags.PLACE_ARMOR_STAND,
                PlayerActionFlagProtectionListener.placementFlag(armorStand));

        EntityPlaceEvent boat = placeEvent(mock(Boat.class));
        assertEquals(Flags.VEHICLE_SPAWN, PlayerActionFlagProtectionListener.placementFlag(boat));

        EntityPlaceEvent minecart = placeEvent(mock(Minecart.class));
        assertEquals(Flags.VEHICLE_SPAWN, PlayerActionFlagProtectionListener.placementFlag(minecart));
    }

    @Test
    void honeyAndTreePlantRecogniseTheirMaterials() {
        assertEquals(Flags.HONEY, PlayerActionFlagProtectionListener.honeyFlag(Material.BEEHIVE));
        assertEquals(Flags.HONEY, PlayerActionFlagProtectionListener.honeyFlag(Material.BEE_NEST));
        assertNull(PlayerActionFlagProtectionListener.honeyFlag(Material.CHEST));

        assertTrue(PlayerActionFlagProtectionListener.isTreePlant(Material.OAK_SAPLING));
        assertTrue(PlayerActionFlagProtectionListener.isTreePlant(Material.MANGROVE_PROPAGULE));
        assertFalse(PlayerActionFlagProtectionListener.isTreePlant(Material.OAK_LOG));
    }

    private static EntityPlaceEvent placeEvent(org.bukkit.entity.Entity entity) {
        EntityPlaceEvent event = mock(EntityPlaceEvent.class);
        when(event.getEntity()).thenReturn(entity);
        when(event.getPlayer()).thenReturn(mock(Player.class));
        return event;
    }
}
