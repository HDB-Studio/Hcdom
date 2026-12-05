package cn.moonhades.dominionaddon;

import cn.lunadeer.dominion.api.DominionAPI;
import cn.lunadeer.dominion.api.dtos.DominionDTO;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Projectile;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.projectiles.BlockProjectileSource;
import org.bukkit.projectiles.ProjectileSource;

import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Persists the causal boundary origin on the entity itself.
 *
 * <p>The origin is deliberately not changed merely because an entity was
 * allowed through another dominion. This lets a projectile leave and re-enter
 * its source dominion without being mistaken for an external projectile. A
 * genuine projectile owner change (for example a reflected fireball) resets
 * the origin at the reflection position.</p>
 */
final class BoundaryContextStore {

    private static final int WILDERNESS_ID = Integer.MIN_VALUE;
    private static final long PENDING_REFLECTION_LIFETIME_NANOS =
            TimeUnit.SECONDS.toNanos(2L);

    private final DominionAPI api;
    private final NamespacedKey originWorldKey;
    private final NamespacedKey originDominionKey;
    private final NamespacedKey rootCategoryKey;
    private final NamespacedKey projectileOwnerKey;
    private final ConcurrentHashMap<UUID, ContextSnapshot> snapshots =
            new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, PendingReflection> pendingReflections =
            new ConcurrentHashMap<>();
    private final AtomicLong snapshotGeneration = new AtomicLong();

    BoundaryContextStore(JavaPlugin plugin, DominionAPI api) {
        this.api = Objects.requireNonNull(api, "api");
        Objects.requireNonNull(plugin, "plugin");
        originWorldKey = new NamespacedKey(plugin, "boundary_origin_world");
        originDominionKey = new NamespacedKey(plugin, "boundary_origin_dominion");
        rootCategoryKey = new NamespacedKey(plugin, "boundary_root_category");
        projectileOwnerKey = new NamespacedKey(plugin, "boundary_projectile_owner");
    }

    BoundaryContext ensure(Entity entity, BoundaryCategory fallbackCategory, Location origin) {
        BoundaryContext existing = read(entity);
        if (existing != null) {
            ensureProjectileOwnerToken(entity);
            return existing;
        }
        return setOrigin(entity, fallbackCategory, origin);
    }

    BoundaryContext setOrigin(Entity entity, BoundaryCategory category, Location origin) {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(origin, "origin");
        if (origin.getWorld() == null) {
            throw new IllegalArgumentException("边界来源位置没有世界");
        }

        DominionDTO originDominion = api.getDominion(origin);
        BoundaryContext context = new BoundaryContext(
                origin.getWorld().getUID(),
                originDominion == null ? null : originDominion.getId(),
                category
        );
        write(entity, context);
        synchronizeProjectileOwnerToken(entity);
        pendingReflections.remove(entity.getUniqueId());
        return context;
    }

    BoundaryContext inherit(Entity source, Entity result) {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(result, "result");
        BoundaryContext sourceContext = snapshot(source);
        if (sourceContext == null) {
            return null;
        }
        write(result, sourceContext);
        ensureProjectileOwnerToken(result);
        return sourceContext;
    }

    void apply(Entity entity, BoundaryContext context) {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(context, "context");
        write(entity, context);
        ensureProjectileOwnerToken(entity);
    }

