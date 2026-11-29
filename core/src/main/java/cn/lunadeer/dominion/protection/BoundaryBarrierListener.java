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
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Item;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static cn.lunadeer.dominion.utils.Misc.isPaper;

/**
 * Simulates an invisible wall on the vertical borders of a dominion for item entities and
 * projectiles.
 * <p>
 * Bukkit fires no movement event for items or non-living projectiles, so each tracked entity
 * gets a lightweight repeating task on its own region/entity scheduler (Folia safe). The
 * task samples the travelled segment and pushes the entity back to the last allowed position
 * as soon as it would enter a dominion whose {@link Flags#ITEM_BOUNDARY} is denied.
 * <p>
 * Only entering is blocked: an item that already spawned inside a claim may still leave.
 * The tracking budget is bounded so a large farm cannot flood the scheduler.
 */
public class BoundaryBarrierListener implements Listener {

    /** How often a projectile position is sampled, in ticks. */
    private static final int PROJECTILE_PERIOD_TICKS = 2;
    /** How often an item position is sampled, in ticks. */
    private static final int ITEM_PERIOD_TICKS = 10;
    /** Items stop being tracked after this many ticks, when they have normally settled. */
    private static final int ITEM_TRACK_TICKS = 400;
    /** Upper bound of concurrently tracked entities. */
    private static final int MAX_TRACKED = 1024;
    /** Sampling distance along the travelled segment, in blocks. */
    private static final double SAMPLE_STEP = 0.5;
    /** Items farther than this from every claim are ignored at spawn time. */
    private static final double ITEM_TRACK_RADIUS = 8.0;

    private final Map<UUID, Location> lastAllowed = new ConcurrentHashMap<>();
    private final Set<UUID> tracked = ConcurrentHashMap.newKeySet();

