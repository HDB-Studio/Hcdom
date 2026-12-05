package cn.moonhades.dominionaddon;

import cn.lunadeer.dominion.api.DominionAPI;
import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent;
import io.papermc.paper.entity.TeleportFlag;
import io.papermc.paper.threadedregions.scheduler.EntityScheduler;
import org.bukkit.ExplosionResult;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.TrapDoor;
import org.bukkit.entity.*;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.vehicle.VehicleCreateEvent;
import org.bukkit.event.vehicle.VehicleMoveEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.RegisteredListener;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Real event objects with mocked server dependencies; not an in-game physics test. */
public final class ReleaseRegressionTest {
    private static int checks;

    public static void main(String[] args) throws Exception {
        retainedStructureAndGeometry();
        potionLaunchPermissions();
        windBridgeAndEnvironment();
        vehicleCreationAndMovement();
        System.out.println("RELEASE_REGRESSION_OK checks=" + checks);
    }

    private static void retainedStructureAndGeometry() {
        var coverage = BoundaryEntityCatalog.auditRuntimeCoverage();
        require(coverage.isComplete() && coverage.cataloguedCount() == 67
                && coverage.guardedCount() == 66, "entity coverage unchanged");
        require(BoundaryEntityCatalog.entitiesIn(BoundaryCategory.VEHICLE).size() == 27,
                "all 27 vehicle types classified");
        require(CreatureBehaviorFlags.orderedFlags().size() == 31
                && new HashSet<>(CreatureBehaviorFlags.orderedFlags()).size() == 31,
                "31 unique creature flags retained");
        require(CreatureBehaviorFlags.customFlags().size() == 26, "26 custom creature flags retained");
        CreatureBehaviorFlags.orderedFlags().forEach(flag -> require(
                flag.getDefaultValue() == CreatureBehaviorFlags.expectedDefaultValue(flag),
                "creature default " + flag.getFlagName()));
        require(AddonFlags.iceAndSnowFlags().size() == 5, "five ice/snow flags retained");

        var box = new BoundaryGeometry.FullHeightBox(0, 48, 0, 48);
        var hull = new BoundaryGeometry.Footprint(0.75, 0.75);
        var fast = BoundaryGeometry.firstEntry(box,
                new BoundaryGeometry.XzPoint(-10, 24), new BoundaryGeometry.XzPoint(60, 24),
                hull, BoundaryGeometry.DEFAULT_OUTSIDE_EPSILON).orElseThrow();
        require(fast.outsidePoint().x() + hull.halfWidth() < 0, "entire hull outside at high speed");
        var diagonal = BoundaryGeometry.firstEntry(box,
                new BoundaryGeometry.XzPoint(-8, -8), new BoundaryGeometry.XzPoint(8, 8),
                hull, BoundaryGeometry.DEFAULT_OUTSIDE_EPSILON).orElseThrow();
        require(diagonal.entryFaces().size() == 2, "diagonal stops both inward axes");
        require(diagonal.outsidePoint().x() + hull.halfWidth() < 0
                && diagonal.outsidePoint().z() + hull.halfDepth() < 0, "diagonal hull outside");
        require(BoundaryGeometry.firstEntry(box, new BoundaryGeometry.XzPoint(24, 24),
                new BoundaryGeometry.XzPoint(60, 24)).isEmpty(), "inside-origin departure unchanged");
    }

