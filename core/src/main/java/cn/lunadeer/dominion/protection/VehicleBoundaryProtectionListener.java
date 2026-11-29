package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.cache.CacheManager;
import cn.lunadeer.dominion.utils.BoundaryGeometry;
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
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.event.vehicle.VehicleMoveEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static cn.lunadeer.dominion.utils.Misc.isPaper;

/**
 * Keeps vehicles outside dominions that deny {@link Flags#VEHICLE_BOUNDARY}.
 * <p>
 * Covers boats, chest boats, bamboo rafts, chest rafts and every minecart (including TNT
 * minecarts), empty or with passengers. {@link VehicleMoveEvent} cannot be cancelled, so the
 * vehicle is clamped on the border face instead of being sent back to the previous position;
 * teleporting a vehicle keeps its passengers mounted, so the whole crew stays outside.
 * <p>
 * The event alone is not reliable for player-driven boats on every server fork, so a
 * lightweight per-vehicle task samples the position every few ticks as well. The decision
 * uses the vehicle's collision box: the box is shifted to the destination and sampled at its
 * corners, edge midpoints and centre. Only entering is blocked.
 */
public class VehicleBoundaryProtectionListener implements Listener {

    private static final int SAMPLE_PERIOD_TICKS = 2;
    private static final int MAX_TRACKED = 512;
    /** How far outside the border a clamped vehicle is kept, so it is never "inside". */
    private static final double CLAMP_MARGIN = 0.05;
    /** While a vehicle keeps pushing into a denied border, keep it blocked for this long. */
    private static final long BLOCK_WINDOW_MILLIS = 1000L;

    private final Map<UUID, Location> lastAllowed = new ConcurrentHashMap<>();
    private final Set<UUID> tracked = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> blockedUntil = new ConcurrentHashMap<>();

