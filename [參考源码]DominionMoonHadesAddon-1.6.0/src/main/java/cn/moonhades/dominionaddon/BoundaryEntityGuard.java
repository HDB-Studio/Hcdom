package cn.moonhades.dominionaddon;

import io.papermc.paper.entity.TeleportFlag;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Effect;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.EvokerFangs;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.ThrownExpBottle;
import org.bukkit.entity.Trident;
import org.bukkit.entity.Vehicle;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.vehicle.VehicleCreateEvent;
import org.bukkit.event.vehicle.VehicleMoveEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Tracks movable non-living entities on their Folia entity scheduler and
 * applies the category-specific physical result at the first denied boundary.
 */
final class BoundaryEntityGuard implements Listener {

    private static final long INITIAL_DELAY_TICKS = 1L;
    private static final long CHECK_PERIOD_TICKS = 1L;
    private static final int STATIONARY_RECHECK_TICKS = 20;
    private static final long REMOVED_CONTEXT_GRACE_TICKS = 40L;

    private final JavaPlugin plugin;
    private final BoundaryProtectionService protection;
    private final Map<UUID, TrackingState> tracked = new ConcurrentHashMap<>();

    BoundaryEntityGuard(JavaPlugin plugin, BoundaryProtectionService protection) {
        this.plugin = plugin;
        this.protection = protection;
        plugin.getServer().getGlobalRegionScheduler().runDelayed(
                plugin,
                task -> scanAlreadyLoadedChunks(),
                1L
        );
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntitySpawn(EntitySpawnEvent event) {
        Entity entity = event.getEntity();
        BoundaryCategory category = BoundaryEntityCatalog.categoryOf(entity.getType());
        if (!category.isGuarded() || protection.isExplicitlyExempt(entity)) {
            return;
        }

        Location previous = initializeSpawnContext(entity, category);
        if ((entity instanceof AreaEffectCloud || entity instanceof EvokerFangs)
                && protection.isEffectDenied(entity, entity.getLocation())) {
            event.setCancelled(true);
            return;
        }
        if (requiresContinuousTracking(entity, category)) {
            track(entity, previous);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) {
            initializeLoadedEntity(entity);
        }
    }

    /** Vehicle creation uses its own event, not EntitySpawnEvent. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVehicleCreated(VehicleCreateEvent event) {
        initializeLoadedEntity(event.getVehicle());
    }

    /**
     * Also catch movement in the vehicle's owning region in the same tick.
     * This event cannot be cancelled: use the shared hull-aware return path,
     * retaining passengers rather than ejecting them or deleting the vehicle.
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onVehicleMoved(VehicleMoveEvent event) {
        Vehicle vehicle = event.getVehicle();
        BoundaryCategory category = BoundaryEntityCatalog.categoryOf(vehicle.getType());
        if (category != BoundaryCategory.VEHICLE || topLevelBoundaryVehicle(vehicle) != null) {
            return;
        }
        // A fallback discovery must use FROM, never the already-entered TO
        // position, or it would incorrectly mark the destination as its origin.
        protection.initialize(vehicle, category, event.getFrom());
        track(vehicle, event.getFrom());
        TrackingState state = tracked.get(vehicle.getUniqueId());
        if (state == null || state.returningToBoundary) {
            return;
        }
        BoundaryProtectionService.DeniedCrossing crossing = protection.firstDeniedCrossing(
                vehicle, event.getFrom(), event.getTo()
        );
        if (crossing != null) {
            blockEntry(vehicle, state, crossing);
        }
    }

    private void scanAlreadyLoadedChunks() {
        for (World world : plugin.getServer().getWorlds()) {
            for (Chunk loadedChunk : world.getLoadedChunks()) {
                int chunkX = loadedChunk.getX();
                int chunkZ = loadedChunk.getZ();
                plugin.getServer().getRegionScheduler().execute(
                        plugin,
                        world,
                        chunkX,
                        chunkZ,
                        () -> scanLoadedChunk(world, chunkX, chunkZ)
                );
            }
        }
    }

    private void scanLoadedChunk(World world, int chunkX, int chunkZ) {
        if (!world.isChunkLoaded(chunkX, chunkZ)) {
            return;
        }
        Chunk chunk = world.getChunkAt(chunkX, chunkZ);
        if (!chunk.isEntitiesLoaded()) {
            return;
        }
        for (Entity entity : chunk.getEntities()) {
            initializeLoadedEntity(entity);
        }
    }

    private void initializeLoadedEntity(Entity entity) {
        BoundaryCategory category = BoundaryEntityCatalog.categoryOf(entity.getType());
        if (!category.isGuarded() || protection.isExplicitlyExempt(entity)) {
            return;
        }
        Location current = entity.getLocation();
        protection.initialize(entity, category, current);
        if (requiresContinuousTracking(entity, category)) {
            track(entity, current);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntityRemoved(EntityRemoveEvent event) {
        Entity entity = event.getEntity();
        if (protection.snapshotContext(entity) == null) {
            return;
        }
        UUID entityId = entity.getUniqueId();
        long snapshotGeneration = protection.snapshotGeneration(entity);
        tracked.remove(entityId);
        // Explosion and removal can happen in the same tick. Retain the
        // immutable causal snapshot briefly so source-aware follow-up events
        // can still clip their targets without touching the retired entity.
        plugin.getServer().getGlobalRegionScheduler().runDelayed(
                plugin,
                task -> protection.forgetIfSnapshotGeneration(
                        entityId,
                        snapshotGeneration
                ),
                REMOVED_CONTEXT_GRACE_TICKS
        );
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityTeleport(EntityTeleportEvent event) {
        Entity entity = event.getEntity();
        BoundaryCategory category = BoundaryEntityCatalog.categoryOf(entity.getType());
        if (!category.isGuarded() || protection.isExplicitlyExempt(entity)) {
            return;
        }
        if (topLevelBoundaryVehicle(entity) != null) {
            return;
        }
        TrackingState state = tracked.get(entity.getUniqueId());
        if (state != null && state.returningToBoundary) {
            return;
        }

        BoundaryProtectionService.DeniedCrossing crossing = protection.firstDeniedCrossing(
                entity,
                event.getFrom(),
                event.getTo()
        );
        if (crossing == null) {
            return;
        }

        event.setCancelled(true);
        stopInwardVelocity(entity, crossing.entryFaces());
        if (state != null) {
            state.previousLocation = event.getFrom().clone();
        }
    }

    /** Catches a high-speed projectile in the same tick in which it hits. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onProjectileHit(ProjectileHitEvent event) {
        Projectile projectile = event.getEntity();
        if (!BoundaryEntityCatalog.isGuarded(projectile.getType())
                || protection.isExplicitlyExempt(projectile)) {
            return;
        }

        TrackingState state = tracked.get(projectile.getUniqueId());
        Location previous = state == null
                ? projectile.getLocation()
                : state.previousLocation;
        Location target = hitLocation(event);
        BoundaryProtectionService.DeniedCrossing crossing = protection.firstDeniedCrossing(
                projectile,
                previous,
                target
        );
        if (crossing == null && protection.isEffectDenied(projectile, target)) {
            crossing = protection.firstDeniedCrossing(
                    projectile,
                    projectile.getLocation(),
                    target
            );
        }
        if (crossing == null) {
            return;
        }

        event.setCancelled(true);
        blockEntry(projectile, state, crossing);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onProjectileDeflected(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Projectile projectile)
                || event.getDamager() == projectile
                || !BoundaryEntityCatalog.isGuarded(projectile.getType())
                || protection.isExplicitlyExempt(projectile)) {
            return;
        }
        // Owner changes can be published after this event. Keep the exact
        // damage/deflection point until the owner token actually changes.
        protection.markProjectileReflection(projectile, projectile.getLocation());
    }

    private Location initializeSpawnContext(Entity entity, BoundaryCategory category) {
        Location current = entity.getLocation();
        BoundaryContextStore.BoundaryContext stored = protection.storedContext(entity);
        if (stored != null) {
            return current;
        }

        if (entity instanceof EvokerFangs fangs && fangs.getOwner() != null) {
            Location source = Bukkit.isOwnedByCurrentRegion(fangs.getOwner())
                    ? fangs.getOwner().getLocation()
                    : current;
            protection.setOrigin(fangs, BoundaryCategory.EFFECT_ENTITY, source);
            return current;
        }
        if (entity instanceof Projectile projectile) {
            Location source = BoundaryContextStore.initialProjectileOrigin(projectile);
            protection.setOrigin(projectile, category, source);
            return current;
        }

        protection.setOrigin(entity, category, current);
        return current;
    }

    private boolean requiresContinuousTracking(Entity entity, BoundaryCategory category) {
        return switch (category) {
            case BLOCK_AND_TNT, VEHICLE, DROPPED_ENTITY, PROJECTILE -> true;
            case EFFECT_ENTITY -> entity.getType() == EntityType.AREA_EFFECT_CLOUD;
            case SPECIAL_ENTITY -> true;
            case EXEMPT, UNSUPPORTED -> false;
        };
    }

    private void track(Entity entity, Location previous) {
        TrackingState state = new TrackingState(previous.clone());
        TrackingState alreadyTracked = tracked.putIfAbsent(entity.getUniqueId(), state);
        if (alreadyTracked != null) {
            return;
        }

        entity.getScheduler().runAtFixedRate(
                plugin,
                task -> checkBoundary(task, entity, state),
                () -> tracked.remove(entity.getUniqueId(), state),
                INITIAL_DELAY_TICKS,
                CHECK_PERIOD_TICKS
        );
    }

    private void checkBoundary(ScheduledTask task, Entity entity, TrackingState state) {
        if (!entity.isValid() || entity.isDead()) {
            task.cancel();
            tracked.remove(entity.getUniqueId(), state);
            return;
        }
        if (state.returningToBoundary) {
            return;
        }
        if (protection.isExplicitlyExempt(entity)) {
            task.cancel();
            tracked.remove(entity.getUniqueId(), state);
            return;
        }

        Location current = entity.getLocation();
        Entity controllingVehicle = topLevelBoundaryVehicle(entity);
        if (controllingVehicle != null) {
            state.controlledByVehicle = true;
            state.stationaryTicks = 0;
            state.previousLocation = current;
            return;
        }

        boolean justReleasedFromVehicle = state.controlledByVehicle;
        state.controlledByVehicle = false;
        boolean movedHorizontally = Double.compare(
                state.previousLocation.getX(), current.getX()
        ) != 0 || Double.compare(
                state.previousLocation.getZ(), current.getZ()
        ) != 0;

        BoundaryProtectionService.DeniedCrossing crossing;
        if (movedHorizontally) {
            state.stationaryTicks = 0;
            BoundaryContextStore.BoundaryContext impulseContext =
                    protection.recentImpulseContext(state.previousLocation, current);
            crossing = impulseContext == null
                    ? protection.firstDeniedCrossing(
                    entity,
                    state.previousLocation,
                    current
            ) : protection.firstDeniedCrossing(
                    entity,
                    state.previousLocation,
                    current,
                    impulseContext
            );
        } else if (state.forceContainmentCheck
                || justReleasedFromVehicle
                || ++state.stationaryTicks >= STATIONARY_RECHECK_TICKS) {
            state.stationaryTicks = 0;
            crossing = protection.currentDeniedOverlap(entity, current);
        } else {
            state.previousLocation = current;
            return;
        }
        state.forceContainmentCheck = false;
        if (crossing != null) {
            blockEntry(entity, state, crossing);
            return;
        }
        state.previousLocation = current;
    }

    /** Returns the outermost Bukkit vehicle that owns this passenger's motion. */
    private Entity topLevelBoundaryVehicle(Entity entity) {
        Entity cursor = entity.getVehicle();
        Entity controllingVehicle = null;
        while (cursor != null) {
            if (cursor instanceof Vehicle) {
                controllingVehicle = cursor;
            }
            cursor = cursor.getVehicle();
        }
        return controllingVehicle;
    }

    private void blockEntry(
            Entity entity,
            TrackingState state,
            BoundaryProtectionService.DeniedCrossing crossing
    ) {
        if (!entity.isValid()) {
            return;
        }
        if (crossing.rootCategory() == BoundaryCategory.PROJECTILE
                && entity instanceof Projectile projectile) {
            blockProjectile(projectile, state, crossing);
            return;
        }
        returnEntity(entity, state, crossing, null);
    }

    private void blockProjectile(
            Projectile projectile,
            TrackingState state,
            BoundaryProtectionService.DeniedCrossing crossing
    ) {
        if (projectile instanceof AbstractArrow arrow) {
            returnEntity(arrow, state, crossing, () -> settleArrow(arrow));
            return;
        }
        if (projectile instanceof ThrownExpBottle bottle) {
            breakExperienceBottleOutside(bottle, crossing.outsideLocation());
            return;
        }

        // Snowballs, eggs, pearls, ordinary/dragon/wither fireballs, wind
        // charges, potion projectiles, firework rockets, llama spit, shulker
        // bullets, and fishing bobbers all dissipate without their hit effect.
        projectile.remove();
    }

    private void settleArrow(AbstractArrow arrow) {
        Vector velocity = arrow.getVelocity();
        velocity.setX(0.0D).setZ(0.0D);
        if (velocity.getY() > 0.0D) {
            velocity.setY(0.0D);
        }
        arrow.setVelocity(velocity);

        if (arrow instanceof Trident trident && trident.getLoyaltyLevel() > 0) {
            trident.setHasDealtDamage(true);
        }
    }

    private void breakExperienceBottleOutside(ThrownExpBottle bottle, Location outside) {
        BoundaryContextStore.BoundaryContext context = protection.contextOf(bottle);
        bottle.remove();
        plugin.getServer().getRegionScheduler().execute(plugin, outside, () -> {
            if (outside.getWorld() == null) {
                return;
            }
            outside.getWorld().playEffect(outside, Effect.POTION_BREAK, 0);
            outside.getWorld().spawn(outside, ExperienceOrb.class, orb -> {
                orb.setExperience(3
                        + ThreadLocalRandom.current().nextInt(5)
                        + ThreadLocalRandom.current().nextInt(5));
                if (context != null) {
                    protection.applyContext(orb, context);
                }
            });
        });
    }

    private void returnEntity(
            Entity entity,
            TrackingState nullableState,
            BoundaryProtectionService.DeniedCrossing crossing,
            Runnable afterReturn
    ) {
        TrackingState state = nullableState;
        if (state == null) {
            state = new TrackingState(crossing.outsideLocation());
        }
        if (state.returningToBoundary) {
            return;
        }

        state.returningToBoundary = true;
        stopInwardVelocity(entity, crossing.entryFaces());
        // Paper 1.21.10+ retains passengers by default during teleportation.
        TeleportFlag[] flags = new TeleportFlag[]{
                TeleportFlag.Relative.VELOCITY_X,
                TeleportFlag.Relative.VELOCITY_Y,
                TeleportFlag.Relative.VELOCITY_Z
        };
        TrackingState finalState = state;
        try {
            entity.teleportAsync(crossing.outsideLocation(), flags).whenComplete((success, failure) ->
                entity.getScheduler().execute(
                        plugin,
                        () -> finishBoundaryReturn(
                                entity,
                                finalState,
                                crossing,
                                afterReturn,
                                success,
                                failure
                        ),
                        () -> tracked.remove(entity.getUniqueId(), finalState),
                        1L
                )
            );
        } catch (RuntimeException failure) {
            // A synchronous rejection must not permanently leave tracking
            // locked in returningToBoundary with all future checks skipped.
            finishBoundaryReturn(entity, finalState, crossing, afterReturn, false, failure);
        }
    }

    private void finishBoundaryReturn(
            Entity entity,
            TrackingState state,
            BoundaryProtectionService.DeniedCrossing crossing,
            Runnable afterReturn,
            Boolean success,
            Throwable failure
    ) {
        if (failure != null) {
            plugin.getLogger().warning("无法将外界实体挡回领地边界（"
                    + entity.getType() + "）：" + failure.getMessage());
        } else if (Boolean.TRUE.equals(success)) {
            stopInwardVelocity(entity, crossing.entryFaces());
            if (afterReturn != null) {
                afterReturn.run();
            }
            state.previousLocation = entity.getLocation();
        }
        // Retry containment after a rejected return even if the vehicle has
        // stopped moving. Never treat a rejected teleport as successful.
        state.forceContainmentCheck = !Boolean.TRUE.equals(success) || failure != null;
        state.returningToBoundary = false;
    }

    private void stopInwardVelocity(
            Entity entity,
            Set<BoundaryGeometry.BoundaryFace> entryFaces
    ) {
        Vector velocity = entity.getVelocity();
        boolean stopX = entryFaces.isEmpty()
                || entryFaces.contains(BoundaryGeometry.BoundaryFace.MIN_X)
                || entryFaces.contains(BoundaryGeometry.BoundaryFace.MAX_X);
        boolean stopZ = entryFaces.isEmpty()
                || entryFaces.contains(BoundaryGeometry.BoundaryFace.MIN_Z)
                || entryFaces.contains(BoundaryGeometry.BoundaryFace.MAX_Z);
        if (stopX) {
            velocity.setX(0.0D);
        }
        if (stopZ) {
            velocity.setZ(0.0D);
        }
        entity.setVelocity(velocity);
    }

    private Location hitLocation(ProjectileHitEvent event) {
        if (event.getHitEntity() != null) {
            return event.getHitEntity().getLocation();
        }
        if (event.getHitBlock() != null) {
            return event.getHitBlock().getLocation().add(0.5D, 0.5D, 0.5D);
        }
        return event.getEntity().getLocation();
    }

    private static final class TrackingState {
        private Location previousLocation;
        private boolean returningToBoundary;
        private boolean controlledByVehicle;
        private boolean forceContainmentCheck = true;
        private int stationaryTicks;

        private TrackingState(Location previousLocation) {
            this.previousLocation = previousLocation;
        }
    }
}