    public BoundaryBarrierListener(JavaPlugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onProjectileLaunch(ProjectileLaunchEvent event) {
        if (!Flags.ITEM_BOUNDARY.getEnable()) {
            return;
        }
        track(event.getEntity(), PROJECTILE_PERIOD_TICKS, -1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemSpawn(ItemSpawnEvent event) {
        if (!Flags.ITEM_BOUNDARY.getEnable()) {
            return;
        }
        if (!nearAnyDominion(event.getLocation())) {
            return;
        }
        track(event.getEntity(), ITEM_PERIOD_TICKS, ITEM_TRACK_TICKS);
    }

    /**
     * Also covers entities that are not Bukkit projectiles: primed TNT, falling blocks and any
     * custom projectile-like entity another plugin spawns without a launch event.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntitySpawn(EntitySpawnEvent event) {
        if (!Flags.ITEM_BOUNDARY.getEnable()) {
            return;
        }
        Entity entity = event.getEntity();
        if (!isBoundaryEntity(entity)) {
            return;
        }
        // Primed TNT and falling blocks often spawn above a claim or far away and then fall
        // into it, so the "near a claim" shortcut must not skip them.
        boolean hazard = entity instanceof TNTPrimed || entity instanceof FallingBlock;
        if (!hazard && !nearAnyDominion(event.getLocation())) {
            return;
        }
        track(entity, PROJECTILE_PERIOD_TICKS, ITEM_TRACK_TICKS);
    }

    /** Entities that the item/projectile boundary switch keeps outside. */
    static boolean isBoundaryEntity(Entity entity) {
        if (entity == null) {
            return false;
        }
        return entity instanceof Item
                || entity instanceof Projectile
                || entity instanceof TNTPrimed
                || entity instanceof FallingBlock;
    }

    private void track(Entity entity, int periodTicks, int maxTicks) {
        if (entity == null) {
            return;
        }
        UUID id = entity.getUniqueId();
        if (tracked.size() >= MAX_TRACKED) {
            XLogger.debug("Boundary barrier tracking budget reached; skipped {0}", entity.getType());
            return;
        }
        if (!tracked.add(id)) {
            return;
        }
        lastAllowed.put(id, entity.getLocation());
        int[] elapsed = {0};
        CancellableTask[] handle = new CancellableTask[1];
        handle[0] = Scheduler.runEntityTaskRepeat(() -> {
            if (!entity.isValid()) {
                stopTracking(id, handle[0]);
                return;
            }
            elapsed[0] += periodTicks;
            if (maxTicks > 0 && elapsed[0] > maxTicks) {
                stopTracking(id, handle[0]);
                return;
            }
            Location current = entity.getLocation();
            Location previous = lastAllowed.get(id);
            if (previous == null || previous.getWorld() != current.getWorld()) {
                lastAllowed.put(id, current);
                return;
            }
            if (!crossesIntoDeniedDominion(previous, current)) {
                lastAllowed.put(id, current);
                return;
            }
            // Keep the entity outside: restore the last position where it was still allowed.
            // Region threading (Folia) rejects the synchronous teleport.
            if (isPaper()) {
                entity.teleportAsync(previous);
            } else {
                entity.teleport(previous);
            }
            if (entity instanceof Projectile projectile) {
                projectile.setVelocity(new Vector(0, 0, 0));
            }
        }, entity, 1, periodTicks);
    }

    private void stopTracking(UUID id, @Nullable CancellableTask handle) {
        lastAllowed.remove(id);
        tracked.remove(id);
        if (handle != null) {
            handle.cancel();
        }
    }

    /**
     * Samples the segment travelled since the previous tick and reports whether it enters a
     * dominion that denies {@link Flags#ITEM_BOUNDARY}.
     */
    static boolean crossesIntoDeniedDominion(Location from, Location to) {
        if (from.getWorld() == null || from.getWorld() != to.getWorld()) {
            return false;
        }
        double dx = to.getX() - from.getX();
        double dz = to.getZ() - from.getZ();
        double distance = Math.sqrt(dx * dx + dz * dz);
        int steps = Math.max(1, (int) Math.ceil(distance / SAMPLE_STEP));
        for (int step = 1; step <= steps; step++) {
            double ratio = step / (double) steps;
            Location sample = new Location(to.getWorld(),
                    from.getX() + dx * ratio,
                    from.getY() + (to.getY() - from.getY()) * ratio,
                    from.getZ() + dz * ratio);
            DominionDTO dominion = CacheManager.instance.getDominion(sample);
            if (dominion == null || dominion.getWorld() == null) {
                continue;
            }
            if (dominion.getEnvFlagValue(Flags.ITEM_BOUNDARY)) {
                continue;
            }
            // An entity that already started inside (full 3D bounds) may move freely; only
            // entry is blocked. Using 3D containment also catches entities falling in from
            // above, whose x/z are already inside the claim before they enter it.
            if (BoundaryGeometry.containsInclusive(dominion.getCuboid(), from)) {
                continue;
            }
            if (BoundaryGeometry.containsInclusive(dominion.getCuboid(), sample)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Items only need tracking when they spawn close to a claim border; everything else
     * cannot reach a claim without a water flow or explosion, both of which are already
     * protected by the environment flags.
     */
    private static boolean nearAnyDominion(Location location) {
        if (location.getWorld() == null) {
            return false;
        }
        if (CacheManager.instance.getDominion(location) != null) {
            return true;
        }
        double diagonal = ITEM_TRACK_RADIUS * 0.7071;
        double[][] offsets = {
                {ITEM_TRACK_RADIUS, 0}, {-ITEM_TRACK_RADIUS, 0},
                {0, ITEM_TRACK_RADIUS}, {0, -ITEM_TRACK_RADIUS},
                {diagonal, diagonal}, {diagonal, -diagonal},
                {-diagonal, diagonal}, {-diagonal, -diagonal}
        };
        for (double[] offset : offsets) {
            Location sample = location.clone().add(offset[0], 0, offset[1]);
            if (CacheManager.instance.getDominion(sample) != null) {
                return true;
            }
        }
        return false;
    }
}
