package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Animals;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.Item;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Vehicle;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.vehicle.VehicleDestroyEvent;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

class EntityExplosionPriorityTest {

    @Test
    void playerProjectileDamageRoutesToPrivilegeFlags() {
        assertEquals(Flags.PVP, EntityProtectionListener.projectileDamageFlag(mock(Player.class)));
        assertEquals(Flags.MONSTER_KILLING, EntityProtectionListener.projectileDamageFlag(mock(Monster.class)));
        assertEquals(Flags.ANIMAL_KILLING, EntityProtectionListener.projectileDamageFlag(mock(Animals.class)));
        assertEquals(Flags.ARMOR_STAND_PROJECTILE_BREAK,
                EntityProtectionListener.projectileDamageFlag(mock(ArmorStand.class)));
        assertEquals(Flags.HANGING_ENTITY_PROJECTILE_BREAK,
                EntityProtectionListener.projectileDamageFlag(mock(Hanging.class)));
        assertEquals(Flags.VEHICLE_DESTROY,
                EntityProtectionListener.projectileDamageFlag(mock(Vehicle.class)));
        assertNull(EntityProtectionListener.projectileDamageFlag(mock(Item.class)));
    }

    @Test
    void creeperRemovalUsesTheExplosionFlagBeforeTheCreatureFlag() {
        World world = mock(World.class);
        Location location = new Location(world, 0, 64, 0);
        Hanging hanging = mock(Hanging.class);
        when(hanging.getLocation()).thenReturn(location);
        Creeper creeper = mock(Creeper.class);
        when(creeper.getType()).thenReturn(org.bukkit.entity.EntityType.CREEPER);

        HangingBreakByEntityEvent event = mock(HangingBreakByEntityEvent.class);
        when(event.getEntity()).thenReturn(hanging);
        when(event.getRemover()).thenReturn(creeper);

        try (MockedStatic<ProtectionSupport> support = mockStatic(ProtectionSupport.class)) {
            new EntityProtectionListener(plugin()).onHangingBreak(event);

            support.verify(() -> ProtectionSupport.denyEnvironment(
                    eq(location), eq(Flags.CREEPER_EXPLODE), eq(event)));
            support.verify(() -> ProtectionSupport.denyEnvironment(
                    any(Location.class), eq(Flags.ARMOR_STAND_MOB_DAMAGE), any()), never());
        }
    }

    @Test
    void creeperVehicleDestroyUsesTheExplosionFlag() {
        World world = mock(World.class);
        Location location = new Location(world, 0, 64, 0);
        Vehicle vehicle = mock(Vehicle.class);
        when(vehicle.getLocation()).thenReturn(location);
        Creeper creeper = mock(Creeper.class);
        when(creeper.getType()).thenReturn(org.bukkit.entity.EntityType.CREEPER);

        VehicleDestroyEvent event = mock(VehicleDestroyEvent.class);
        when(event.getVehicle()).thenReturn(vehicle);
        when(event.getAttacker()).thenReturn(creeper);

        try (MockedStatic<ProtectionSupport> support = mockStatic(ProtectionSupport.class)) {
            new EntityProtectionListener(plugin()).onVehicleDestroy(event);

            support.verify(() -> ProtectionSupport.denyEnvironment(
                    eq(location), eq(Flags.CREEPER_EXPLODE), eq(event)));
            support.verify(() -> ProtectionSupport.denyEnvironment(
                    any(Location.class), eq(Flags.ARMOR_STAND_MOB_DAMAGE), any()), never());
        }
    }

    private static JavaPlugin plugin() {
        JavaPlugin plugin = mock(JavaPlugin.class);
        org.bukkit.Server server = mock(org.bukkit.Server.class);
        PluginManager pluginManager = mock(PluginManager.class);
        when(plugin.getServer()).thenReturn(server);
        when(server.getPluginManager()).thenReturn(pluginManager);
        return plugin;
    }
}
