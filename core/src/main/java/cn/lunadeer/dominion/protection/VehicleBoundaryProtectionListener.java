package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.CuboidDTO;
import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.cache.CacheManager;
import cn.lunadeer.dominion.utils.BoundaryGeometry;
import cn.lunadeer.dominion.utils.BoundaryGeometry.BoundaryFace;
import cn.lunadeer.dominion.utils.BoundaryGeometry.EntryIntersection;
import cn.lunadeer.dominion.utils.XLogger;
import cn.lunadeer.dominion.utils.scheduler.CancellableTask;
import cn.lunadeer.dominion.utils.scheduler.Scheduler;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Vehicle;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.vehicle.VehicleCreateEvent;
import org.bukkit.event.vehicle.VehicleDestroyEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.event.vehicle.VehicleMoveEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static cn.lunadeer.dominion.utils.Misc.isPaper;

/**
 * Keeps vehicles outside dominions that deny {@link Flags#VEHICLE_BOUNDARY}.
 * <p>
 * The implementation follows the reference MoonHades addon: a swept footprint entry test
 * (Minkowski-expanded X/Z box with a slab clip), an outside point on the exact entered face,
 * inward velocity components stopped while tangential velocity is kept, and a
 * {@code returningToBoundary} guard so a rejected teleport cannot loop. A stationary recheck
 * every 20 ticks catches flag changes and dismounts. Teleporting the vehicle keeps its
 * passengers mounted.
 */
public class VehicleBoundaryProtectionListener implements Listener {

    private static final long CHECK_PERIOD_TICKS = 1L;
    private static final int STATIONARY_RECHECK_TICKS = 20;
    private static final double OUTSIDE_EPSILON = 1.0E-4;
    private static final int MAX_TRACKED = 512;

    private final Map<UUID, TrackingState> tracked = new ConcurrentHashMap<>();

