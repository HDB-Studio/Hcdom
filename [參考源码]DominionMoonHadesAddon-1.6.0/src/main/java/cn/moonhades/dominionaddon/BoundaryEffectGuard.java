package cn.moonhades.dominionaddon;

import com.destroystokyo.paper.event.entity.ExperienceOrbMergeEvent;
import com.destroystokyo.paper.event.player.PlayerPickupExperienceEvent;
import io.papermc.paper.event.entity.EntityPushedByEntityAttackEvent;
import io.papermc.paper.event.entity.WaterBottleSplashEvent;
import org.bukkit.Location;
import org.bukkit.damage.DamageSource;
import org.bukkit.entity.AbstractWindCharge;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.DragonFireball;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.LightningStrike;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.ThrownExpBottle;
import org.bukkit.entity.Trident;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.entity.AreaEffectCloudApplyEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityCombustByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.entity.ExpBottleEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.entity.ItemMergeEvent;
import org.bukkit.event.entity.LingeringPotionSplashEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.player.PlayerAttemptPickupItemEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerPickupArrowEvent;
import org.bukkit.event.vehicle.VehicleDamageEvent;
import org.bukkit.event.weather.LightningStrikeEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Clips every category-owned consequence at each affected location. Native
 * Dominion permissions continue to run after this master boundary gate allows
 * the source through.
 */
final class BoundaryEffectGuard implements Listener {

    private static final long LIGHTNING_CONTEXT_LIFETIME_NANOS = TimeUnit.SECONDS.toNanos(1L);
    private static final double LIGHTNING_EFFECT_RADIUS_SQUARED = 16.0D * 16.0D;
    private static final long LINEAGE_LIFETIME_NANOS = TimeUnit.SECONDS.toNanos(2L);
    private static final double CLOUD_LINEAGE_RADIUS_SQUARED = 4.0D * 4.0D;
    private static final double BOTTLE_LINEAGE_RADIUS_SQUARED = 3.0D * 3.0D;
    private static final double TRIDENT_LINEAGE_RADIUS_SQUARED = 4.0D * 4.0D;

    private final BoundaryProtectionService protection;
    private final JavaPlugin plugin;
    private final Queue<RecentLightning> recentLightning = new ConcurrentLinkedQueue<>();
    private final Queue<RecentLineage> recentLineage = new ConcurrentLinkedQueue<>();

    BoundaryEffectGuard(BoundaryProtectionService protection) {
        this.protection = protection;
        plugin = JavaPlugin.getProvidingPlugin(BoundaryEffectGuard.class);
    }