    private static void potionLaunchPermissions() {
        DominionAPI api = mock(DominionAPI.class);
        Player player = mock(Player.class);
        Location origin = new Location(null, 5, 64, 7);
        when(player.getLocation()).thenReturn(origin);
        PlayerPotionGuard guard = new PlayerPotionGuard(api);

        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(player)).thenReturn(true);
            potionLaunchCases(api, player, origin, guard);
        }
    }

    private static void potionLaunchCases(
            DominionAPI api, Player player, Location origin, PlayerPotionGuard guard
    ) {
        for (EntityType type : List.of(EntityType.SPLASH_POTION, EntityType.LINGERING_POTION)) {
            Projectile potion = mock(Projectile.class);
            when(potion.getType()).thenReturn(type);
            // The projectile can spawn over the edge; launch permission must
            // still be checked at the player, not at its forward-offset bottle.
            when(potion.getLocation()).thenReturn(new Location(null, 6, 65, 8));
            when(potion.getShooter()).thenReturn(player);
            PriFlag flag = PlayerPotionGuard.launchFlag(type);
            require(flag != null && !flag.getDefaultValue() && flag.getEnable(), "potion flag enabled/default off");
            when(api.checkPrivilegeFlagSilence(origin, flag, player)).thenReturn(false);
            var denied = new PlayerLaunchProjectileEvent(player, mock(ItemStack.class), potion);
            guard.onPlayerLaunch(denied);
            require(denied.isCancelled() && !denied.shouldConsume(), "denied potion kept in inventory " + type);
            var apiDenied = new ProjectileLaunchEvent(potion);
            guard.onProjectileLaunch(apiDenied);
            require(apiDenied.isCancelled(), "API launch fallback " + type);

            when(api.checkPrivilegeFlagSilence(origin, flag, player)).thenReturn(true);
            var allowed = new PlayerLaunchProjectileEvent(player, mock(ItemStack.class), potion);
            guard.onPlayerLaunch(allowed);
            require(!allowed.isCancelled() && allowed.shouldConsume(), "allowed potion consumes normally " + type);
            var apiAllowed = new ProjectileLaunchEvent(potion);
            guard.onProjectileLaunch(apiAllowed);
            require(!apiAllowed.isCancelled(), "API launch allowed " + type);

            when(potion.getShooter()).thenReturn(null);
            var dispenser = new ProjectileLaunchEvent(potion);
            guard.onProjectileLaunch(dispenser);
            require(!dispenser.isCancelled(), "non-player launch not captured " + type);
        }
        require(PlayerPotionGuard.launchFlag(EntityType.SPLASH_POTION)
                != PlayerPotionGuard.launchFlag(EntityType.LINGERING_POTION), "potion flags independent");
        for (EntityType type : List.of(EntityType.EXPERIENCE_BOTTLE, EntityType.EGG,
                EntityType.WIND_CHARGE, EntityType.ARROW)) {
            require(PlayerPotionGuard.launchFlag(type) == null, "unrelated projectile unchanged " + type);
        }
    }

    private static void windBridgeAndEnvironment() throws Exception {
        JavaPlugin dominion = mock(JavaPlugin.class);
        when(dominion.isEnabled()).thenReturn(true);
        String nativeName = "cn.lunadeer.dominion.v1_20_1.events.environment.Explosions.FireballExplode";
        Listener nativeListener = (Listener) Class.forName(nativeName).getDeclaredConstructor().newInstance();
        AtomicInteger delegated = new AtomicInteger();
        RegisteredListener original = new RegisteredListener(nativeListener,
                (listener, event) -> {
                    delegated.incrementAndGet();
                    ((EntityExplodeEvent) event).blockList().clear();
                }, EventPriority.LOWEST, dominion, true);
        HandlerList handlers = EntityExplodeEvent.getHandlerList();
        DominionWindChargeBridge bridge = new DominionWindChargeBridge();
        handlers.register(original);
        try {
            WindCharge wind = mock(WindCharge.class);
            // Assert against the actual bundled 4.9.4 classifier, not a copy.
            Class<?> classifier = Class.forName(
                    "cn.lunadeer.dominion.v1_20_1.events.environment.Explosions.ExplosionSource");
            Object fireballSource = classifier.getField("FIREBALL").get(null);
            require((boolean) classifier.getMethod("matches", Entity.class).invoke(fireballSource, wind),
                    "reproduce native wind-charge-as-fireball classification");
            bridge.install(dominion);
            Block redstone = mock(Block.class);
            when(redstone.getBlockData()).thenReturn(mock(TrapDoor.class));
            Location target = new Location(null, 10, 64, 12);
            when(redstone.getLocation()).thenReturn(target);
            Block decoration = mock(Block.class);
            when(decoration.getBlockData()).thenReturn(mock(BlockData.class));
            DominionAPI api = mock(DominionAPI.class);
            WindChargeRedstoneGuard guard = new WindChargeRedstoneGuard(api);

            var allowed = explosion(wind, redstone, decoration);
            fireHandlers(handlers, allowed);
            require(delegated.get() == 0 && allowed.blockList().size() == 2, "native fireball no longer strips wind");
            when(api.checkEnvironmentFlag(target, AddonFlags.WIND_CHARGE_AFFECT_REDSTONE)).thenReturn(true);
            guard.onWindChargeTrigger(allowed);
            require(allowed.blockList().size() == 2, "wind redstone ON retains vanilla list");

            when(api.checkEnvironmentFlag(target, AddonFlags.WIND_CHARGE_AFFECT_REDSTONE)).thenReturn(false);
            var denied = explosion(wind, redstone, decoration);
            guard.onWindChargeTrigger(denied);
            require(denied.blockList().equals(List.of(decoration)), "wind OFF removes only redstone");
            var alreadyFiltered = explosion(wind, decoration);
            when(api.checkEnvironmentFlag(target, AddonFlags.WIND_CHARGE_AFFECT_REDSTONE)).thenReturn(true);
            guard.onWindChargeTrigger(alreadyFiltered);
            require(alreadyFiltered.blockList().equals(List.of(decoration)), "never reinsert boundary/other-plugin removals");

            var fireball = explosion(mock(Fireball.class), redstone);
            fireHandlers(handlers, fireball);
            require(delegated.get() == 1 && fireball.blockList().isEmpty(), "real fireball still delegated");
            var cancelled = explosion(mock(Fireball.class), redstone);
            cancelled.setCancelled(true);
            fireHandlers(handlers, cancelled);
            require(delegated.get() == 1 && cancelled.isCancelled(), "cancellation semantics retained");
            bridge.restore();
            require(Arrays.asList(handlers.getRegisteredListeners()).contains(original), "native listener restored by identity");
            fireHandlers(handlers, explosion(wind, redstone));
            require(delegated.get() == 2, "restored listener receives wind again");
        } finally {
            bridge.restore();
            handlers.unregister(original);
        }
    }

    private static void vehicleCreationAndMovement() {
        JavaPlugin plugin = mock(JavaPlugin.class);
        Server server = mock(Server.class, RETURNS_DEEP_STUBS);
        when(plugin.getServer()).thenReturn(server);
        when(plugin.getLogger()).thenReturn(Logger.getLogger("boundary-regression"));
        Location outside = new Location(null, -2, 64, 24);
        Location inside = new Location(null, 2, 64, 24);
        Location edge = new Location(null, -0.751, 64, 24);
        var crossing = new BoundaryProtectionService.DeniedCrossing(mock(DominionDTO.class),
                BoundaryCategory.VEHICLE, edge, Set.of(BoundaryGeometry.BoundaryFace.MIN_X));

        for (EntityType type : BoundaryEntityCatalog.entitiesIn(BoundaryCategory.VEHICLE)) {
            Vehicle vehicle = mock(Vehicle.class);
            when(vehicle.getType()).thenReturn(type);
            when(vehicle.getUniqueId()).thenReturn(UUID.randomUUID());
            when(vehicle.getLocation()).thenReturn(outside);
            when(vehicle.isValid()).thenReturn(true);
            when(vehicle.getVelocity()).thenAnswer(ignored -> new Vector(1, -0.1, 0.2));
            EntityScheduler scheduler = mock(EntityScheduler.class);
            when(vehicle.getScheduler()).thenReturn(scheduler);
            doAnswer(invocation -> {
                invocation.<Runnable>getArgument(1).run();
                return true;
            }).when(scheduler).execute(eq(plugin), any(Runnable.class), any(Runnable.class), eq(1L));
            BoundaryProtectionService protection = mock(BoundaryProtectionService.class);
            BoundaryEntityGuard guard = new BoundaryEntityGuard(plugin, protection);
            guard.onVehicleCreated(new VehicleCreateEvent(vehicle));
            verify(protection).initialize(vehicle, BoundaryCategory.VEHICLE, outside);
            verify(scheduler).runAtFixedRate(eq(plugin), any(), any(), eq(1L), eq(1L));

            when(protection.firstDeniedCrossing(vehicle, outside, inside)).thenReturn(crossing);
            when(vehicle.teleportAsync(eq(edge), any(TeleportFlag[].class)))
                    .thenReturn(CompletableFuture.completedFuture(true));
            guard.onVehicleMoved(new VehicleMoveEvent(vehicle, outside, inside));
            verify(vehicle).teleportAsync(eq(edge), any(TeleportFlag[].class));
            verify(vehicle, never()).eject();
            verify(vehicle, never()).remove();
            verify(scheduler, times(1)).runAtFixedRate(eq(plugin), any(), any(), eq(1L), eq(1L));
            require(true, "vehicle tracked once and returned without ejection " + type);

            when(vehicle.teleportAsync(eq(edge), any(TeleportFlag[].class)))
                    .thenReturn(CompletableFuture.completedFuture(false));
            guard.onVehicleMoved(new VehicleMoveEvent(vehicle, outside, inside));
            guard.onVehicleMoved(new VehicleMoveEvent(vehicle, outside, inside));
            verify(vehicle, times(3)).teleportAsync(eq(edge), any(TeleportFlag[].class));
            require(true, "false return does not lock vehicle tracking " + type);

            when(protection.firstDeniedCrossing(vehicle, outside, inside)).thenReturn(null);
            guard.onVehicleMoved(new VehicleMoveEvent(vehicle, outside, inside));
            verify(vehicle, times(3)).teleportAsync(eq(edge), any(TeleportFlag[].class));
            require(true, "allowed entry is not returned " + type);
        }

        Vehicle missed = mock(Vehicle.class);
        when(missed.getType()).thenReturn(EntityType.OAK_BOAT);
        when(missed.getUniqueId()).thenReturn(UUID.randomUUID());
        when(missed.getScheduler()).thenReturn(mock(EntityScheduler.class));
        BoundaryProtectionService protection = mock(BoundaryProtectionService.class);
        BoundaryEntityGuard guard = new BoundaryEntityGuard(plugin, protection);
        guard.onVehicleMoved(new VehicleMoveEvent(missed, outside, inside));
        verify(protection).initialize(missed, BoundaryCategory.VEHICLE, outside);
        require(true, "fallback discovery uses outside FROM, not inside TO");

        when(missed.isValid()).thenReturn(true);
        when(missed.getVelocity()).thenAnswer(ignored -> new Vector(1, 0, 0));
        when(protection.firstDeniedCrossing(missed, outside, inside)).thenReturn(crossing);
        when(missed.teleportAsync(eq(edge), any(TeleportFlag[].class)))
                .thenThrow(new IllegalStateException("simulated synchronous teleport rejection"));
        guard.onVehicleMoved(new VehicleMoveEvent(missed, outside, inside));
        guard.onVehicleMoved(new VehicleMoveEvent(missed, outside, inside));
        verify(missed, times(2)).teleportAsync(eq(edge), any(TeleportFlag[].class));
        require(true, "synchronous rejection releases tracking lock for retry");
    }

    private static EntityExplodeEvent explosion(Entity source, Block... blocks) {
        return new EntityExplodeEvent(source, new Location(null, 0, 64, 0),
                new ArrayList<>(List.of(blocks)), 0, ExplosionResult.TRIGGER_BLOCK);
    }

    private static void fireHandlers(HandlerList handlers, Event event) throws Exception {
        for (RegisteredListener registered : handlers.getRegisteredListeners()) {
            registered.callEvent(event);
        }
    }

    private static void require(boolean passed, String description) {
        if (!passed) throw new AssertionError(description);
        checks++;
    }
}
