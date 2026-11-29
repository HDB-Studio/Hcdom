package cn.lunadeer.dominion.protection;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockRedstoneEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.entity.AreaEffectCloudApplyEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDropItemEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.LingeringPotionSplashEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerAttemptPickupItemEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerHarvestBlockEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.vehicle.VehicleDestroyEvent;
import org.bukkit.event.vehicle.VehicleMoveEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredListener;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Verifies at startup that every required protection listener is actually registered.
 * <p>
 * Protection is the core promise of the plugin, so a silently missing listener must not be
 * treated as "the feature is probably fine".
 */
public final class ProtectionIntegrity {

    private static final Map<String, Class<? extends Event>> REQUIRED = new LinkedHashMap<>();

    static {
        REQUIRED.put("break block", BlockBreakEvent.class);
        REQUIRED.put("place block", BlockPlaceEvent.class);
        REQUIRED.put("break/place liquid", PlayerBucketEmptyEvent.class);
        REQUIRED.put("collect liquid", PlayerBucketFillEvent.class);
        REQUIRED.put("ignite", BlockIgniteEvent.class);
        REQUIRED.put("burn", BlockBurnEvent.class);
        REQUIRED.put("fire spread", BlockSpreadEvent.class);
        REQUIRED.put("ice/snow melt", BlockFadeEvent.class);
        REQUIRED.put("ice/snow form", BlockFormEvent.class);
        REQUIRED.put("leaf decay", LeavesDecayEvent.class);
        REQUIRED.put("liquid flow", BlockFromToEvent.class);
        REQUIRED.put("piston extend", BlockPistonExtendEvent.class);
        REQUIRED.put("piston retract", BlockPistonRetractEvent.class);
        REQUIRED.put("hopper item move", InventoryMoveItemEvent.class);
        REQUIRED.put("player portal", PlayerPortalEvent.class);
        REQUIRED.put("entity portal", EntityPortalEvent.class);
        REQUIRED.put("entity change block", EntityChangeBlockEvent.class);
        REQUIRED.put("interact block", PlayerInteractEvent.class);
        REQUIRED.put("interact entity", PlayerInteractEntityEvent.class);
        REQUIRED.put("armor stand", PlayerArmorStandManipulateEvent.class);
        REQUIRED.put("harvest", PlayerHarvestBlockEvent.class);
        REQUIRED.put("pick up item", PlayerAttemptPickupItemEvent.class);
        REQUIRED.put("drop item", PlayerDropItemEvent.class);
        REQUIRED.put("place hanging entity", HangingPlaceEvent.class);
        REQUIRED.put("break hanging entity", HangingBreakByEntityEvent.class);
        REQUIRED.put("entity explosion", EntityExplodeEvent.class);
        REQUIRED.put("block explosion", BlockExplodeEvent.class);
        REQUIRED.put("explosion prime", ExplosionPrimeEvent.class);
        REQUIRED.put("entity damage", EntityDamageEvent.class);
        REQUIRED.put("entity damage by entity", EntityDamageByEntityEvent.class);
        REQUIRED.put("potion splash", PotionSplashEvent.class);
        REQUIRED.put("lingering potion splash", LingeringPotionSplashEvent.class);
        REQUIRED.put("area effect cloud", AreaEffectCloudApplyEvent.class);
        REQUIRED.put("item spawn", ItemSpawnEvent.class);
        REQUIRED.put("entity teleport", EntityTeleportEvent.class);
        REQUIRED.put("entity combust", EntityCombustEvent.class);
        REQUIRED.put("redstone change", BlockRedstoneEvent.class);
        REQUIRED.put("projectile launch", ProjectileLaunchEvent.class);
        REQUIRED.put("projectile hit", ProjectileHitEvent.class);
        REQUIRED.put("entity interact", EntityInteractEvent.class);
        REQUIRED.put("entity spawn", EntitySpawnEvent.class);
        REQUIRED.put("creature spawn", CreatureSpawnEvent.class);
        REQUIRED.put("creature pickup item", EntityPickupItemEvent.class);
        REQUIRED.put("creature drop item", EntityDropItemEvent.class);
        REQUIRED.put("vehicle destroy", VehicleDestroyEvent.class);
        REQUIRED.put("vehicle move", VehicleMoveEvent.class);
        // Paper only: absent on Spigot, where the listener cannot be registered either.
        putIfPresent("entity move", "io.papermc.paper.event.entity.EntityMoveEvent");
    }

    private static void putIfPresent(String label, String className) {
        try {
            Class<?> type = Class.forName(className);
            if (Event.class.isAssignableFrom(type)) {
                REQUIRED.put(label, type.asSubclass(Event.class));
            }
        } catch (ClassNotFoundException | LinkageError ignored) {
            // The event does not exist on this server implementation.
        }
    }

    private ProtectionIntegrity() {
    }

    /**
     * Lists the required protection events that have no listener from this plugin.
     *
     * @param plugin the plugin that should own the listeners
     * @return human readable names of missing protections, empty when everything is registered
     */
    public static List<String> missing(Plugin plugin) {
        List<String> missing = new ArrayList<>();
        for (Map.Entry<String, Class<? extends Event>> entry : REQUIRED.entrySet()) {
            if (!isRegistered(plugin, entry.getValue())) {
                missing.add(entry.getKey());
            }
        }
        return missing;
    }

    private static boolean isRegistered(Plugin plugin, Class<? extends Event> eventType) {
        try {
            Method method = eventType.getMethod("getHandlerList");
            HandlerList handlers = (HandlerList) method.invoke(null);
            for (RegisteredListener listener : handlers.getRegisteredListeners()) {
                if (listener.getPlugin().equals(plugin)) return true;
            }
            return false;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }
}
