package cn.moonhades.dominionaddon;

import cn.lunadeer.dominion.api.DominionAPI;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ProjectileLaunchEvent;

/** Launch authorization only; potion impacts still use the existing boundary rules. */
final class PlayerPotionGuard implements Listener {

    private final DominionAPI api;

    PlayerPotionGuard(DominionAPI api) {
        this.api = api;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlayerLaunch(PlayerLaunchProjectileEvent event) {
        PriFlag flag = launchFlag(event.getProjectile().getType());
        if (flag != null && !api.checkPrivilegeFlagSilence(
                event.getPlayer().getLocation(), flag, event.getPlayer())) {
            event.setCancelled(true);
            event.setShouldConsume(false);
        }
    }

    /** Covers API/plugin launches that bypass Paper's item-use event. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onProjectileLaunch(ProjectileLaunchEvent event) {
        Projectile projectile = event.getEntity();
        PriFlag flag = launchFlag(projectile.getType());
        if (flag != null && projectile.getShooter() instanceof Player player
                && !api.checkPrivilegeFlagSilence(
                BoundaryContextStore.initialProjectileOrigin(projectile), flag, player)) {
            event.setCancelled(true);
        }
    }

    static PriFlag launchFlag(EntityType type) {
        return switch (type) {
            case SPLASH_POTION -> AddonFlags.PLAYER_SPLASH_POTION_LAUNCH;
            case LINGERING_POTION -> AddonFlags.PLAYER_LINGERING_POTION_LAUNCH;
            default -> null;
        };
    }
}
