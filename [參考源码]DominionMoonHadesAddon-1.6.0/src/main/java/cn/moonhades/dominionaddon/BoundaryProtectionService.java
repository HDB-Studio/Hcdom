package cn.moonhades.dominionaddon;

import cn.lunadeer.dominion.api.DominionAPI;
import cn.lunadeer.dominion.api.dtos.CuboidDTO;
import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.events.dominion.DominionCreateEvent;
import cn.lunadeer.dominion.events.dominion.DominionDeleteEvent;
import cn.lunadeer.dominion.events.dominion.modify.DominionReSizeEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;

/** Shared boundary decisions for movement and category-owned follow-up effects. */
final class BoundaryProtectionService implements Listener {

    private static final long INDEX_REFRESH_PERIOD_TICKS = 20L;
    private static final long WIND_IMPULSE_LIFETIME_TICKS = 20L;

    private final JavaPlugin plugin;
    private final DominionAPI api;
    private final BoundaryContextStore contexts;
    private final Queue<RecentImpulse> recentWindImpulses = new ConcurrentLinkedQueue<>();
    private volatile Map<UUID, List<IndexedDominion>> dominionsByWorld = Map.of();

    BoundaryProtectionService(JavaPlugin plugin, DominionAPI api) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.api = Objects.requireNonNull(api, "api");
        contexts = new BoundaryContextStore(plugin, api);
    }

    void start() {
        refreshIndex();
        plugin.getServer().getGlobalRegionScheduler().runAtFixedRate(
                plugin,
                task -> refreshIndex(),
                1L,
                INDEX_REFRESH_PERIOD_TICKS
        );
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void afterDominionCreated(DominionCreateEvent event) {
        event.afterCreated(ignored -> scheduleIndexRefresh());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void afterDominionResized(DominionReSizeEvent event) {
        event.afterModified(ignored -> scheduleIndexRefresh());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void afterDominionDeleted(DominionDeleteEvent event) {
        plugin.getServer().getGlobalRegionScheduler().runDelayed(
                plugin,
                task -> refreshIndex(),
                2L
        );
    }

    private void scheduleIndexRefresh() {
        plugin.getServer().getGlobalRegionScheduler().execute(plugin, this::refreshIndex);
    }

    BoundaryContextStore.BoundaryContext initialize(Entity entity) {
        BoundaryCategory category = BoundaryEntityCatalog.categoryOf(entity.getType());
        if (!category.isGuarded()) {
            return null;
        }

        Location origin = entity instanceof Projectile projectile
                ? BoundaryContextStore.initialProjectileOrigin(projectile)
                : entity.getLocation();
        return contexts.ensure(entity, category, origin);
    }

    BoundaryContextStore.BoundaryContext initialize(
            Entity entity,
            BoundaryCategory category,
            Location origin
    ) {
        return contexts.ensure(entity, category, origin);
    }

    BoundaryContextStore.BoundaryContext setOrigin(
            Entity entity,
            BoundaryCategory category,
            Location origin
    ) {
        return contexts.setOrigin(entity, category, origin);
    }

    BoundaryContextStore.BoundaryContext inherit(Entity source, Entity result) {
        return contexts.inherit(source, result);
    }

    void applyContext(Entity entity, BoundaryContextStore.BoundaryContext context) {
        contexts.apply(entity, context);
    }

    /**
     * Cross-region-safe read used by effect listeners. It never lazily reads
     * PDC, a location, or a projectile owner from the source entity.
     */
    BoundaryContextStore.BoundaryContext snapshotContext(Entity entity) {
        return contexts.snapshot(entity);
    }

    long snapshotGeneration(Entity entity) {
        return contexts.snapshotGeneration(entity);
    }

    BoundaryContextStore.BoundaryContext contextOf(Entity entity) {
        return snapshotContext(entity);
    }

    BoundaryContextStore.BoundaryContext storedContext(Entity entity) {
        return contexts.read(entity);
    }

    BoundaryContextStore.BoundaryContext markProjectileReflection(
            Projectile projectile,
            Location reflectionPoint
    ) {
        return contexts.markProjectileReflection(projectile, reflectionPoint);
    }

    void forget(Entity entity) {
        contexts.forget(entity);
    }

    void forget(UUID entityId) {
        contexts.forget(entityId);
    }

    void forgetIfSnapshotGeneration(UUID entityId, long expectedGeneration) {
        contexts.forgetIfGeneration(entityId, expectedGeneration);
    }

    /** Attached boost rockets are part of player movement and are never gated. */
    boolean isExplicitlyExempt(Entity entity) {
        return entity instanceof Firework firework && firework.getAttachedTo() != null;
    }

    boolean isEffectDenied(Entity source, Location targetLocation) {
        if (isExplicitlyExempt(source)) {
            return false;
        }
        BoundaryContextStore.BoundaryContext context = contextOf(source);
        if (context == null || targetLocation.getWorld() == null) {
            return false;
        }
        DominionDTO target = api.getDominion(targetLocation);
        return isDenied(context, target);
    }

    boolean isEffectDenied(
            BoundaryContextStore.BoundaryContext context,
            Location targetLocation
    ) {
        if (context == null || targetLocation.getWorld() == null) {
            return false;
        }
        return isDenied(context, api.getDominion(targetLocation));
    }

    /** Records a short-lived wind-charge impulse for non-living passengers. */
    void rememberImpulse(
            BoundaryContextStore.BoundaryContext context,
            Location center,
            double effectRadius
    ) {
        if (context == null
                || center.getWorld() == null
                || !Double.isFinite(effectRadius)
                || effectRadius <= 0.0D) {
            return;
        }
        long currentTick = Bukkit.getCurrentTick();
        recentWindImpulses.add(new RecentImpulse(
                currentTick + WIND_IMPULSE_LIFETIME_TICKS,
                center.getWorld().getUID(),
                center.getX(),
                center.getY(),
                center.getZ(),
                effectRadius * effectRadius,
                context
        ));
        removeExpiredImpulses(currentTick);
    }

    /**
     * Returns the causal wind-charge context only when the sampled entity was
     * inside the blast and its displacement points away from the blast centre.
     */
    BoundaryContextStore.BoundaryContext recentImpulseContext(
            Location previous,
            Location current
    ) {
        if (previous.getWorld() == null
                || current.getWorld() == null
                || !previous.getWorld().getUID().equals(current.getWorld().getUID())) {
            return null;
        }
        long currentTick = Bukkit.getCurrentTick();
        removeExpiredImpulses(currentTick);
        UUID worldUid = previous.getWorld().getUID();
        double movementX = current.getX() - previous.getX();
        double movementY = current.getY() - previous.getY();
        double movementZ = current.getZ() - previous.getZ();

        RecentImpulse best = null;
        double bestDistanceSquared = Double.POSITIVE_INFINITY;
        for (RecentImpulse impulse : recentWindImpulses) {
            if (impulse.expiresAtTick() < currentTick
                    || !worldUid.equals(impulse.worldUid())) {
                continue;
            }
            double fromX = previous.getX() - impulse.x();
            double fromY = previous.getY() - impulse.y();
            double fromZ = previous.getZ() - impulse.z();
            double distanceSquared = fromX * fromX + fromY * fromY + fromZ * fromZ;
            if (distanceSquared > impulse.radiusSquared()) {
                continue;
            }
            double outwardDot = fromX * movementX
                    + fromY * movementY
                    + fromZ * movementZ;
            if (distanceSquared < 1.0E-8D) {
                outwardDot = movementX * movementX
                        + movementY * movementY
                        + movementZ * movementZ;
            }
            if (outwardDot <= 1.0E-8D || distanceSquared >= bestDistanceSquared) {
                continue;
            }
            best = impulse;
            bestDistanceSquared = distanceSquared;
        }
        return best == null ? null : best.context();
    }

    private void removeExpiredImpulses(long currentTick) {
        recentWindImpulses.removeIf(impulse -> impulse.expiresAtTick() < currentTick);
    }

    DeniedCrossing firstDeniedCrossing(Entity entity, Location previous, Location current) {
        BoundaryContextStore.BoundaryContext context = ownedContextOf(entity);
        return firstDeniedCrossing(entity, previous, current, context);
    }

    DeniedCrossing firstDeniedCrossing(
            Entity entity,
            Location previous,
            Location current,
            BoundaryContextStore.BoundaryContext context
    ) {
        if (isExplicitlyExempt(entity)
                || previous.getWorld() == null
                || current.getWorld() == null
                || context == null) {
            return null;
        }

        if (!previous.getWorld().getUID().equals(current.getWorld().getUID())) {
            DominionDTO destination = api.getDominion(current);
            if (!isDenied(context, destination)) {
                return null;
            }
            return new DeniedCrossing(
                    destination,
                    context.rootCategory(),
                    previous.clone(),
                    Set.of()
            );
        }

        BoundaryGeometry.XzPoint from = new BoundaryGeometry.XzPoint(
                previous.getX(), previous.getZ()
        );
        BoundaryGeometry.XzPoint to = new BoundaryGeometry.XzPoint(
                current.getX(), current.getZ()
        );
        BoundaryGeometry.Footprint footprint = footprintOf(entity);

        List<Candidate> candidates = new ArrayList<>();
        for (IndexedDominion indexed : dominionsByWorld.getOrDefault(
                current.getWorld().getUID(), List.of()
        )) {
            if (!sweptAreaMayOverlap(indexed.area(), from, to, footprint)) {
                continue;
            }
            var intersection = BoundaryGeometry.firstEntry(
                    indexed.area(),
                    from,
                    to,
                    footprint,
                    BoundaryGeometry.DEFAULT_OUTSIDE_EPSILON
            );
            if (intersection.isEmpty()) {
                continue;
            }
            DominionDTO liveDominion = api.getDominion(indexed.id());
            if (liveDominion == null) {
                continue;
            }
            candidates.add(new Candidate(
                    indexed,
                    liveDominion,
                    intersection.get()
            ));
        }

        candidates.sort(CANDIDATE_ORDER);
        for (Candidate candidate : candidates) {
            if (!isEffectiveEntry(candidate, previous, current)
                    || !isDenied(context, candidate.liveDominion())) {
                continue;
            }
            BoundaryGeometry.EntryIntersection hit = candidate.intersection();
            double y = previous.getY()
                    + (current.getY() - previous.getY()) * hit.segmentFraction();
            Location outside = new Location(
                    current.getWorld(),
                    hit.outsidePoint().x(),
                    y,
                    hit.outsidePoint().z(),
                    current.getYaw(),
                    current.getPitch()
            );
            return new DeniedCrossing(
                    candidate.liveDominion(),
                    context.rootCategory(),
                    outside,
                    hit.entryFaces()
            );
        }

        return deniedOverlap(current, context, footprint, previous);
    }

    /**
     * Resolves Dominion's actual deepest territory at the contacted face.
     * This prevents an overlapping parent from overriding its child merely
     * because both indexed cuboids intersect the same entity footprint.
     */
    private boolean isEffectiveEntry(
            Candidate candidate,
            Location previous,
            Location current
    ) {
        BoundaryGeometry.EntryIntersection hit = candidate.intersection();
        BoundaryGeometry.FullHeightBox area = candidate.indexed().area();
        double x = clampInside(hit.boundaryPoint().x(), area.minX(), area.maxX());
        double z = clampInside(hit.boundaryPoint().z(), area.minZ(), area.maxZ());
        if (hit.entryFaces().contains(BoundaryGeometry.BoundaryFace.MIN_X)) {
            x = Math.nextUp(area.minX());
        } else if (hit.entryFaces().contains(BoundaryGeometry.BoundaryFace.MAX_X)) {
            x = Math.nextDown(area.maxX());
        }
        if (hit.entryFaces().contains(BoundaryGeometry.BoundaryFace.MIN_Z)) {
            z = Math.nextUp(area.minZ());
        } else if (hit.entryFaces().contains(BoundaryGeometry.BoundaryFace.MAX_Z)) {
            z = Math.nextDown(area.maxZ());
        }
        double y = previous.getY()
                + (current.getY() - previous.getY()) * hit.segmentFraction();
        DominionDTO effective = api.getDominion(new Location(current.getWorld(), x, y, z));
        return effective != null
                && effective.getId().equals(candidate.liveDominion().getId())
                && Objects.equals(
                effective.getWorldUid(),
                candidate.liveDominion().getWorldUid()
        );
    }

    private static double clampInside(double value, double minimum, double maximum) {
        if (value <= minimum) {
            return Math.nextUp(minimum);
        }
        if (value >= maximum) {
            return Math.nextDown(maximum);
        }
        return value;
    }

    /**
     * Checks a stationary entity's complete horizontal footprint. This is
     * intentionally separate from movement sampling so callers can run it at
     * a much lower cadence while still reacting to flag changes and dismounts.
     */
    DeniedCrossing currentDeniedOverlap(Entity entity, Location current) {
        if (isExplicitlyExempt(entity) || current.getWorld() == null) {
            return null;
        }
        BoundaryContextStore.BoundaryContext context = ownedContextOf(entity);
        if (context == null) {
            return null;
        }
        return deniedOverlap(current, context, footprintOf(entity), current);
    }

    private DeniedCrossing deniedOverlap(
            Location current,
            BoundaryContextStore.BoundaryContext context,
            BoundaryGeometry.Footprint footprint,
            Location fallbackOutside
    ) {
        if (current.getWorld() == null) {
            return null;
        }

        BoundaryGeometry.XzPoint point = new BoundaryGeometry.XzPoint(
                current.getX(), current.getZ()
        );
        IndexedDominion bestIndexed = null;
        DominionDTO bestDominion = null;
        for (IndexedDominion indexed : dominionsByWorld.getOrDefault(
                current.getWorld().getUID(), List.of()
        )) {
            if (!indexed.area().expandedBy(footprint).containsInterior(point)) {
                continue;
            }
            DominionDTO liveDominion = api.getDominion(indexed.id());
            if (liveDominion == null) {
                continue;
            }
            if (bestIndexed == null
                    || indexed.horizontalArea() < bestIndexed.horizontalArea()) {
                bestIndexed = indexed;
                bestDominion = liveDominion;
            }
        }

        if (bestIndexed != null) {
            if (!isDenied(context, bestDominion)) {
                return null;
            }
            Ejection ejection = nearestOutside(bestIndexed.area(), footprint, current);
            return new DeniedCrossing(
                    bestDominion,
                    context.rootCategory(),
                    ejection.location(),
                    ejection.faces()
            );
        }

        // The periodic index can be at most one second stale after an unusual
        // external API mutation. Preserve the point-based live cache fallback.
        DominionDTO currentDominion = api.getDominion(current);
        if (!isDenied(context, currentDominion)) {
            return null;
        }
        IndexedDominion indexed = indexed(currentDominion);
        if (indexed == null) {
            return new DeniedCrossing(
                    currentDominion,
                    context.rootCategory(),
                    fallbackOutside.clone(),
                    Set.of()
            );
        }
        Ejection ejection = nearestOutside(indexed.area(), footprint, current);
        return new DeniedCrossing(
                currentDominion,
                context.rootCategory(),
                ejection.location(),
                ejection.faces()
        );
    }

    private BoundaryGeometry.Footprint footprintOf(Entity entity) {
        BoundingBox entityBox = entity.getBoundingBox();
        Location entityLocation = entity.getLocation();
        double halfWidth = Math.max(
                Math.abs(entityLocation.getX() - entityBox.getMinX()),
                Math.abs(entityBox.getMaxX() - entityLocation.getX())
        );
        double halfDepth = Math.max(
                Math.abs(entityLocation.getZ() - entityBox.getMinZ()),
                Math.abs(entityBox.getMaxZ() - entityLocation.getZ())
        );
        return new BoundaryGeometry.Footprint(halfWidth, halfDepth);
    }

    private boolean sweptAreaMayOverlap(
            BoundaryGeometry.FullHeightBox area,
            BoundaryGeometry.XzPoint from,
            BoundaryGeometry.XzPoint to,
            BoundaryGeometry.Footprint footprint
    ) {
        BoundaryGeometry.FullHeightBox expanded = area.expandedBy(footprint);
        double sweptMinX = Math.min(from.x(), to.x());
        double sweptMaxX = Math.max(from.x(), to.x());
        double sweptMinZ = Math.min(from.z(), to.z());
        double sweptMaxZ = Math.max(from.z(), to.z());
        return sweptMaxX > expanded.minX()
                && sweptMinX < expanded.maxX()
                && sweptMaxZ > expanded.minZ()
                && sweptMinZ < expanded.maxZ();
    }

    private BoundaryContextStore.BoundaryContext ownedContextOf(Entity entity) {
        BoundaryContextStore.BoundaryContext context = contexts.snapshot(entity);
        if (entity instanceof Projectile projectile) {
            context = contexts.refreshProjectileOwner(projectile);
        }
        if (context != null) {
            return context;
        }
        return initialize(entity);
    }

    private boolean isDenied(
            BoundaryContextStore.BoundaryContext context,
            DominionDTO targetDominion
    ) {
        if (targetDominion == null || contexts.isSameOrigin(context, targetDominion)) {
            return false;
        }
        // DominionDTO uses getOrDefault(false), which is safe during the brief
        // asynchronous applyChanges window after a newly registered flag.
        return !targetDominion.getEnvFlagValue(flagFor(context.rootCategory()));
    }

    private EnvFlag flagFor(BoundaryCategory category) {
        return switch (category) {
            case BLOCK_AND_TNT -> Flags.GRAVITY_BLOCK;
            case VEHICLE -> AddonFlags.OUTSIDE_VEHICLE_ENTRY;
            case DROPPED_ENTITY -> AddonFlags.OUTSIDE_DROPPED_ENTITY_ENTRY;
            case PROJECTILE -> AddonFlags.OUTSIDE_PROJECTILE_ENTRY;
            case EFFECT_ENTITY -> AddonFlags.OUTSIDE_EFFECT_ENTITY_ENTRY;
            case SPECIAL_ENTITY -> AddonFlags.OUTSIDE_SPECIAL_ENTITY_ENTRY;
            case EXEMPT, UNSUPPORTED -> throw new IllegalArgumentException(
                    "该分类没有边界权限：" + category
            );
        };
    }

    private IndexedDominion indexed(DominionDTO dominion) {
        if (dominion == null || dominion.getWorldUid() == null) {
            return null;
        }
        return dominionsByWorld.getOrDefault(dominion.getWorldUid(), List.of())
                .stream()
                .filter(value -> value.id().equals(dominion.getId()))
                .findFirst()
                .orElseGet(() -> index(dominion));
    }

    private void refreshIndex() {
        Map<UUID, List<IndexedDominion>> mutable = new HashMap<>();
        for (DominionDTO dominion : api.getAllDominions()) {
            IndexedDominion indexed = index(dominion);
            if (indexed == null) {
                continue;
            }
            mutable.computeIfAbsent(indexed.worldUid(), ignored -> new ArrayList<>())
                    .add(indexed);
        }

        Map<UUID, List<IndexedDominion>> immutable = new HashMap<>();
        mutable.forEach((worldUid, values) -> immutable.put(worldUid, List.copyOf(values)));
        dominionsByWorld = Map.copyOf(immutable);
    }

    private IndexedDominion index(DominionDTO dominion) {
        if (dominion == null || dominion.getWorldUid() == null) {
            return null;
        }
        CuboidDTO cuboid = dominion.getCuboid();
        if (cuboid == null || cuboid.x1() >= cuboid.x2() || cuboid.z1() >= cuboid.z2()) {
            return null;
        }
        BoundaryGeometry.FullHeightBox area = new BoundaryGeometry.FullHeightBox(
                cuboid.x1(), cuboid.x2(), cuboid.z1(), cuboid.z2()
        );
        return new IndexedDominion(
                dominion.getId(),
                dominion.getWorldUid(),
                area,
                areaSize(area)
        );
    }

    private Ejection nearestOutside(
            BoundaryGeometry.FullHeightBox protectedArea,
            BoundaryGeometry.Footprint footprint,
            Location current
    ) {
        BoundaryGeometry.FullHeightBox expanded = protectedArea.expandedBy(footprint);
        double toMinX = Math.abs(current.getX() - expanded.minX());
        double toMaxX = Math.abs(expanded.maxX() - current.getX());
        double toMinZ = Math.abs(current.getZ() - expanded.minZ());
        double toMaxZ = Math.abs(expanded.maxZ() - current.getZ());
        double closest = Math.min(Math.min(toMinX, toMaxX), Math.min(toMinZ, toMaxZ));

        Location outside = current.clone();
        Set<BoundaryGeometry.BoundaryFace> faces;
        if (closest == toMinX) {
            outside.setX(Math.nextDown(expanded.minX()));
            faces = Set.of(BoundaryGeometry.BoundaryFace.MIN_X);
        } else if (closest == toMaxX) {
            outside.setX(Math.nextUp(expanded.maxX()));
            faces = Set.of(BoundaryGeometry.BoundaryFace.MAX_X);
        } else if (closest == toMinZ) {
            outside.setZ(Math.nextDown(expanded.minZ()));
            faces = Set.of(BoundaryGeometry.BoundaryFace.MIN_Z);
        } else {
            outside.setZ(Math.nextUp(expanded.maxZ()));
            faces = Set.of(BoundaryGeometry.BoundaryFace.MAX_Z);
        }
        return new Ejection(outside, faces);
    }

    private static double areaSize(BoundaryGeometry.FullHeightBox area) {
        return (area.maxX() - area.minX()) * (area.maxZ() - area.minZ());
    }

    record DeniedCrossing(
            DominionDTO targetDominion,
            BoundaryCategory rootCategory,
            Location outsideLocation,
            Set<BoundaryGeometry.BoundaryFace> entryFaces
    ) {
        DeniedCrossing {
            Objects.requireNonNull(targetDominion, "targetDominion");
            Objects.requireNonNull(rootCategory, "rootCategory");
            Objects.requireNonNull(outsideLocation, "outsideLocation");
            entryFaces = Set.copyOf(entryFaces);
        }
    }

    private record IndexedDominion(
            Integer id,
            UUID worldUid,
            BoundaryGeometry.FullHeightBox area,
            double horizontalArea
    ) {
    }

    private record Candidate(
            IndexedDominion indexed,
            DominionDTO liveDominion,
            BoundaryGeometry.EntryIntersection intersection
    ) {
    }

    private record Ejection(
            Location location,
            Set<BoundaryGeometry.BoundaryFace> faces
    ) {
    }

    private record RecentImpulse(
            long expiresAtTick,
            UUID worldUid,
            double x,
            double y,
            double z,
            double radiusSquared,
            BoundaryContextStore.BoundaryContext context
    ) {
    }

    private static final Comparator<Candidate> CANDIDATE_ORDER = Comparator
            .comparingDouble((Candidate value) -> value.intersection().segmentFraction())
            .thenComparingDouble(value -> value.indexed().horizontalArea());
}
