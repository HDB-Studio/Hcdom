package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.cache.CacheManager;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.PortalType;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

/**
 * Blocks Nether portal travel when the destination has no existing portal and
 * the destination anchor is inside a dominion that enables
 * {@link Flags#NETHER_PORTAL_CREATE}.
 * <p>
 * Existing destination portals are always allowed. The flag is a restriction
 * switch: {@code false} (default) allows normal travel and portal creation,
 * {@code true} blocks travel to a missing destination portal.
 */
public class PortalProtectionListener implements Listener {

    private static final String TITLE = ChatColor.RED + "传送被阻止";
    private static final String SUBTITLE = ChatColor.YELLOW + "目标锚点有领地阻擋";
    private static final int FADE_IN = 10;
    private static final int STAY = 70;
    private static final int FADE_OUT = 20;

    public PortalProtectionListener(JavaPlugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerPortal(PlayerPortalEvent event) {
        if (event.getCause() != TeleportCause.NETHER_PORTAL) {
            return;
        }
        if (!blocks(event.getTo())) {
            return;
        }
        event.setCancelled(true);
        event.getPlayer().sendTitle(TITLE, SUBTITLE, FADE_IN, STAY, FADE_OUT);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityPortal(EntityPortalEvent event) {
        if (event.getPortalType() != PortalType.NETHER) {
            return;
        }
        if (event.getEntity() instanceof Player) {
            return;
        }
        if (blocks(event.getTo())) {
            event.setCancelled(true);
        }
    }

    /**
     * Returns whether travel to the destination must be blocked.
     * A nearby existing Nether portal always allows travel.
     */
    static boolean blocks(@Nullable Location destination) {
        if (destination == null || destination.getWorld() == null) {
            return false;
        }
        if (hasNearbyPortal(destination)) {
            return false;
        }
        DominionDTO dominion = CacheManager.instance.getDominion(destination);
        if (dominion == null) {
            return false;
        }
        return shouldBlock(true, Flags.NETHER_PORTAL_CREATE.getEnable(),
                dominion.getEnvFlagValue(Flags.NETHER_PORTAL_CREATE));
    }

    static boolean shouldBlock(boolean inDominion, boolean flagEnabled, boolean flagValue) {
        return inDominion && flagEnabled && flagValue;
    }

    /**
     * Detects an existing destination portal around the event target. The
     * vanilla destination is normally a portal block; the small cube covers
     * both portal halves and the bottom/top blocks.
     */
    static boolean hasNearbyPortal(Location location) {
        World world = location.getWorld();
        if (world == null) {
            return false;
        }
        int x = location.getBlockX();
        int y = location.getBlockY();
        int z = location.getBlockZ();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dy = -2; dy <= 4; dy++) {
                for (int dz = -4; dz <= 4; dz++) {
                    if (world.getBlockAt(x + dx, y + dy, z + dz).getType() == Material.NETHER_PORTAL) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