    public VehicleBoundaryProtectionListener(JavaPlugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVehicleMove(VehicleMoveEvent event) {
        if (!Flags.VEHICLE_BOUNDARY.getEnable()) {
            return;
        }
        Vehicle vehicle = event.getVehicle();
        startTracking(vehicle);
        Location from = event.getFrom();
        Location to = event.getTo();
        if (vehicle == null || from == null || to == null
                || from.getWorld() == null || from.getWorld() != to.getWorld()) {
            return;
        }
        DominionDTO crossing = blockingDominion(vehicle, from, to);
        if (crossing != null) {
            Location clamped = clampAtBorder(vehicle, from, to, crossing);
            pushBack(vehicle, clamped);
            lastAllowed.put(vehicle.getUniqueId(), clamped);
            blockedUntil.put(vehicle.getUniqueId(), System.currentTimeMillis() + BLOCK_WINDOW_MILLIS);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVehicleCreate(VehicleCreateEvent event) {
        startTracking(event.getVehicle());
    }

    /** A player mounting a boat or minecart guarantees tracking even if the fork fires no move event. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVehicleEnter(VehicleEnterEvent event) {
        startTracking(event.getVehicle());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntitySpawn(EntitySpawnEvent event) {
        if (event.getEntity() instanceof Vehicle vehicle) {
            startTracking(vehicle);
        }
    }

    /** Covers vehicles that already existed when the server or the chunk loaded. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) {
            if (entity instanceof Vehicle vehicle) {
                startTracking(vehicle);
            }
        }
    }

    private void startTracking(Vehicle vehicle) {
        if (vehicle == null || !Flags.VEHICLE_BOUNDARY.getEnable()) {
            return;
        }
        UUID id = vehicle.getUniqueId();
        if (tracked.size() >= MAX_TRACKED || !tracked.add(id)) {
            return;
        }
        lastAllowed.put(id, vehicle.getLocation());
        XLogger.debug("Tracking vehicle {0} for boundary protection", vehicle.getType());
        CancellableTask[] handle = new CancellableTask[1];
        handle[0] = Scheduler.runEntityTaskRepeat(() -> {
            if (!vehicle.isValid()) {
                tracked.remove(id);
                lastAllowed.remove(id);
                blockedUntil.remove(id);
                if (handle[0] != null) {
                    handle[0].cancel();
                }
                return;
            }
            Location current = vehicle.getLocation();
            Location previous = lastAllowed.get(id);
            if (previous == null || previous.getWorld() != current.getWorld()) {
                lastAllowed.put(id, current);
                return;
            }
            DominionDTO crossing = blockingDominion(vehicle, previous, current);
            if (crossing != null) {
                Location clamped = clampAtBorder(vehicle, previous, current, crossing);
                pushBack(vehicle, clamped);
                lastAllowed.put(id, clamped);
                blockedUntil.put(id, System.currentTimeMillis() + BLOCK_WINDOW_MILLIS);
                return;
            }
            blockedUntil.remove(id);
            lastAllowed.put(id, current);
        }, vehicle, 1, SAMPLE_PERIOD_TICKS);
    }

    /**
     * Computes where the vehicle should stop: on the claim border padded by its collision
     * box. When the vehicle already touches the border, pushes it out through the nearest
     * face instead of restoring the previous position, which caused a visible stutter.
     */
    private static Location clampAtBorder(Vehicle vehicle, Location from, Location to,
                                          DominionDTO crossing) {
        BoundingBox box = vehicle.getBoundingBox();
        double halfWidth = box == null ? 0.5 : box.getWidthX() / 2.0;
        double halfLength = box == null ? 0.5 : box.getWidthZ() / 2.0;
        Location clamped = BoundaryGeometry.clampBeforeHorizontalEntry(from, to, crossing.getCuboid(),
                halfWidth + CLAMP_MARGIN, halfLength + CLAMP_MARGIN, CLAMP_MARGIN);
        if (clamped != null) {
            return clamped;
        }
        return BoundaryGeometry.pushOutsideHorizontally(to, crossing.getCuboid(),
                halfWidth + CLAMP_MARGIN, halfLength + CLAMP_MARGIN, CLAMP_MARGIN);
    }

    private static void pushBack(Vehicle vehicle, Location safe) {
        Location current = vehicle.getLocation();
        // While the player keeps pushing, the clamp target is the same border point every
        // tick. Skipping the redundant teleport avoids the back-and-forth jitter.
        boolean moved = current.getWorld() != safe.getWorld()
                || current.distanceSquared(safe) > 1.0E-4;
        if (moved) {
            // Region threading (Folia) rejects the synchronous teleport: it must be async.
            if (isPaper()) {
                vehicle.teleportAsync(safe);
            } else {
                vehicle.teleport(safe);
            }
        }
        vehicle.setVelocity(new Vector(0, 0, 0));
        XLogger.debug("Blocked vehicle {0} at the dominion border", vehicle.getType());
    }

    /**
     * Returns the dominion that should block this movement. While a vehicle is already
     * pressed against the border, any overlap with the destination box counts, even through
     * the previous-position exemption, so it does not alternate between blocked and allowed.
     */
    private @Nullable DominionDTO blockingDominion(Vehicle vehicle, Location from, Location to) {
        DominionDTO crossing = firstBlockedDominion(vehicle, from, to);
        if (crossing != null) {
            return crossing;
        }
        return isBlocked(vehicle.getUniqueId()) ? overlappingDeniedDominion(vehicle, to) : null;
    }

    private boolean isBlocked(UUID id) {
        Long until = blockedUntil.get(id);
        if (until == null) {
            return false;
        }
        if (until <= System.currentTimeMillis()) {
            blockedUntil.remove(id);
            return false;
        }
        return true;
    }

    /** Returns a denying dominion the destination collision box overlaps, ignoring the origin. */
    private static @Nullable DominionDTO overlappingDeniedDominion(Vehicle vehicle, Location to) {
        BoundingBox box = destinationBox(vehicle, to);
        if (box == null) {
            return null;
        }
        for (Location sample : samples(box, to)) {
            DominionDTO dominion = CacheManager.instance.getDominion(sample);
            if (dominion == null || dominion.getWorld() == null) {
                continue;
            }
            if (dominion.getEnvFlagValue(Flags.VEHICLE_BOUNDARY)) {
                continue;
            }
            if (BoundaryGeometry.containsHorizontally(dominion.getCuboid(), sample)) {
                return dominion;
            }
        }
        return null;
    }

    private static @Nullable DominionDTO firstBlockedDominion(Vehicle vehicle, Location from, Location to) {
        BoundingBox box = destinationBox(vehicle, to);
        if (box == null) {
            return null;
        }
        double dx = from.getX() - to.getX();
        double dy = from.getY() - to.getY();
        double dz = from.getZ() - to.getZ();
        for (Location sample : samples(box, to)) {
            DominionDTO dominion = CacheManager.instance.getDominion(sample);
            if (dominion == null || dominion.getWorld() == null) {
                continue;
            }
            if (dominion.getEnvFlagValue(Flags.VEHICLE_BOUNDARY)) {
                continue;
            }
            Location previous = sample.clone().add(dx, dy, dz);
            if (BoundaryGeometry.containsHorizontally(dominion.getCuboid(), previous)) {
                continue;
            }
            if (BoundaryGeometry.containsHorizontally(dominion.getCuboid(), sample)) {
                return dominion;
            }
        }
        return null;
    }

    private static boolean entersDeniedDominion(Vehicle vehicle, Location from, Location to) {
        return firstBlockedDominion(vehicle, from, to) != null;
    }

    /** Collision box translated to the destination position. */
    private static BoundingBox destinationBox(Vehicle vehicle, Location to) {
        BoundingBox box = vehicle.getBoundingBox();
        if (box == null) {
            return null;
        }
        Location current = vehicle.getLocation();
        return box.shift(to.getX() - current.getX(),
                to.getY() - current.getY(),
                to.getZ() - current.getZ());
    }

    /** Samples the horizontal footprint of the box at its centre height. */
    private static List<Location> samples(BoundingBox box, Location worldLocation) {
        double minX = box.getMinX(), maxX = box.getMaxX();
        double minZ = box.getMinZ(), maxZ = box.getMaxZ();
        double centerX = (minX + maxX) / 2.0;
        double centerZ = (minZ + maxZ) / 2.0;
        double y = box.getCenterY();
        double[][] points = {
                {minX, minZ}, {minX, maxZ}, {maxX, minZ}, {maxX, maxZ},
                {centerX, minZ}, {centerX, maxZ}, {minX, centerZ}, {maxX, centerZ},
                {centerX, centerZ}
        };
        List<Location> locations = new ArrayList<>(points.length);
        for (double[] point : points) {
            locations.add(new Location(worldLocation.getWorld(), point[0], y, point[1]));
        }
        return locations;
    }
}
