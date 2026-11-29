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
 * A splash potion thrown from inside the same claim is "use inside" and is governed by the
 * guest {@code potion} switch instead. Lingering clouds always follow the boundary rule:
 * with the switch enabled, inside a protected claim they never take effect.
 */
public class PotionBoundaryProtectionListener implements Listener {

    /** Launch position per thrown splash potion, used to tell "used inside" from "entered". */
    private static final Map<UUID, Location> LAUNCH_ORIGINS = new ConcurrentHashMap<>();
    private static final int MAX_ORIGINS = 2048;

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
        LAUNCH_ORIGINS.remove(event.getEntity().getUniqueId());
        // The cloud is not fully registered while the event is being fired, so a teleport here
        // is silently ignored by the server. Relocate it on the cloud's own scheduler next
        // tick, when it is a normal entity.
        Scheduler.runEntityTask(() -> relocateCloud(cloud), cloud);
    }

    /**
     * Deletes a lingering cloud only when its whole footprint is inside protected claims.
     * <p>
     * A cloud that straddles the border is kept: the part outside keeps working, and
     * {@link #onCloudApply} removes the entities inside. Deleting every cloud whose centre
     * is inside used to wipe the outside effect as well.
     */
    private static void relocateCloud(AreaEffectCloud cloud) {
        if (cloud == null || !cloud.isValid()) {
            return;
        }
        if (fullyInsideDeniedClaims(cloud)) {
            cloud.remove();
        }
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
        if (!Flags.POTION_BOUNDARY.getEnable()) {
            return null;
        }
        return dominion.getEnvFlagValue(Flags.POTION_BOUNDARY) ? null : dominion;
    }
}