    /**
     * Apply short-lived impact lineage before the entity guard's HIGHEST
     * listener classifies a newly-created cloud or bottle orb on its own.
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void applySpawnedEffectContext(EntitySpawnEvent event) {
        Entity spawned = event.getEntity();
        if (snapshot(spawned) != null) {
            return;
        }
        RecentLineage lineage = null;
        if (spawned instanceof AreaEffectCloud) {
            lineage = claimNearestLineage(
                    spawned.getLocation(),
                    LineageKind.DRAGON_CLOUD,
                    CLOUD_LINEAGE_RADIUS_SQUARED,
                    1
            );
        } else if (spawned instanceof ExperienceOrb orb
                && orb.getSpawnReason() == ExperienceOrb.SpawnReason.EXP_BOTTLE) {
            lineage = claimNearestLineage(
                    spawned.getLocation(),
                    LineageKind.EXPERIENCE_BOTTLE,
                    BOTTLE_LINEAGE_RADIUS_SQUARED,
                    experienceUnits(orb)
            );
        }
        if (lineage != null) {
            protection.applyContext(spawned, lineage.context());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void rememberProjectileImpact(ProjectileHitEvent event) {
        Entity projectile = event.getEntity();
        if (projectile instanceof DragonFireball fireball) {
            rememberLineage(
                    fireball.getLocation(),
                    LineageKind.DRAGON_CLOUD,
                    snapshot(fireball),
                    1
            );
        } else if (projectile instanceof Trident trident) {
            rememberLineage(
                    trident.getLocation(),
                    LineageKind.TRIDENT_LIGHTNING,
                    snapshot(trident),
                    1
            );
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void rememberExperienceBottleImpact(ExpBottleEvent event) {
        int experience = event.getExperience();
        if (experience <= 0) {
            return;
        }
        ThrownExpBottle bottle = event.getEntity();
        rememberLineage(
                bottle.getLocation(),
                LineageKind.EXPERIENCE_BOTTLE,
                snapshot(bottle),
                experience
        );
    }

    /** A channelled trident strike remains a projectile consequence. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void initializeLightningContext(LightningStrikeEvent event) {
        LightningStrike lightning = event.getLightning();
        if (event.getCause() == LightningStrikeEvent.Cause.TRIDENT) {
            RecentLineage lineage = claimNearestLineage(
                    lightning.getLocation(),
                    LineageKind.TRIDENT_LIGHTNING,
                    TRIDENT_LINEAGE_RADIUS_SQUARED,
                    1
            );
            if (lineage != null) {
                protection.applyContext(lightning, lineage.context());
                return;
            }

            BoundaryContextStore.BoundaryContext causingContext =
                    snapshot(lightning.getCausingEntity());
            if (causingContext != null
                    && causingContext.rootCategory() == BoundaryCategory.PROJECTILE) {
                protection.applyContext(lightning, causingContext);
                return;
            }

            // Paper does not expose the original trident on every strike path.
            // Preserve the causal category and the strike's actual origin as
            // the bounded fallback instead of misclassifying it as weather.
            protection.setOrigin(
                    lightning,
                    BoundaryCategory.PROJECTILE,
                    lightning.getLocation()
            );
            return;
        }

        if (snapshot(lightning) == null) {
            protection.initialize(
                    lightning,
                    BoundaryCategory.EFFECT_ENTITY,
                    lightning.getLocation()
            );
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void rememberLightningContext(LightningStrikeEvent event) {
        LightningStrike lightning = event.getLightning();
        BoundaryContextStore.BoundaryContext context = snapshot(lightning);
        Location location = lightning.getLocation();
        if (context == null || location.getWorld() == null) {
            return;
        }

        long oldestAllowed = System.nanoTime() - LIGHTNING_CONTEXT_LIFETIME_NANOS;
        UUID lightningUid = lightning.getUniqueId();
        recentLightning.removeIf(recent ->
                recent.createdAtNanos() < oldestAllowed
                        || recent.lightningUid().equals(lightningUid)
        );
        recentLightning.add(new RecentLightning(
                System.nanoTime(),
                lightningUid,
                location.getWorld().getUID(),
                location.getX(),
                location.getY(),
                location.getZ(),
                context
        ));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityDamage(EntityDamageEvent event) {
        DamageSource damageSource = event.getDamageSource();
        Entity direct = damageSource.getDirectEntity();
        BoundaryContextStore.BoundaryContext context = snapshot(direct);
        if (context == null) {
            Entity causing = damageSource.getCausingEntity();
            if (causing != null && causing != direct) {
                context = snapshot(causing);
            }
        }
        if (isDenied(context, event.getEntity().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPotionEffect(EntityPotionEffectEvent event) {
        if (isDenied(snapshot(event.getSource()), event.getEntity().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityCombust(EntityCombustByEntityEvent event) {
        if (isDenied(snapshot(event.getCombuster()), event.getEntity().getLocation())) {
            event.setCancelled(true);
        }
    }

    /**
     * Paper exposes the responsible entity on this subtype, including
     * source-aware explosion pushes. Base knockback events have no causal
     * entity and are deliberately left untouched instead of guessing.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onGenericEntityKnockback(
            io.papermc.paper.event.entity.EntityKnockbackEvent event
    ) {
        if (!(event instanceof EntityPushedByEntityAttackEvent pushed)) {
            return;
        }
        if (isDenied(snapshot(pushed.getPushedBy()), pushed.getEntity().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakByEntityEvent event) {
        if (isDenied(snapshot(event.getRemover()), event.getEntity().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onVehicleDamage(VehicleDamageEvent event) {
        if (isDenied(snapshot(event.getAttacker()), event.getVehicle().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityInteract(EntityInteractEvent event) {
        if (isDenied(snapshot(event.getEntity()), event.getBlock().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockIgnite(BlockIgniteEvent event) {
        Entity source = event.getIgnitingEntity();
        BoundaryContextStore.BoundaryContext context = snapshot(source);
        if (source == null
                && event.getCause() == BlockIgniteEvent.IgniteCause.LIGHTNING) {
            context = nearestLightning(event.getBlock().getLocation());
        }
        if (isDenied(context, event.getBlock().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        if (isDenied(snapshot(event.getEntity()), event.getBlock().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityExplosion(EntityExplodeEvent event) {
        BoundaryContextStore.BoundaryContext context = snapshot(event.getEntity());
        if (context == null) {
            return;
        }
        event.blockList().removeIf(block -> isDenied(context, block.getLocation()));
    }

    /**
     * Paper has no public source-aware knockback event for every non-living
     * wind-charge target. Record the impulse without cancelling the blast so
     * the entity guard can attribute next-tick movement target by target.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void rememberWindChargeImpulse(ExplosionPrimeEvent event) {
        if (!(event.getEntity() instanceof AbstractWindCharge windCharge)) {
            return;
        }
        BoundaryContextStore.BoundaryContext context = snapshot(windCharge);
        if (context != null) {
            protection.rememberImpulse(
                    context,
                    windCharge.getLocation(),
                    event.getRadius() * 2.0D
            );
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onWaterBottleSplash(WaterBottleSplashEvent event) {
        BoundaryContextStore.BoundaryContext context = snapshot(event.getPotion());
        if (context == null) {
            return;
        }

        for (LivingEntity target : List.copyOf(event.getToDamage())) {
            if (isDenied(context, target.getLocation())) {
                event.doNotDamageAsWaterSensitive(target);
            }
        }
        event.getToRehydrate().removeIf(target -> isDenied(context, target.getLocation()));
        event.getToExtinguish().removeIf(target -> isDenied(context, target.getLocation()));
        // Fire, candle and campfire mutations are independently clipped by
        // EntityChangeBlockEvent, whose source is this potion entity.
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPotionSplash(PotionSplashEvent event) {
        BoundaryContextStore.BoundaryContext context = snapshot(event.getPotion());
        if (context == null) {
            return;
        }
        for (LivingEntity affected : event.getAffectedEntities()) {
            if (isDenied(context, affected.getLocation())) {
                event.setIntensity(affected, 0.0D);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLingeringPotionSplash(LingeringPotionSplashEvent event) {
        BoundaryContextStore.BoundaryContext context = snapshot(event.getEntity());
        if (context != null) {
            protection.applyContext(event.getAreaEffectCloud(), context);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onAreaEffectCloudApply(AreaEffectCloudApplyEvent event) {
        BoundaryContextStore.BoundaryContext context = snapshot(event.getEntity());
        if (context == null) {
            return;
        }
        event.getAffectedEntities().removeIf(affected ->
                isDenied(context, affected.getLocation())
        );
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLivingPickup(EntityPickupItemEvent event) {
        if (isDenied(snapshot(event.getItem()), event.getEntity().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryPickup(InventoryPickupItemEvent event) {
        Inventory inventory = event.getInventory();
        Location target = inventory.getLocation();
        if (target != null && isDenied(snapshot(event.getItem()), target)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onItemMerge(ItemMergeEvent event) {
        if (isDenied(snapshot(event.getEntity()), event.getTarget().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onExperienceOrbMerge(ExperienceOrbMergeEvent event) {
        if (isDenied(
                snapshot(event.getMergeSource()),
                event.getMergeTarget().getLocation()
        )) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onExperiencePickup(PlayerPickupExperienceEvent event) {
        if (isDenied(
                snapshot(event.getExperienceOrb()),
                event.getPlayer().getLocation()
        )) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerPickupArrow(PlayerPickupArrowEvent event) {
        if (isDenied(snapshot(event.getArrow()), event.getPlayer().getLocation())) {
            event.setFlyAtPlayer(false);
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerAttemptPickupItem(PlayerAttemptPickupItemEvent event) {
        if (isDenied(snapshot(event.getItem()), event.getPlayer().getLocation())) {
            event.setFlyAtPlayer(false);
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFishingResult(PlayerFishEvent event) {
        FishHook hook = event.getHook();
        Location target = event.getCaught() == null
                ? hook.getLocation()
                : event.getCaught().getLocation();
        if (!isDenied(snapshot(hook), target)) {
            return;
        }
        event.setCancelled(true);
        hook.getScheduler().execute(plugin, hook::remove, () -> { }, 1L);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLightningTransform(EntityTransformEvent event) {
        if (event.getTransformReason() != EntityTransformEvent.TransformReason.LIGHTNING) {
            return;
        }
        BoundaryContextStore.BoundaryContext lightning =
                nearestLightning(event.getEntity().getLocation());
        if (isDenied(lightning, event.getEntity().getLocation())) {
            event.setCancelled(true);
        }
    }

    private BoundaryContextStore.BoundaryContext snapshot(Entity source) {
        if (source == null) {
            return null;
        }
        return protection.snapshotContext(source);
    }

    private boolean isDenied(
            BoundaryContextStore.BoundaryContext context,
            Location target
    ) {
        return context != null && protection.isEffectDenied(context, target);
    }

    private BoundaryContextStore.BoundaryContext nearestLightning(Location target) {
        removeExpiredLightning();
        if (target.getWorld() == null) {
            return null;
        }

        RecentLightning nearest = null;
        double nearestDistance = Double.POSITIVE_INFINITY;
        UUID worldUid = target.getWorld().getUID();
        for (RecentLightning lightning : recentLightning) {
            if (!worldUid.equals(lightning.worldUid())) {
                continue;
            }
            double dx = target.getX() - lightning.x();
            double dy = target.getY() - lightning.y();
            double dz = target.getZ() - lightning.z();
            double distance = dx * dx + dy * dy + dz * dz;
            if (distance <= LIGHTNING_EFFECT_RADIUS_SQUARED && distance < nearestDistance) {
                nearest = lightning;
                nearestDistance = distance;
            }
        }
        return nearest == null ? null : nearest.context();
    }

    private void removeExpiredLightning() {
        long oldestAllowed = System.nanoTime() - LIGHTNING_CONTEXT_LIFETIME_NANOS;
        recentLightning.removeIf(lightning -> lightning.createdAtNanos() < oldestAllowed);
    }

    private void rememberLineage(
            Location location,
            LineageKind kind,
            BoundaryContextStore.BoundaryContext context,
            int availableUnits
    ) {
        if (context == null || location.getWorld() == null || availableUnits <= 0) {
            return;
        }
        recentLineage.add(new RecentLineage(
                System.nanoTime(),
                location.getWorld().getUID(),
                location.getX(),
                location.getY(),
                location.getZ(),
                kind,
                context,
                new AtomicInteger(availableUnits)
        ));
        removeExpiredLineage();
    }

    private RecentLineage claimNearestLineage(
            Location target,
            LineageKind kind,
            double maximumDistanceSquared,
            int units
    ) {
        removeExpiredLineage();
        if (target.getWorld() == null || units <= 0) {
            return null;
        }

        UUID worldUid = target.getWorld().getUID();
        while (true) {
            RecentLineage nearest = null;
            double nearestDistance = Double.POSITIVE_INFINITY;
            for (RecentLineage lineage : recentLineage) {
                if (lineage.kind() != kind
                        || lineage.exhausted()
                        || !worldUid.equals(lineage.worldUid())) {
                    continue;
                }
                double dx = target.getX() - lineage.x();
                double dy = target.getY() - lineage.y();
                double dz = target.getZ() - lineage.z();
                double distance = dx * dx + dy * dy + dz * dz;
                if (distance <= maximumDistanceSquared && distance < nearestDistance) {
                    nearest = lineage;
                    nearestDistance = distance;
                }
            }

            if (nearest == null) {
                return null;
            }
            if (nearest.claim(units)) {
                if (nearest.exhausted()) {
                    recentLineage.remove(nearest);
                }
                return nearest;
            }
            recentLineage.remove(nearest);
        }
    }

    private void removeExpiredLineage() {
        long oldestAllowed = System.nanoTime() - LINEAGE_LIFETIME_NANOS;
        recentLineage.removeIf(lineage ->
                lineage.createdAtNanos() < oldestAllowed || lineage.exhausted()
        );
    }

    private int experienceUnits(ExperienceOrb orb) {
        long units = (long) Math.max(1, orb.getExperience()) * Math.max(1, orb.getCount());
        return (int) Math.min(Integer.MAX_VALUE, units);
    }

    private record RecentLightning(
            long createdAtNanos,
            UUID lightningUid,
            UUID worldUid,
            double x,
            double y,
            double z,
            BoundaryContextStore.BoundaryContext context
    ) {
    }

    private record RecentLineage(
            long createdAtNanos,
            UUID worldUid,
            double x,
            double y,
            double z,
            LineageKind kind,
            BoundaryContextStore.BoundaryContext context,
            AtomicInteger remainingUnits
    ) {
        private boolean claim(int requestedUnits) {
            int current;
            do {
                current = remainingUnits.get();
                if (current <= 0) {
                    return false;
                }
            } while (!remainingUnits.compareAndSet(
                    current,
                    Math.max(0, current - requestedUnits)
            ));
            return true;
        }

        private boolean exhausted() {
            return remainingUnits.get() <= 0;
        }
    }

    private enum LineageKind {
        DRAGON_CLOUD,
        EXPERIENCE_BOTTLE,
        TRIDENT_LIGHTNING
    }
}
