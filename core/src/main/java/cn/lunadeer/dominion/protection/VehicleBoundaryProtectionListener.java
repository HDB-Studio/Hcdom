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
import org.bukkit.Bukkit;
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
 * A swept footprint entry test (Minkowski-expanded X/Z box with a slab clip) finds the first
 * contact with an outside point on the exact entered face, then a footprint overlap test keeps
 * a vehicle that is already pressed against the wall contained.
 * <p>
 * The wall is soft: only the inward velocity component is replaced by a small outward impulse,
 * and the vehicle is teleported back only when it penetrates farther than
 * {@link #TELEPORT_THRESHOLD}. Teleporting every tick used to fight the client's own vehicle
 * prediction, which made a ridden boat or minecart shake. The entry face is not interpolated
 * vertically, so a boat on waves or a minecart on a slope keeps its height.
 * <p>
 * The spawn/create/load events start tracking, the move event owns containment per tick and a
 * per-entity task covers servers that do not fire it reliably plus the stationary recheck.
 */
public class VehicleBoundaryProtectionListener implements Listener {

    private static final long CHECK_PERIOD_TICKS = 1L;
    private static final int STATIONARY_RECHECK_TICKS = 20;
    private static final double OUTSIDE_EPSILON = 1.0E-4;
    private static final int MAX_TRACKED = 512;
    /**
     * Extra distance kept between the vehicle collision box and the claim. It gives the soft
     * wall room to absorb the push so the vehicle can be held without a teleport every tick.
     */
    private static final double SOFT_MARGIN = 0.25;
    /** A vehicle penetrating farther than this is snapped back to the border. */
    private static final double TELEPORT_THRESHOLD = 0.25;
    /** Outward speed applied while a vehicle presses against the border. */
    private static final double MIN_PUSH = 0.05;
    private static final double MAX_PUSH = 0.18;
    /** The move event owns containment for this many ticks after it fires. */
    private static final long MOVE_EVENT_GRACE_TICKS = 2L;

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
        state.lastMoveTick = Bukkit.getCurrentTick();
        DeniedCrossing crossing = firstDeniedCrossing(vehicle, from, to);
        if (crossing == null) {
            // Already pressed against the border: the entered-face test returns nothing once
            // the vehicle centre is inside the padded box, so the footprint overlap must be
            // checked as well or a pushed vehicle would creep into the claim.
            crossing = currentDeniedOverlap(vehicle, to);
        }
        if (crossing != null) {
            blockEntry(vehicle, state, crossing, to);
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
        // The move event already applies containment for this tick. Correcting here as well
        // sends a second position packet, which the client renders as a shake.
        if (Bukkit.getCurrentTick() - state.lastMoveTick < MOVE_EVENT_GRACE_TICKS) {
            return;
        }
        boolean moved = Double.compare(state.previous.getX(), current.getX()) != 0
                || Double.compare(state.previous.getZ(), current.getZ()) != 0;
        DeniedCrossing crossing;
        if (moved) {
            state.stationaryTicks = 0;
            crossing = firstDeniedCrossing(vehicle, state.previous, current);
            if (crossing == null) {
                crossing = currentDeniedOverlap(vehicle, current);
            }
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
            blockEntry(vehicle, state, crossing, current);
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
                    footprint.halfWidth() + SOFT_MARGIN,
                    footprint.halfDepth() + SOFT_MARGIN,
                    OUTSIDE_EPSILON);
            if (hit == null) {
                continue;
            }
            if (best == null || hit.segmentFraction() < best.fraction()
                    || (hit.segmentFraction() == best.fraction()
                    && area(dominion) < area(best.dominion()))) {
                // Keep the vehicle's own height: interpolating it along the segment pushes a
                // boat on waves or a minecart on a slope up and down every tick.
                Location outside = new Location(to.getWorld(),
                        hit.outside().getX(), to.getY(), hit.outside().getZ(),
                        to.getYaw(), to.getPitch());
                best = new DeniedCrossing(dominion, outside, hit.entryFaces(),
                        hit.segmentFraction());
            }
        }
        return best;
    }

    /**
     * Rechecks a vehicle whose footprint overlaps a denied claim. Used both for a vehicle that
     * is being pushed against the border (the swept entry test no longer fires once the centre
     * is inside the padded box) and for the periodic recheck of a stationary one.
     */
    private @Nullable DeniedCrossing currentDeniedOverlap(Vehicle vehicle, Location current) {
        Footprint footprint = footprintOf(vehicle);
        double padX = footprint.halfWidth() + SOFT_MARGIN;
        double padZ = footprint.halfDepth() + SOFT_MARGIN;
        DominionDTO best = null;
        for (DominionDTO dominion : CacheManager.instance.getAllDominions()) {
            if (!sameWorld(dominion, current) || dominion.getCuboid() == null
                    || BoundaryFlags.allows(dominion, Flags.VEHICLE_BOUNDARY)) {
                continue;
            }
            if (!overlapsExpanded(dominion.getCuboid(), current, padX, padZ)) {
                continue;
            }
            if (BoundaryGeometry.containsInclusive(dominion.getCuboid(), current)) {
                // The centre already is inside this claim: only entry is blocked, and a vehicle
                // that is genuinely inside a claim must not be ejected from a denying parent.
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
                padX + OUTSIDE_EPSILON, padZ + OUTSIDE_EPSILON, OUTSIDE_EPSILON);
        return new DeniedCrossing(best, outside, Set.of(), 0.0);
    }

    private void blockEntry(Vehicle vehicle, TrackingState state, DeniedCrossing crossing,
                            Location current) {
        if (!vehicle.isValid() || state.returningToBoundary) {
            return;
        }
        Location outside = crossing.outside();
        if (outside == null || outside.getWorld() == null) {
            state.forceContainmentCheck = true;
            return;
        }
        Set<BoundaryFace> faces = crossing.faces();
        double penetration = horizontalDistance(current, outside);
        applyBoundaryImpulse(vehicle, faces, current, outside, penetration);
        if (penetration <= TELEPORT_THRESHOLD) {
            // Soft wall: the impulse alone holds the vehicle. Skipping the teleport keeps the
            // client from receiving a correction packet every tick, which was the shake.
            state.previous = current;
            return;
        }
        state.returningToBoundary = true;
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
                cancelInwardVelocity(vehicle, faces);
                state.previous = vehicle.getLocation();
            }
            state.forceContainmentCheck = failure != null || !Boolean.TRUE.equals(success);
        }
        state.returningToBoundary = false;
    }

    /**
     * Stops the velocity component that points into the claim and replaces it with a small
     * outward impulse. The tangential component is kept so the vehicle can still slide along
     * the wall instead of being pinned in place.
     */
    private static void applyBoundaryImpulse(Vehicle vehicle, Set<BoundaryFace> entryFaces,
                                             Location current, Location outside,
                                             double penetration) {
        Vector velocity = vehicle.getVelocity();
        double dx = outside.getX() - current.getX();
        double dz = outside.getZ() - current.getZ();
        boolean stopX;
        boolean stopZ;
        if (entryFaces.isEmpty()) {
            // Stationary overlap: push back along the axis of the ejection point.
            boolean alongX = Math.abs(dx) >= Math.abs(dz);
            stopX = alongX;
            stopZ = !alongX;
        } else {
            stopX = entryFaces.contains(BoundaryFace.MIN_X)
                    || entryFaces.contains(BoundaryFace.MAX_X);
            stopZ = entryFaces.contains(BoundaryFace.MIN_Z)
                    || entryFaces.contains(BoundaryFace.MAX_Z);
        }
        // At the contact point the inward component is simply cancelled (no kick back); the
        // outward impulse only grows once the vehicle has actually penetrated the soft wall.
        double push = penetration <= 1.0E-3
                ? 0.0D
                : Math.min(MAX_PUSH, MIN_PUSH + penetration * 0.5);
        if (stopX) {
            velocity.setX(Math.signum(dx) * push);
        }
        if (stopZ) {
            velocity.setZ(Math.signum(dz) * push);
        }
        vehicle.setVelocity(velocity);
    }

    private static void cancelInwardVelocity(Vehicle vehicle, Set<BoundaryFace> entryFaces) {
        Vector velocity = vehicle.getVelocity();
        if (entryFaces.isEmpty()
                || entryFaces.contains(BoundaryFace.MIN_X)
                || entryFaces.contains(BoundaryFace.MAX_X)) {
            velocity.setX(0.0D);
        }
        if (entryFaces.isEmpty()
                || entryFaces.contains(BoundaryFace.MIN_Z)
                || entryFaces.contains(BoundaryFace.MAX_Z)) {
            velocity.setZ(0.0D);
        }
        vehicle.setVelocity(velocity);
    }

    private static double horizontalDistance(Location first, Location second) {
        double dx = first.getX() - second.getX();
        double dz = first.getZ() - second.getZ();
        return Math.sqrt(dx * dx + dz * dz);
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
        private long lastMoveTick = -1000L;
        private CancellableTask task;

        private TrackingState(Location previous) {
            this.previous = previous;
        }
    }
}