    BoundaryContext read(Entity entity) {
        Objects.requireNonNull(entity, "entity");
        PersistentDataContainer data = entity.getPersistentDataContainer();
        String worldText = data.get(originWorldKey, PersistentDataType.STRING);
        Integer dominionId = data.get(originDominionKey, PersistentDataType.INTEGER);
        String categoryText = data.get(rootCategoryKey, PersistentDataType.STRING);
        if (worldText == null || dominionId == null || categoryText == null) {
            return null;
        }

        try {
            BoundaryCategory category = BoundaryCategory.valueOf(categoryText);
            if (!category.isGuarded()) {
                return null;
            }
            BoundaryContext context = new BoundaryContext(
                    UUID.fromString(worldText),
                    dominionId == WILDERNESS_ID ? null : dominionId,
                    category
            );
            storeSnapshot(entity.getUniqueId(), context);
            return context;
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    /**
     * Returns the immutable context mirror without touching Bukkit entity
     * state. This is the only accessor suitable for an effect event that may
     * execute on a different Folia region from its causal source entity.
     */
    BoundaryContext snapshot(Entity entity) {
        Objects.requireNonNull(entity, "entity");
        ContextSnapshot snapshot = snapshots.get(entity.getUniqueId());
        return snapshot == null ? null : snapshot.context();
    }

    long snapshotGeneration(Entity entity) {
        Objects.requireNonNull(entity, "entity");
        ContextSnapshot snapshot = snapshots.get(entity.getUniqueId());
        return snapshot == null ? -1L : snapshot.generation();
    }

    void forget(Entity entity) {
        Objects.requireNonNull(entity, "entity");
        forget(entity.getUniqueId());
    }

    void forget(UUID entityId) {
        Objects.requireNonNull(entityId, "entityId");
        snapshots.remove(entityId);
        pendingReflections.remove(entityId);
    }

    void forgetIfGeneration(UUID entityId, long expectedGeneration) {
        Objects.requireNonNull(entityId, "entityId");
        ContextSnapshot snapshot = snapshots.get(entityId);
        if (snapshot != null
                && snapshot.generation() == expectedGeneration
                && snapshots.remove(entityId, snapshot)) {
            pendingReflections.remove(entityId);
        }
    }

    /**
     * Resets the origin at the physical reflection point immediately, even if
     * the same player reflects the projectile twice. The point is also kept
     * briefly because some implementations expose a changed owner only after
     * the damage event.
     */
    BoundaryContext markProjectileReflection(Projectile projectile, Location reflectionPoint) {
        Objects.requireNonNull(projectile, "projectile");
        Objects.requireNonNull(reflectionPoint, "reflectionPoint");

        PersistentDataContainer data = projectile.getPersistentDataContainer();
        String storedOwner = data.get(projectileOwnerKey, PersistentDataType.STRING);
        String currentOwner = projectileOwnerToken(projectile, storedOwner);
        BoundaryContext updated = resetReflectedOrigin(
                projectile,
                currentOwner,
                reflectionPoint
        );
        pendingReflections.put(
                projectile.getUniqueId(),
                PendingReflection.capture(reflectionPoint)
        );
        return updated;
    }

    /**
     * Detects a reflected/re-owned projectile without reading a remote
     * shooter's location. The reflection point is the projectile's current,
     * entity-thread-safe location.
     */
    BoundaryContext refreshProjectileOwner(Projectile projectile) {
        Objects.requireNonNull(projectile, "projectile");
        PersistentDataContainer data = projectile.getPersistentDataContainer();
        String storedOwner = data.get(projectileOwnerKey, PersistentDataType.STRING);
        String currentOwner = projectileOwnerToken(projectile, storedOwner);
        if (storedOwner == null) {
            data.set(projectileOwnerKey, PersistentDataType.STRING, currentOwner);
            return snapshot(projectile);
        }
        if (storedOwner.equals(currentOwner)) {
            PendingReflection pending = pendingReflections.get(projectile.getUniqueId());
            if (pending != null && pending.isExpired()) {
                pendingReflections.remove(projectile.getUniqueId(), pending);
            }
            return snapshot(projectile);
        }

        PendingReflection pending = pendingReflections.remove(projectile.getUniqueId());
        Location reflectionPoint = pending == null || pending.isExpired()
                ? projectile.getLocation()
                : pending.location();
        return resetReflectedOrigin(projectile, currentOwner, reflectionPoint);
    }

    boolean isSameOrigin(BoundaryContext context, DominionDTO targetDominion) {
        if (context == null || targetDominion == null || targetDominion.getWorldUid() == null) {
            return false;
        }
        return context.originDominionId() != null
                && context.originWorldUid().equals(targetDominion.getWorldUid())
                && context.originDominionId().equals(targetDominion.getId());
    }

    /** Uses a same-region source and safely falls back to the physical spawn. */
    static Location initialProjectileOrigin(Projectile projectile) {
        ProjectileSource shooter = projectile.getShooter();
        if (shooter instanceof Entity shooterEntity
                && Bukkit.isOwnedByCurrentRegion(shooterEntity)) {
            return shooterEntity.getLocation();
        }
        if (shooter instanceof BlockProjectileSource blockSource) {
            var sourceBlock = blockSource.getBlock();
            if (Bukkit.isOwnedByCurrentRegion(sourceBlock)) {
                return sourceBlock.getLocation().add(0.5D, 0.5D, 0.5D);
            }
        }
        return projectile.getLocation();
    }

    private void write(Entity entity, BoundaryContext context) {
        PersistentDataContainer data = entity.getPersistentDataContainer();
        data.set(originWorldKey, PersistentDataType.STRING, context.originWorldUid().toString());
        data.set(
                originDominionKey,
                PersistentDataType.INTEGER,
                context.originDominionId() == null ? WILDERNESS_ID : context.originDominionId()
        );
        data.set(rootCategoryKey, PersistentDataType.STRING, context.rootCategory().name());
        storeSnapshot(entity.getUniqueId(), context);
    }

    private void storeSnapshot(UUID entityId, BoundaryContext context) {
        snapshots.put(
                entityId,
                new ContextSnapshot(context, snapshotGeneration.incrementAndGet())
        );
    }

    private void ensureProjectileOwnerToken(Entity entity) {
        if (!(entity instanceof Projectile projectile)) {
            return;
        }
        PersistentDataContainer data = projectile.getPersistentDataContainer();
        if (!data.has(projectileOwnerKey, PersistentDataType.STRING)) {
            data.set(
                    projectileOwnerKey,
                    PersistentDataType.STRING,
                    projectileOwnerToken(projectile, null)
            );
        }
    }

    private void synchronizeProjectileOwnerToken(Entity entity) {
        if (!(entity instanceof Projectile projectile)) {
            return;
        }
        projectile.getPersistentDataContainer().set(
                projectileOwnerKey,
                PersistentDataType.STRING,
                projectileOwnerToken(
                        projectile,
                        projectile.getPersistentDataContainer().get(
                                projectileOwnerKey,
                                PersistentDataType.STRING
                        )
                )
        );
    }

    private BoundaryContext resetReflectedOrigin(
            Projectile projectile,
            String currentOwner,
            Location reflectionPoint
    ) {
        BoundaryContext previous = snapshot(projectile);
        BoundaryCategory category = previous == null
                ? BoundaryCategory.PROJECTILE
                : previous.rootCategory();
        BoundaryContext updated = setOrigin(projectile, category, reflectionPoint);
        projectile.getPersistentDataContainer().set(
                projectileOwnerKey,
                PersistentDataType.STRING,
                currentOwner
        );
        return updated;
    }

    private String projectileOwnerToken(Projectile projectile, String storedOwner) {
        UUID ownerUid = projectile.getOwnerUniqueId();
        if (ownerUid != null) {
            return "entity:" + ownerUid;
        }

        // A dispenser can be many regions behind a long-lived projectile.
        // Its immutable creation token is sufficient until an entity becomes
        // the new owner, and avoids touching the remote source block per tick.
        if (storedOwner != null && storedOwner.startsWith("block:")) {
            return storedOwner;
        }

        ProjectileSource shooter = projectile.getShooter();
        if (shooter instanceof BlockProjectileSource blockSource) {
            var sourceBlock = blockSource.getBlock();
            if (!Bukkit.isOwnedByCurrentRegion(sourceBlock)) {
                return "block:unknown";
            }
            Location location = sourceBlock.getLocation();
            return "block:" + location.getWorld().getUID()
                    + ':' + location.getBlockX()
                    + ':' + location.getBlockY()
                    + ':' + location.getBlockZ();
        }
        return "none";
    }

    record BoundaryContext(
            UUID originWorldUid,
            Integer originDominionId,
            BoundaryCategory rootCategory
    ) {
        BoundaryContext {
            Objects.requireNonNull(originWorldUid, "originWorldUid");
            Objects.requireNonNull(rootCategory, "rootCategory");
            if (!rootCategory.isGuarded()) {
                throw new IllegalArgumentException("来源分类必须受边界保护：" + rootCategory);
            }
        }
    }

    private record PendingReflection(
            Location location,
            long expiresAtNanos
    ) {
        private static PendingReflection capture(Location location) {
            return new PendingReflection(
                    location.clone(),
                    System.nanoTime() + PENDING_REFLECTION_LIFETIME_NANOS
            );
        }

        private boolean isExpired() {
            return expiresAtNanos < System.nanoTime();
        }
    }

    private record ContextSnapshot(
            BoundaryContext context,
            long generation
    ) {
    }
}
