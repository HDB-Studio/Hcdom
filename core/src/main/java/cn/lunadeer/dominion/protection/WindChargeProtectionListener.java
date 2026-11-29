package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.misc.Others;
import cn.lunadeer.dominion.utils.XLogger;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

/**
 * Applies the wind-charge switches: launch, impact, explosion and mechanism interaction.
 * <p>
 * Wind charges are ordinary projectiles, so the stages use Bukkit's own events:
 * {@link ProjectileLaunchEvent} for throwing, {@link ProjectileHitEvent} for the impact and
 * {@link ExplosionPrimeEvent} for the burst. Buttons, doors, levers, bells and candles are only
 * pressed by the burst, so the interaction switch is enforced by suppressing the burst when a
 * protected mechanism sits inside its radius.
 */
public class WindChargeProtectionListener implements Listener {

    public WindChargeProtectionListener(JavaPlugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    /** Stops a player from throwing a wind charge inside a dominion that denies it. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent event) {
        Projectile projectile = event.getEntity();
        Player player = playerShooter(projectile);
        if (player == null) return;
        ProtectionSupport.denyPlayer(player, projectile.getLocation(), Flags.WIND_CHARGE_LAUNCH, event);
    }

    /** Stops the direct impact of a player wind charge when the switch denies it. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHit(ProjectileHitEvent event) {
        Projectile projectile = event.getEntity();
        Player player = playerShooter(projectile);
        if (player == null) return;
        Location location = hitLocation(event, projectile);
        ProtectionSupport.denyPlayer(player, location, Flags.WIND_CHARGE_HIT, event);
    }

    /**
     * Stops the burst when its own switch denies it, or when it would trigger a protected
     * mechanism.
     * <p>
     * The server discards the projectile right after the burst, cancelled or not, so nothing is
     * left behind in the world.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onExplode(ExplosionPrimeEvent event) {
        if (!(event.getEntity() instanceof Projectile projectile)) return;
        Location origin = projectile.getLocation();
        if (origin.getWorld() == null) return;

        Player player = playerShooter(projectile);
        if (player != null
                && ProtectionSupport.denyPlayer(player, origin, Flags.WIND_CHARGE_EXPLODE, event)) {
            return;
        }
        EnvFlag interact = MechanismTriggerProtectionListener.windChargeFlag(
                projectile.getType().name(), shooterType(projectile));
        if (interact == null || !interact.getEnable()) return;
        if (!triggersProtectedMechanism(origin, event.getRadius(), interact)) return;
        event.setCancelled(true);
        XLogger.debug("Blocked wind-charge burst next to a protected mechanism at {0}", origin);
    }

    /** Returns the player who threw this wind charge, or {@code null} for other projectiles. */
    static @Nullable Player playerShooter(Projectile projectile) {
        if (!isPlayerWindCharge(projectile.getType().name())) return null;
        return projectile.getShooter() instanceof Player player ? player : null;
    }

    /** Returns whether the entity type is the player-thrown wind charge. */
    static boolean isPlayerWindCharge(String projectileType) {
        return "WIND_CHARGE".equals(projectileType);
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

    /** Returns whether the burst radius contains a mechanism the interaction switch denies. */
    private static boolean triggersProtectedMechanism(Location origin, float radius, EnvFlag flag) {
        int range = (int) Math.ceil(radius);
        Block center = origin.getBlock();
        for (int x = -range; x <= range; x++) {
            for (int y = -range; y <= range; y++) {
                for (int z = -range; z <= range; z++) {
                    Block block = center.getRelative(x, y, z);
                    if (!MechanismTriggerProtectionListener.isInteractable(block.getType())) {
                        continue;
                    }
                    if (!Others.checkEnvironmentFlag(block.getLocation(), flag, null)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static @Nullable String shooterType(Projectile projectile) {
        return projectile.getShooter() instanceof Entity shooter ? shooter.getType().name() : null;
    }
}