    public VehicleBoundaryProtectionListener(JavaPlugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onVehicleMove(VehicleMoveEvent event) {
        if (!Flags.VEHICLE_BOUNDARY.getEnable()) {
            return;
        }
        Vehicle vehicle = event.getVehicle();
        Location from = event.getFrom();
        Location to = event.getTo();
        if (vehicle == null || from == null || to == null) {
            return;
        }
        TrackingState state = track(vehicle, from);
        if (state == null || state.returningToBoundary) {
            return;
        }
        DeniedCrossing crossing = firstDeniedCrossing(vehicle, from, to);
        if (crossing != null) {
            blockEntry(vehicle, state, crossing);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVehicleCreate(VehicleCreateEvent event) {
        track(event.getVehicle(), event.getVehicle().getLocation());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVehicleEnter(VehicleEnterEvent event) {
        track(event.getVehicle(), event.getVehicle().getLocation());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntitySpawn(EntitySpawnEvent event) {
        if (event.getEntity() instanceof Vehicle vehicle) {
            track(vehicle, vehicle.getLocation());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) {
            if (entity instanceof Vehicle vehicle) {
                track(vehicle, vehicle.getLocation());
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onVehicleDestroy(VehicleDestroyEvent event) {
        UUID id = event.getVehicle().getUniqueId();
        TrackingState state = tracked.remove(id);
        if (state != null && state.task != null) {
            state.task.cancel();
        }
    }

    private @Nullable TrackingState track(Vehicle vehicle, Location previous) {
        if (vehicle == null || !Flags.VEHICLE_BOUNDARY.getEnable()) {
            return null;
        }
        // A vehicle riding another vehicle is moved by its controlling vehicle.
        if (vehicle.getVehicle() != null) {
            return null;
        }
        UUID id = vehicle.getUniqueId();
        TrackingState existing = tracked.get(id);
        if (existing != null) {
            return existing;
        }
        if (tracked.size() >= MAX_TRACKED) {
            XLogger.debug("Vehicle boundary tracking budget reached; skipped {0}", vehicle.getType());
            return null;
        }
        TrackingState state = new TrackingState(previous.clone());
        TrackingState raced = tracked.putIfAbsent(id, state);
        if (raced != null) {
            return raced;
        }
        state.task = Scheduler.runEntityTaskRepeat(
                () -> checkBoundary(vehicle, state), vehicle, 1L, CHECK_PERIOD_TICKS);
        return state;
    }

    private void checkBoundary(Vehicle vehicle, TrackingState state) {
        if (!vehicle.isValid() || vehicle.isDead()) {
            stopTracking(vehicle.getUniqueId(), state);
            return;
        }
        if (state.returningToBoundary) {
            return;
        }
        if (vehicle.getVehicle() != null) {
            state.previous = vehicle.getLocation();
            state.stationaryTicks = 0;
            return;
        }
        Location current = vehicle.getLocation();
        if (state.previous.getWorld() == null
                || state.previous.getWorld() != current.getWorld()) {
            state.previous = current;
            state.forceContainmentCheck = true;
            return;
        }
        boolean moved = Double.compare(state.previous.getX(), current.getX()) != 0
                || Double.compare(state.previous.getZ(), current.getZ()) != 0;
        DeniedCrossing crossing;
        if (moved) {
            state.stationaryTicks = 0;
            crossing = firstDeniedCrossing(vehicle, state.previous, current);
        } else if (state.forceContainmentCheck
                || ++state.stationaryTicks >= STATIONARY_RECHECK_TICKS) {
            state.stationaryTicks = 0;
            crossing = currentDeniedOverlap(vehicle, current);
        } else {
            state.previous = current;
            return;
        }
        state.forceContainmentCheck = false;
        if (crossing != null) {
            blockEntry(vehicle, state, crossing);
            return;
        }
        state.previous = current;
    }

    private void stopTracking(UUID id, TrackingState state) {
        tracked.remove(id, state);
        if (state.task != null) {
            state.task.cancel();
        }
    }

    /**
     * Returns the first denied crossing along this movement. The swept footprint catches a
     * high-speed vehicle that crosses the whole claim between two samples.
     */
    private @Nullable DeniedCrossing firstDeniedCrossing(Vehicle vehicle, Location from, Location to) {
        if (from.getWorld() == null || from.getWorld() != to.getWorld()) {
            return null;
        }
        Footprint footprint = footprintOf(vehicle);
        DeniedCrossing best = null;
        for (DominionDTO dominion : CacheManager.instance.getAllDominions()) {
            if (!sameWorld(dominion, from) || dominion.getCuboid() == null
                    || BoundaryFlags.allows(dominion, Flags.VEHICLE_BOUNDARY)) {
                continue;
            }
            if (BoundaryGeometry.containsInclusive(dominion.getCuboid(), from)) {
                // The vehicle already started inside this claim and may move within it.
                continue;
            }
            EntryIntersection hit = BoundaryGeometry.firstEntry(
                    dominion.getCuboid(), from, to,
                    footprint.halfWidth(), footprint.halfDepth(), OUTSIDE_EPSILON);
            if (hit == null) {
                continue;
            }
            if (best == null || hit.segmentFraction() < best.fraction()
                    || (hit.segmentFraction() == best.fraction()
                    && area(dominion) < area(best.dominion()))) {
                best = new DeniedCrossing(dominion, hit.outside(), hit.entryFaces(),
                        hit.segmentFraction());
            }
        }
        return best;
    }

    /**
     * Rechecks a vehicle that stopped while its footprint still overlaps a denied claim.
     * Only used when the vehicle centre is not inside a claim, so internal driving is safe.
     */
    private @Nullable DeniedCrossing currentDeniedOverlap(Vehicle vehicle, Location current) {
        if (CacheManager.instance.getDominion(current) != null) {
            return null;
        }
        Footprint footprint = footprintOf(vehicle);
        DominionDTO best = null;
        for (DominionDTO dominion : CacheManager.instance.getAllDominions()) {
            if (!sameWorld(dominion, current) || dominion.getCuboid() == null
                    || BoundaryFlags.allows(dominion, Flags.VEHICLE_BOUNDARY)) {
                continue;
            }
            if (!overlapsExpanded(dominion.getCuboid(), current,
                    footprint.halfWidth(), footprint.halfDepth())) {
                continue;
            }
            if (best == null || area(dominion) < area(best)) {
                best = dominion;
            }
        }
        if (best == null) {
            return null;
        }
        Location outside = BoundaryGeometry.pushOutsideHorizontally(current, best.getCuboid(),
                footprint.halfWidth() + OUTSIDE_EPSILON,
                footprint.halfDepth() + OUTSIDE_EPSILON, OUTSIDE_EPSILON);
        return new DeniedCrossing(best, outside, Set.of(), 0.0);
    }

    private void blockEntry(Vehicle vehicle, TrackingState state, DeniedCrossing crossing) {
        if (!vehicle.isValid() || state.returningToBoundary) {
            return;
        }
        state.returningToBoundary = true;
        Set<BoundaryFace> faces = crossing.faces();
        stopInwardVelocity(vehicle, faces);
        Location outside = crossing.outside();
        if (outside == null || outside.getWorld() == null) {
            state.returningToBoundary = false;
            state.forceContainmentCheck = true;
            return;
        }
        if (isPaper()) {
            vehicle.teleportAsync(outside).whenComplete((success, failure) ->
                    Scheduler.runEntityTask(
                            () -> finishReturn(vehicle, state, faces, success, failure), vehicle));
        } else {
            vehicle.teleport(outside);
            finishReturn(vehicle, state, faces, true, null);
        }
    }

    private void finishReturn(Vehicle vehicle, TrackingState state, Set<BoundaryFace> faces,
                              Boolean success, Throwable failure) {
        if (vehicle.isValid()) {
            if (failure == null && Boolean.TRUE.equals(success)) {
                stopInwardVelocity(vehicle, faces);
                state.previous = vehicle.getLocation();
            }
            state.forceContainmentCheck = failure != null || !Boolean.TRUE.equals(success);
        }
        state.returningToBoundary = false;
    }

    private void stopInwardVelocity(Vehicle vehicle, Set<BoundaryFace> entryFaces) {
        Vector velocity = vehicle.getVelocity();
        boolean stopX = entryFaces.isEmpty()
                || entryFaces.contains(BoundaryFace.MIN_X)
                || entryFaces.contains(BoundaryFace.MAX_X);
        boolean stopZ = entryFaces.isEmpty()
                || entryFaces.contains(BoundaryFace.MIN_Z)
                || entryFaces.contains(BoundaryFace.MAX_Z);
        if (stopX) {
            velocity.setX(0.0D);
        }
        if (stopZ) {
            velocity.setZ(0.0D);
        }
        vehicle.setVelocity(velocity);
    }

    private static Footprint footprintOf(Vehicle vehicle) {
        BoundingBox box = vehicle.getBoundingBox();
        Location location = vehicle.getLocation();
        if (box == null) {
            return new Footprint(0.5, 0.5);
        }
        double halfWidth = Math.max(
                Math.abs(location.getX() - box.getMinX()),
                Math.abs(box.getMaxX() - location.getX()));
        double halfDepth = Math.max(
                Math.abs(location.getZ() - box.getMinZ()),
                Math.abs(box.getMaxZ() - location.getZ()));
        return new Footprint(Math.max(halfWidth, 0.01), Math.max(halfDepth, 0.01));
    }

    private static boolean overlapsExpanded(CuboidDTO cuboid, Location location,
                                            double halfWidth, double halfDepth) {
        return location.getX() > cuboid.x1() - halfWidth
                && location.getX() < cuboid.x2() + halfWidth
                && location.getZ() > cuboid.z1() - halfDepth
                && location.getZ() < cuboid.z2() + halfDepth;
    }

    private static boolean sameWorld(@Nullable DominionDTO dominion, Location location) {
        return dominion != null && dominion.getWorld() != null
                && location.getWorld() != null
                && dominion.getWorld().getUID().equals(location.getWorld().getUID());
    }

    private static double area(DominionDTO dominion) {
        CuboidDTO cuboid = dominion.getCuboid();
        return (double) (cuboid.x2() - cuboid.x1()) * (cuboid.z2() - cuboid.z1());
    }

    private record Footprint(double halfWidth, double halfDepth) {
    }

    private record DeniedCrossing(DominionDTO dominion, Location outside,
                                  Set<BoundaryFace> faces, double fraction) {
    }

    private static final class TrackingState {
        private Location previous;
        private boolean returningToBoundary;
        private boolean forceContainmentCheck = true;
        private int stationaryTicks;
        private CancellableTask task;

        private TrackingState(Location previous) {
            this.previous = previous;
        }
    }
}
