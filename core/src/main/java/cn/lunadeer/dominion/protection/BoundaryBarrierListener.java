package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.cache.CacheManager;
import cn.lunadeer.dominion.utils.BoundaryGeometry;
import cn.lunadeer.dominion.utils.XLogger;
import cn.lunadeer.dominion.utils.scheduler.CancellableTask;
import cn.lunadeer.dominion.utils.scheduler.Scheduler;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.DragonFireball;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EvokerFangs;
import org.bukkit.entity.Explosive;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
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
 * Simulates an invisible wall on the vertical borders of a dominion for dropped entities and
 * projectiles. Dropped items use {@link Flags#DROP_BOUNDARY}; projectiles, potions, special
 * attacks, primed TNT and falling blocks use {@link Flags#ITEM_BOUNDARY}.
 * <p>
 * Bukkit fires no cancellable movement event for items or non-living projectiles, so each
 * tracked entity gets a lightweight repeating task on its own region/entity scheduler
 * (Folia safe). The task samples the travelled segment and clamps the entity to the border
 * instead of restoring the previous position, so the stop is not a visible bounce.
 * <p>
 * Where a cancellable source event exists, the effect is stopped before it is applied:
 * a falling block landing, a primed TNT exploding and a projectile impact inside a denied
 * claim are cancelled when the entity came from outside.
 * <p>
 * Only entering is blocked: an item that already spawned inside a claim may still leave.
 * The tracking budget is bounded so a large farm cannot flood the scheduler.
 */
public class BoundaryBarrierListener implements Listener {

    /** How often a projectile position is sampled, in ticks. */
    private static final int PROJECTILE_PERIOD_TICKS = 2;
    /** How often an item position is sampled, in ticks. */
    private static final int ITEM_PERIOD_TICKS = 4;
    /** How far outside the border a clamped entity is kept, so it is never "inside". */
    private static final double CLAMP_MARGIN = 0.05;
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
        registerKnockbackBridge(plugin);
    }

    /**
     * Paper exposes {@code EntityPushedByEntityAttackEvent} only after the 1.20.1 compile
     * baseline, so it is registered reflectively when the running server provides it.
     */
    private static void registerKnockbackBridge(JavaPlugin plugin) {
        try {
            Class<?> eventType = Class.forName(
                    "io.papermc.paper.event.entity.EntityPushedByEntityAttackEvent");
            @SuppressWarnings("unchecked")
            Class<? extends Event> eventClass = (Class<? extends Event>) eventType;
            plugin.getServer().getPluginManager().registerEvent(
                    eventClass,
                    new Listener() {
                    },
                    EventPriority.HIGHEST,
                    (listener, event) -> {
                        try {
                            Object pushedBy = eventType.getMethod("getPushedBy").invoke(event);
                            Object victim = eventType.getMethod("getEntity").invoke(event);
                            if (pushedBy instanceof Entity pusher && victim instanceof Entity target
                                    && BoundaryExplosionContext.deniesKnockback(pusher, target)) {
                                ((Cancellable) event).setCancelled(true);
                            }
                        } catch (ReflectiveOperationException ignored) {
                        }
                    },
                    plugin);
        } catch (ClassNotFoundException ignored) {
            // Spigot and older Paper do not provide the event; nothing to bridge.
        }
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
        if (!Flags.DROP_BOUNDARY.getEnable()) {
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
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntitySpawn(EntitySpawnEvent event) {
        Entity entity = event.getEntity();
        if (!isBoundaryEntity(entity)) {
            return;
        }
        EnvFlag flag = boundaryFlag(entity);
        if (!flag.getEnable()) {
            return;
        }
        if (entity instanceof EvokerFangs fangs) {
            blockFangsSpawn(fangs, event);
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

    /** Entities that the drop/projectile boundary switches keep outside. */
    static boolean isBoundaryEntity(Entity entity) {
        if (entity == null) {
            return false;
        }
        // Potions are handled by their own boundary listener (splash, lingering cloud).
        if (entity instanceof ThrownPotion) {
            return false;
        }
        return entity instanceof Item
                || entity instanceof ExperienceOrb
                || entity instanceof Projectile
                || entity instanceof TNTPrimed
                || entity instanceof FallingBlock
                || entity instanceof EvokerFangs;
    }

    /** The boundary switch that owns this entity. */
    static EnvFlag boundaryFlag(Entity entity) {
        return entity instanceof Item || entity instanceof ExperienceOrb
                ? Flags.DROP_BOUNDARY
                : Flags.ITEM_BOUNDARY;
    }

    /**
     * Evoker fangs are an effect entity: they may only be created inside a claim when the
     * projectile boundary allows it, or when the evoker that owns them is already inside.
     */
    private static void blockFangsSpawn(EvokerFangs fangs, EntitySpawnEvent event) {
        DominionDTO denied = deniedBoundaryDominion(fangs.getLocation(), Flags.ITEM_BOUNDARY);
        if (denied == null) {
            return;
        }
        LivingEntity owner = fangs.getOwner();
        if (owner != null
                && BoundaryGeometry.containsInclusive(denied.getCuboid(), owner.getLocation())) {
            return;
        }
        event.setCancelled(true);
    }

    /**
     * Returns whether the projectile stays in the world after it stops. Arrows and tridents
     * can be left stuck on the border; fireballs, snowballs, eggs and similar projectiles
     * disappear on impact, so a stopped one would otherwise hover in the air.
     */
    static boolean leavesEntityBehind(Projectile projectile) {
        return switch (projectile.getType().name()) {
            case "ARROW", "SPECTRAL_ARROW", "TRIDENT" -> true;
            default -> false;
        };
    }

    /** Projectiles that create an explosion on impact instead of simply disappearing. */
    static boolean isExplosiveProjectile(Projectile projectile) {
        if (projectile instanceof DragonFireball) {
            return false; // it creates a lingering cloud, not an explosion
        }
        return projectile instanceof Fireball || projectile instanceof Firework;
    }

    /** Wind charges exist as their own API type only after the 1.20.1 compile baseline. */
    private static boolean isWindCharge(Projectile projectile) {
        String type = projectile.getType().name();
        return "WIND_CHARGE".equals(type) || "BREEZE_WIND_CHARGE".equals(type);
    }

    /**
     * Detonates the projectile just outside the denied claim. The following explosion events
     * are correlated by {@link BoundaryExplosionContext}, so blocks, entities and knockback
     * inside the claim are excluded from the blast.
     */
    private static void detonateOutside(Projectile projectile, Location outside, DominionDTO denied) {
        BoundaryExplosionContext.remember(projectile, denied);
        if (projectile instanceof Firework firework) {
            Runnable detonate = () -> {
                if (firework.isValid()) {
                    firework.detonate();
                }
            };
            if (isPaper()) {
                firework.teleportAsync(outside).thenAccept(success -> {
                    if (Boolean.TRUE.equals(success)) {
                        Scheduler.runEntityTask(detonate, firework);
                    } else {
                        firework.remove();
                    }
                });
            } else {
                firework.teleport(outside);
                detonate.run();
            }
            return;
        }
        World world = outside.getWorld();
        if (world == null) {
            projectile.remove();
            return;
        }
        boolean windCharge = isWindCharge(projectile);
        float power = projectile instanceof Explosive explosive ? explosive.getYield() : 1.0f;
        boolean fire = projectile instanceof Explosive explosive && explosive.isIncendiary();
        boolean breakBlocks = !windCharge;
        if (windCharge) {
            power = 1.2f;
        }
        world.createExplosion(projectile, outside, power, fire, breakBlocks);
        projectile.remove();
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
            EnvFlag flag = boundaryFlag(entity);
            DominionDTO crossing = firstDeniedDominion(previous, current, flag);
            if (crossing == null) {
                lastAllowed.put(id, current);
                return;
            }
            // Keep the entity outside by stopping it on the border face. Restoring the
            // previous position used to look like a bounce; clamping stays where the wall
            // should be. Region threading (Folia) rejects the synchronous teleport.
            Location clamped = BoundaryGeometry.clampBeforeEntry(
                    previous, current, crossing.getCuboid(), CLAMP_MARGIN);
            if (clamped == null) {
                clamped = BoundaryGeometry.pushOutsideHorizontally(
                        current, crossing.getCuboid(), 0, 0, CLAMP_MARGIN);
            }
            if (entity instanceof Projectile projectile && isExplosiveProjectile(projectile)) {
                detonateOutside(projectile, clamped, crossing);
                stopTracking(id, handle[0]);
                return;
            }
            if (entity instanceof Projectile projectile && !leavesEntityBehind(projectile)) {
                // Snowballs, eggs and similar impact projectiles vanish; a velocity-zeroed
                // one would hang in the air at the border, so remove it.
                projectile.remove();
                stopTracking(id, handle[0]);
                return;
            }
            if (isPaper()) {
                entity.teleportAsync(clamped);
            } else {
                entity.teleport(clamped);
            }
            if (entity instanceof Projectile projectile) {
                projectile.setVelocity(new Vector(0, 0, 0));
            }
            lastAllowed.put(id, clamped);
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
     * Samples the segment travelled since the previous tick and returns the first dominion
     * that denies the given boundary flag and is entered by the entity.
     */
    static @Nullable DominionDTO firstDeniedDominion(Location from, Location to, EnvFlag flag) {
        if (!flag.getEnable() || from.getWorld() == null || from.getWorld() != to.getWorld()) {
            return null;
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
            if (BoundaryFlags.allows(dominion, flag)) {
                continue;
            }
            // An entity that already started inside (full 3D bounds) may move freely; only
            // entry is blocked. Using 3D containment also catches entities falling in from
            // above, whose x/z are already inside the claim before they enter it.
            if (BoundaryGeometry.containsInclusive(dominion.getCuboid(), from)) {
                continue;
            }
            if (BoundaryGeometry.containsInclusive(dominion.getCuboid(), sample)) {
                return dominion;
            }
        }
        return null;
    }

    static boolean crossesIntoDeniedDominion(Location from, Location to, EnvFlag flag) {
        return firstDeniedDominion(from, to, flag) != null;
    }

    /**
     * Cancels a falling block landing inside a claim it entered from outside, before the
     * block is placed. {@link Flags#GRAVITY_BLOCK} keeps governing ordinary landings.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFallingBlockLand(EntityChangeBlockEvent event) {
        if (!Flags.ITEM_BOUNDARY.getEnable()) {
            return;
        }
        if (!(event.getEntity() instanceof FallingBlock falling)) {
            return;
        }
        DominionDTO denied = deniedBoundaryDominion(event.getBlock().getLocation(), Flags.ITEM_BOUNDARY);
        if (denied == null || !originatedOutside(falling, denied)) {
            return;
        }
        event.setCancelled(true);
        falling.remove();
    }

    /**
     * Cancels a primed TNT explosion inside a claim the TNT reached from outside. TNT primed
     * and kept inside a claim is left to the explosion switches.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onExplosionPrime(ExplosionPrimeEvent event) {
        if (!Flags.ITEM_BOUNDARY.getEnable()) {
            return;
        }
        if (!(event.getEntity() instanceof TNTPrimed tnt)) {
            return;
        }
        DominionDTO denied = deniedBoundaryDominion(tnt.getLocation(), Flags.ITEM_BOUNDARY);
        if (denied == null || !originatedOutside(tnt, denied)) {
            return;
        }
        event.setCancelled(true);
        tnt.remove();
    }

    /**
     * Cancels a projectile impact inside a claim it reached from outside, before the impact
     * effect (ignition, block change, ...) is applied. Explosive projectiles detonate just
     * outside instead of disappearing. Thrown potions keep their own effect listener.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onProjectileHit(ProjectileHitEvent event) {
        if (!Flags.ITEM_BOUNDARY.getEnable()) {
            return;
        }
        Projectile projectile = event.getEntity();
        if (projectile instanceof ThrownPotion) {
            return;
        }
        Location hit = hitLocation(event, projectile);
        DominionDTO denied = deniedBoundaryDominion(hit, Flags.ITEM_BOUNDARY);
        if (denied == null || !originatedOutside(projectile, denied)) {
            return;
        }
        event.setCancelled(true);
        if (isExplosiveProjectile(projectile)) {
            Location previous = lastAllowed.get(projectile.getUniqueId());
            if (previous == null) {
                previous = projectile.getLocation();
            }
            Location outside = BoundaryGeometry.clampBeforeEntry(
                    previous, hit, denied.getCuboid(), CLAMP_MARGIN);
            if (outside == null) {
                outside = BoundaryGeometry.pushOutsideHorizontally(
                        hit, denied.getCuboid(), 0, 0, CLAMP_MARGIN);
            }
            detonateOutside(projectile, outside, denied);
            return;
        }
        projectile.remove();
    }

    private static Location hitLocation(ProjectileHitEvent event, Projectile projectile) {
        if (event.getHitBlock() != null) {
            return event.getHitBlock().getLocation();
        }
        if (event.getHitEntity() != null) {
            return event.getHitEntity().getLocation();
        }
        return projectile.getLocation();
    }

    /** Resolves a dominion at the position that denies the given boundary flag. */
    private static @Nullable DominionDTO deniedBoundaryDominion(Location location, EnvFlag flag) {
        if (!flag.getEnable() || location == null || location.getWorld() == null) {
            return null;
        }
        DominionDTO dominion = CacheManager.instance.getDominion(location);
        if (dominion == null || dominion.getWorld() == null) {
            return null;
        }
        return BoundaryFlags.allows(dominion, flag) ? null : dominion;
    }

    /**
     * Returns whether the tracked entity last stood outside the given dominion. Untracked
     * entities are never cancelled, so a reload cannot break normal use inside a claim.
     */
    private boolean originatedOutside(Entity entity, DominionDTO dominion) {
        Location last = lastAllowed.get(entity.getUniqueId());
        if (last == null || last.getWorld() == null) {
            return false;
        }
        if (!last.getWorld().equals(dominion.getWorld())) {
            return true;
        }
        return !BoundaryGeometry.containsInclusive(dominion.getCuboid(), last);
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
