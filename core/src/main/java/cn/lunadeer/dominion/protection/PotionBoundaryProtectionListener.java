package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.cache.CacheManager;
import cn.lunadeer.dominion.utils.BoundaryGeometry;
import cn.lunadeer.dominion.utils.scheduler.Scheduler;
import org.bukkit.Location;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.AreaEffectCloudApplyEvent;
import org.bukkit.event.entity.LingeringPotionSplashEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Keeps potion effects out of dominions that deny {@link Flags#POTION_BOUNDARY}.
 * <ul>
 *   <li>A splash potion whose centre lands on or inside such a dominion is deleted and every
 *   effect is cancelled.</li>
 *   <li>A splash potion landing outside still affects its surroundings, but entities inside a
 *   denying dominion receive no intensity.</li>
 *   <li>A lingering cloud whose whole footprint is inside protected claims is deleted.</li>
 *   <li>A lingering cloud that straddles the border or lands outside only affects the area
 *   outside: entities inside a protected claim are always removed from its affected list.</li>
 * </ul>
 * The upper border plane is treated as inside: the cache lookup is half-open, so boundary
 * landings are additionally probed with the inclusive {@link BoundaryGeometry} helpers.
 * <p>
 * A potion thrown from inside the same claim is "use inside" and is governed by the guest
 * {@code potion} switch instead. Splash potions are exempt immediately; a lingering potion
 * is remembered as an internal cloud so it is neither deleted nor filtered. Lingering clouds
 * that entered from outside follow the boundary rule and never take effect inside.
 */
public class PotionBoundaryProtectionListener implements Listener {

    /** Launch position per thrown splash potion, used to tell "used inside" from "entered". */
    private static final Map<UUID, Location> LAUNCH_ORIGINS = new ConcurrentHashMap<>();
    private static final int MAX_ORIGINS = 2048;
    /** Lingering clouds created by a potion used inside the same protecting claim. */
    private static final Set<UUID> INTERNAL_CLOUDS = ConcurrentHashMap.newKeySet();
    private static final int MAX_INTERNAL_CLOUDS = 2048;

    public PotionBoundaryProtectionListener(JavaPlugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent event) {
        if (!(event.getEntity() instanceof ThrownPotion potion)) {
            return;
        }
        if (LAUNCH_ORIGINS.size() > MAX_ORIGINS) {
            LAUNCH_ORIGINS.clear();
        }
        Location origin = potion.getShooter() instanceof Player player
                ? player.getLocation() : potion.getLocation();
        LAUNCH_ORIGINS.put(potion.getUniqueId(), origin);
    }

    /**
     * Launch position of a splash potion that has not splashed yet. The projectile barrier
     * uses it to tell "used inside" from "entered from outside" before relocating the splash.
     */
    static @Nullable Location launchOrigin(ThrownPotion potion) {
        return potion == null ? null : LAUNCH_ORIGINS.get(potion.getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPotionSplash(PotionSplashEvent event) {
        ThrownPotion potion = event.getEntity();
        Location center = potion.getLocation();
        Location origin = LAUNCH_ORIGINS.remove(potion.getUniqueId());
        DominionDTO landing = deniedDominion(center);
        if (landing != null) {
            if (origin != null && BoundaryGeometry.containsInclusive(landing.getCuboid(), origin)) {
                // Thrown from inside the same claim: this is "use inside", which the guest
                // potion switch already governs. The boundary switch does not interfere.
                return;
            }
            // Entered from outside, on the border line or inside: delete the projectile.
            event.setCancelled(true);
            for (LivingEntity affected : event.getAffectedEntities()) {
                event.setIntensity(affected, 0);
            }
            potion.remove();
            return;
        }
        // Landed outside: only the entities protected by a denying dominion lose the effect.
        for (LivingEntity affected : event.getAffectedEntities()) {
            if (deniedDominion(affected.getLocation()) != null) {
                event.setIntensity(affected, 0);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLingeringSplash(LingeringPotionSplashEvent event) {
        AreaEffectCloud cloud = event.getAreaEffectCloud();
        if (cloud == null) {
            return;
        }
        Location origin = LAUNCH_ORIGINS.remove(event.getEntity().getUniqueId());
        // The cloud is not fully registered while the event is being fired, so a teleport here
        // is silently ignored by the server. Relocate it on the cloud's own scheduler next
        // tick, when it is a normal entity.
        Scheduler.runEntityTask(() -> relocateCloud(cloud, origin), cloud);
    }

    /**
     * Deletes a lingering cloud only when its whole footprint is inside protected claims.
     * <p>
     * A potion thrown from inside the same claim is "use inside", like a splash potion; its
     * cloud is remembered and both deletion and per-entity filtering are skipped. A cloud that
     * straddles the border is kept: the part outside keeps working, and {@link #onCloudApply}
     * removes the entities inside. Deleting every cloud whose centre is inside used to wipe
     * the outside effect as well.
     */
    private static void relocateCloud(AreaEffectCloud cloud, @Nullable Location origin) {
        if (cloud == null) {
            return;
        }
        if (!cloud.isValid()) {
            INTERNAL_CLOUDS.remove(cloud.getUniqueId());
            return;
        }
        if (isInternalUse(origin, cloud.getLocation())) {
            if (INTERNAL_CLOUDS.size() >= MAX_INTERNAL_CLOUDS) {
                INTERNAL_CLOUDS.clear();
            }
            INTERNAL_CLOUDS.add(cloud.getUniqueId());
            UUID id = cloud.getUniqueId();
            Scheduler.runTaskLater(() -> INTERNAL_CLOUDS.remove(id),
                    Math.max(20L, cloud.getDuration() + 20L));
            return;
        }
        if (fullyInsideDeniedClaims(cloud)) {
            cloud.remove();
        }
    }

    /**
     * Returns whether the potion was thrown from inside the same claim it landed in. That is
     * ordinary internal use, governed by the guest {@code potion} switch, so the boundary
     * switch must not delete the cloud or filter its targets.
     */
    static boolean isInternalUse(@Nullable Location origin, @Nullable Location landing) {
        if (origin == null || landing == null) {
            return false;
        }
        DominionDTO landingDominion = deniedDominion(landing);
        return landingDominion != null
                && BoundaryGeometry.containsInclusive(landingDominion.getCuboid(), origin);
    }

    /** Returns whether the whole cloud radius stays inside protected claims. */
    static boolean fullyInsideDeniedClaims(AreaEffectCloud cloud) {
        Location center = cloud.getLocation();
        if (deniedDominion(center) == null) {
            return false;
        }
        double radius = Math.max(1.0, cloud.getRadius());
        for (int index = 0; index < 8; index++) {
            double angle = index * (Math.PI / 4.0);
            Location edge = center.clone().add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
            if (deniedDominion(edge) == null) {
                return false;
            }
        }
        return true;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCloudApply(AreaEffectCloudApplyEvent event) {
        AreaEffectCloud cloud = event.getEntity();
        if (!cloud.isValid()) {
            INTERNAL_CLOUDS.remove(cloud.getUniqueId());
            return;
        }
        // A cloud created by a potion used inside this claim must behave like a splash potion
        // used inside: it is not removed and its targets are not filtered.
        if (INTERNAL_CLOUDS.contains(cloud.getUniqueId())) {
            return;
        }
        List<LivingEntity> denied = new ArrayList<>();
        for (LivingEntity affected : event.getAffectedEntities()) {
            if (deniedDominion(affected.getLocation()) != null) {
                denied.add(affected);
            }
        }
        if (!denied.isEmpty()) {
            event.getAffectedEntities().removeAll(denied);
        }
    }

    /**
     * Resolves the dominion that denies potion effects at this position.
     * <p>
     * The cache lookup uses half-open block bounds; a position exactly on the upper border
     * plane is not found. Probing the neighbouring cells with the inclusive geometry keeps
     * those landings inside the protection instead of leaking the effect.
     */
    static @Nullable DominionDTO deniedDominion(@Nullable Location location) {
        if (location == null || location.getWorld() == null) {
            return null;
        }
        DominionDTO dominion = CacheManager.instance.getDominion(location);
        if (dominion == null) {
            double probe = BoundaryGeometry.EPSILON * 2;
            double[][] offsets = {{-probe, 0}, {probe, 0}, {0, -probe}, {0, probe}};
            for (double[] offset : offsets) {
                DominionDTO candidate = CacheManager.instance.getDominion(
                        location.clone().add(offset[0], 0, offset[1]));
                if (candidate != null
                        && BoundaryGeometry.onOrInside(candidate.getCuboid(), location)) {
                    dominion = candidate;
                    break;
                }
            }
        }
        if (dominion == null || dominion.getWorld() == null) {
            return null;
        }
        if (!Flags.ITEM_BOUNDARY.getEnable()) {
            return null;
        }
        return BoundaryFlags.allows(dominion, Flags.ITEM_BOUNDARY) ? null : dominion;
    }
}
