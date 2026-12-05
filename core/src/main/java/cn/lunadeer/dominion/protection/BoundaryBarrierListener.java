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
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.AreaEffectCloud;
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
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.projectiles.ProjectileSource;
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

    /** Projectiles whose border impact must be an explosion, not a vapour trail. */
    static boolean isExplosiveProjectile(Projectile projectile) {
        if (isWindCharge(projectile) || projectile instanceof DragonFireball) {
            // A wind charge bursts and a dragon fireball leaves a breath cloud; neither is a
            // plain explosion, so both are handled by their own native effect.
            return false;
        }
        return projectile instanceof Fireball || projectile instanceof Firework;
    }

    /** Wind charges exist as their own API type only after the 1.20.1 compile baseline. */
    private static boolean isWindCharge(Projectile projectile) {
        String type = projectile.getType().name();
        return "WIND_CHARGE".equals(type) || "BREEZE_WIND_CHARGE".equals(type);
    }

    /**
     * Applies the projectile's own impact just outside the denied claim. Every type keeps the
     * effect the game would have produced had the wall been a real block:
     * <ul>
     *   <li>wind charge: native wind burst ({@code explode()});</li>
     *   <li>dragon fireball: native dragon's breath cloud;</li>
     *   <li>firework rocket: native detonation;</li>
     *   <li>fireball family: explosion with the projectile's own power and fire flag;</li>
     *   <li>everything else (splash potion, experience bottle, ender pearl, snowball, ...):
     *   dropped on the border and left to the game to resolve, which keeps their real effect.</li>
     * </ul>
     * The follow-up events are correlated by {@link BoundaryExplosionContext}, so blocks,
     * entities and knockback inside the claim are excluded from the blast.
     */
    private static void applyImpactOutside(Projectile projectile, Location outside,
                                           DominionDTO denied) {
        BoundaryExplosionContext.remember(projectile, denied);
        if (isWindCharge(projectile)) {
            explodeWindChargeOutside(projectile, outside);
            return;
        }
        World world = outside.getWorld();
        if (world == null) {
            projectile.remove();
            return;
        }
        if (projectile instanceof Firework firework) {
            detonateFireworkOutside(firework, outside);
            return;
        }
        if (projectile instanceof DragonFireball) {
            spawnDragonBreathCloud(world, outside, projectile);
            return;
        }
        if (isExplosiveProjectile(projectile) && projectile instanceof Explosive explosive) {
            world.createExplosion(projectile, outside, explosive.getYield(),
                    explosive.isIncendiary(), true);
            projectile.remove();
            return;
        }
        dropOutside(projectile, outside);
    }

    /** Native wind burst at the wall; {@code explode()} is resolved reflectively. */
    private static void explodeWindChargeOutside(Projectile projectile, Location outside) {
        Runnable explode = () -> explodeWindCharge(projectile);
        if (teleportNow(projectile, outside)) {
            explode.run();
            return;
        }
        if (isPaper()) {
            projectile.teleportAsync(outside).whenComplete((success, failure) -> {
                // Whether the move succeeded or not the burst must happen; the remembered
                // context keeps the claim itself free of the knockback. A charge that already
                // burst during the asynchronous move is no longer valid and is skipped.
                if (projectile.isValid()) {
                    Scheduler.runEntityTask(explode, projectile);
                }
            });
            return;
        }
        projectile.teleport(outside);
        explode.run();
    }

    private static void explodeWindCharge(Projectile projectile) {
        if (!projectile.isValid()) {
            return;
        }
        try {
            Class<?> windCharge = Class.forName("org.bukkit.entity.AbstractWindCharge");
            if (windCharge.isInstance(projectile)) {
                windCharge.getMethod("explode").invoke(projectile);
                return;
            }
        } catch (ReflectiveOperationException ignored) {
            // Older servers have no wind charge at all; fall through to a best-effort burst.
        }
        World world = projectile.getWorld();
        world.createExplosion(projectile, projectile.getLocation(), 1.2f, false, false);
        projectile.remove();
    }

    /** Native dragon fireball effect: a lingering dragon's breath cloud on the wall. */
    private static void spawnDragonBreathCloud(World world, Location outside,
                                               Projectile projectile) {
        AreaEffectCloud cloud = world.spawn(outside, AreaEffectCloud.class);
        cloud.setParticle(Particle.DRAGON_BREATH);
        cloud.setRadius(3.0f);
        cloud.setDuration(600);
        cloud.setRadiusPerTick((7.0f - cloud.getRadius()) / (float) cloud.getDuration());
        PotionEffectType harm = PotionEffectType.getByName("instant_damage");
        if (harm == null) {
            harm = PotionEffectType.getByName("harm");
        }
        if (harm != null) {
            cloud.addCustomEffect(new PotionEffect(harm, 1, 1), true);
        }
        ProjectileSource source = projectile.getShooter();
        if (source != null) {
            cloud.setSource(source);
        }
        projectile.remove();
    }

    private static void detonateFireworkOutside(Firework firework, Location outside) {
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
    }

    /**
     * Drops an impact projectile on the border with its horizontal motion stopped. The game
     * then resolves the collision just outside the claim, so a splash potion splashes, an
     * experience bottle breaks, an ender pearl lands and a snowball shatters as usual.
     */
    private static void dropOutside(Projectile projectile, Location outside) {
        Vector velocity = projectile.getVelocity();
        velocity.setX(0.0D);
        velocity.setZ(0.0D);
        if (teleportNow(projectile, outside)) {
            projectile.setVelocity(velocity);
            return;
        }
        if (isPaper()) {
            projectile.teleportAsync(outside).whenComplete((success, failure) -> {
                if (Boolean.TRUE.equals(success) && projectile.isValid()) {
                    Scheduler.runEntityTask(() -> projectile.setVelocity(velocity), projectile);
                }
            });
            return;
        }
        projectile.teleport(outside);
        projectile.setVelocity(velocity);
    }

    /** Synchronous teleport, rejected by Folia when the destination belongs to another region. */
    private static boolean teleportNow(Entity entity, Location destination) {
        try {
            return entity.teleport(destination);
        } catch (RuntimeException ignored) {
            return false;
        }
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
            if (entity instanceof Projectile projectile) {
                if (leavesEntityBehind(projectile)) {
                    // Arrows, spectral arrows and tridents stay in the world: park them on the
                    // border instead of deleting them.
                    if (isPaper()) {
                        projectile.teleportAsync(clamped);
                    } else {
                        projectile.teleport(clamped);
                    }
                    projectile.setVelocity(new Vector(0, 0, 0));
                    lastAllowed.put(id, clamped);
                    return;
                }
                // Every other projectile keeps its own impact effect. A generic explosion or a
                // silent removal used to replace splash potions, experience bottles, ender
                // pearls, snowballs and wind charges with someone else's result.
                applyImpactOutside(projectile, clamped, crossing);
                lastAllowed.put(id, clamped);
                stopTracking(id, handle[0]);
                return;
            }
            if (isPaper()) {
                entity.teleportAsync(clamped);
            } else {
                entity.teleport(clamped);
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
     * Relocates a projectile that hit something inside a claim it reached from outside, so the
     * game itself applies the real impact at the border.
     * <p>
     * The projectile is moved synchronously and the event is left uncancelled, because the
     * server hashes the impact position from the entity after this event: fireballs explode at
     * their own position, a splash potion breaks at its own block position, an experience
     * bottle drops its orbs there and an ender pearl teleports its owner there. Cancelling is
     * not enough (a cancelled block hit is still executed by fireballs, wind charges and
     * potions), so it is only used when the projectile cannot be moved on Folia and the hit was
     * on an entity, which cancellation does stop.
     * <p>
     * Potions are included: relocating a splash potion before the splash event makes the server
     * compute its particles and distance-scaled intensities at the wall.
     * {@link PotionBoundaryProtectionListener} still zeroes the intensity of every target inside
     * a denying claim.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onProjectileHit(ProjectileHitEvent event) {
        if (!Flags.ITEM_BOUNDARY.getEnable()) {
            return;
        }
        Projectile projectile = event.getEntity();
        Location hit = hitLocation(event, projectile);
        DominionDTO denied = deniedBoundaryDominion(hit, Flags.ITEM_BOUNDARY);
        if (denied == null || !originatedOutside(projectile, denied)) {
            return;
        }
        Location outside = outsideOf(projectile, hit, denied);
        BoundaryExplosionContext.remember(projectile, denied);
        if (leavesEntityBehind(projectile)) {
            // Arrows, spectral arrows and tridents stay in the world: park them on the border.
            event.setCancelled(true);
            dropOutside(projectile, outside);
            lastAllowed.put(projectile.getUniqueId(), outside);
            return;
        }
        if (teleportNow(projectile, outside)) {
            lastAllowed.put(projectile.getUniqueId(), outside);
            return;
        }
        // A synchronous teleport is rejected by Folia when the border is also a region border.
        // Only an entity hit can be replaced by a replayed impact; a block hit keeps running at
        // its original position and the remembered context clips the claim from the blast.
        if (event.getHitEntity() != null) {
            event.setCancelled(true);
            applyImpactOutside(projectile, outside, denied);
        }
        lastAllowed.put(projectile.getUniqueId(), outside);
    }

    /** The border point just outside the entered face, closest to the hit position. */
    private Location outsideOf(Projectile projectile, Location hit, DominionDTO denied) {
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
        return outside;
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
     * <p>
     * Thrown potions are not position-tracked (their own listener owns the splash), so their
     * launch origin decides whether the potion was used inside the claim or entered it.
     */
    private boolean originatedOutside(Entity entity, DominionDTO dominion) {
        Location last = lastAllowed.get(entity.getUniqueId());
        if (last == null && entity instanceof ThrownPotion potion) {
            last = PotionBoundaryProtectionListener.launchOrigin(potion);
        }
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
