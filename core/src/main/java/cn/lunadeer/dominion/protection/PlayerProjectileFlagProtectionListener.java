package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.Material;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

/**
 * Applies the player projectile switches: launch, impact and arrow damage.
 * <p>
 * Breeze wind charges have their own listener; this one covers arrows, tridents, fireballs,
 * eggs and ender pearls thrown by players.
 */
public class PlayerProjectileFlagProtectionListener implements Listener {

    public PlayerProjectileFlagProtectionListener(JavaPlugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent event) {
        Projectile projectile = event.getEntity();
        Player player = playerShooter(projectile);
        if (player == null) return;
        PriFlag flag = launchFlag(projectile.getType().name());
        if (flag == null) return;
        ProtectionSupport.denyPlayer(player, projectile.getLocation(), flag, event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHit(ProjectileHitEvent event) {
        Projectile projectile = event.getEntity();
        Player player = playerShooter(projectile);
        if (player == null) return;
        PriFlag flag = hitFlag(projectile.getType().name());
        if (flag == null) return;
        ProtectionSupport.denyPlayer(player, hitLocation(event, projectile), flag, event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Projectile projectile)) return;
        if (!(projectile.getShooter() instanceof Player player)) return;
        if (!isArrow(projectile.getType().name())) return;
        ProtectionSupport.denyPlayer(player, event.getEntity().getLocation(), Flags.ARROW_DAMAGE, event);
    }

    /** Returns the launch switch for a player-fired projectile, or {@code null}. */
    static @Nullable PriFlag launchFlag(String projectileType) {
        return switch (projectileType) {
            case "ARROW", "SPECTRAL_ARROW" -> Flags.ARROW_LAUNCH;
            case "TRIDENT" -> Flags.TRIDENT_LAUNCH;
            case "FIREBALL", "SMALL_FIREBALL", "DRAGON_FIREBALL" -> Flags.FIREBALL_LAUNCH;
            case "EGG" -> Flags.EGG;
            case "ENDER_PEARL" -> Flags.ENDER_PEARL;
            // Thrown splash and lingering potions share the "use potion" switch with drinking.
            case "SPLASH_POTION", "LINGERING_POTION" -> Flags.POTION;
            default -> null;
        };
    }

    /** Drinking a potion is the third potion action covered by the same switch. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        if (event.getItem().getType() != Material.POTION) return;
        ProtectionSupport.denyPlayer(event.getPlayer(), event.getPlayer().getLocation(),
                Flags.POTION, event);
    }

    /** Returns the impact switch for a player-fired projectile, or {@code null}. */
    static @Nullable PriFlag hitFlag(String projectileType) {
        return switch (projectileType) {
            case "ARROW", "SPECTRAL_ARROW" -> Flags.ARROW_HIT;
            case "TRIDENT" -> Flags.TRIDENT_HIT;
            case "FIREBALL", "SMALL_FIREBALL", "DRAGON_FIREBALL" -> Flags.FIREBALL_HIT;
            default -> null;
        };
    }

    static boolean isArrow(String projectileType) {
        return "ARROW".equals(projectileType) || "SPECTRAL_ARROW".equals(projectileType);
    }

    private static @Nullable Player playerShooter(Projectile projectile) {
        return projectile.getShooter() instanceof Player player ? player : null;
    }

    private static Location hitLocation(ProjectileHitEvent event, Projectile projectile) {
        if (event.getHitBlock() != null) return event.getHitBlock().getLocation();
        if (event.getHitEntity() != null) return event.getHitEntity().getLocation();
        return projectile.getLocation();
    }
}
