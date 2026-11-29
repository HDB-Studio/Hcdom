package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.cache.CacheManager;
import cn.lunadeer.dominion.configuration.permission.PermissionConfigApplier;
import cn.lunadeer.dominion.misc.Others;
import cn.lunadeer.dominion.utils.SafeLocationFinder;
import cn.lunadeer.dominion.utils.scheduler.Scheduler;
import org.bukkit.Bukkit;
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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static cn.lunadeer.dominion.utils.Misc.isPaper;

/**
 * Protects portal travel across dominions.
 * <ul>
 *   <li>Nether travel: when the destination has no existing portal and its anchor is
 *   inside a dominion that enables {@link Flags#NETHER_PORTAL_CREATE}, the travel is
 *   cancelled so the server cannot generate a new portal inside that dominion.</li>
 *   <li>End-to-Overworld return: when the return anchor overlaps a dominion that denies
 *   entry to the player, the player is relocated to the nearest allowed spot instead.</li>
 * </ul>
 * The texts shown to players can be configured under the {@code nether_portal_create}
 * entry in {@code permissions.yml}.
 */
public class PortalProtectionListener implements Listener {

    /** Fallback texts used when {@code permissions.yml} declares no messages. */
    private static final String DEFAULT_TITLE = "&c传送被阻止";
    private static final String DEFAULT_SUBTITLE = "&e目标锚点有领地阻擋";
    private static final String DEFAULT_KICK_REASON = "&c传送锚点错误";
    private static final int FADE_IN = 10;
    private static final int STAY = 70;
    private static final int FADE_OUT = 20;

    /** Outward relocation search: ring distance, hard limit and total time budget. */
    private static final int SEARCH_STEP = 16;
    private static final int SEARCH_LIMIT = 512;
    private static final long SEARCH_BUDGET_MILLIS = 100L;
    private static final int[][] SEARCH_DIRECTIONS = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
    };

    /** True when the server uses Folia's per-region threading. */
    private static final boolean FOLIA = detectFolia();

    public PortalProtectionListener(JavaPlugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerPortal(PlayerPortalEvent event) {
        if (event.getCause() == TeleportCause.END_PORTAL) {
            handleEndReturn(event);
            return;
        }
        if (event.getCause() != TeleportCause.NETHER_PORTAL) {
            return;
        }
        if (!blocks(event.getTo())) {
            return;
        }
        event.setCancelled(true);
        event.getPlayer().sendTitle(message("title", DEFAULT_TITLE),
                message("subtitle", DEFAULT_SUBTITLE), FADE_IN, STAY, FADE_OUT);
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
     * Handles the return trip from the End. When the destination anchor overlaps a
     * dominion that denies entry to this player, the vanilla teleport is cancelled and
     * the player is moved to a nearby allowed location instead.
     */
    private static void handleEndReturn(PlayerPortalEvent event) {
        World from = event.getFrom().getWorld();
        if (from == null || from.getEnvironment() != World.Environment.THE_END) {
            return;
        }
        Location destination = event.getTo();
        if (destination == null || destination.getWorld() == null) {
            return;
        }
        Player player = event.getPlayer();
        if (!needsRelocation(destination, player)) {
            return;
        }
        event.setCancelled(true);
        relocate(player, destination);
    }

    /**
     * Checks whether the destination anchor is inside a dominion that forbids this
     * player from entering.
     */
    static boolean needsRelocation(Location destination, Player player) {
        // The location overload also consults world-wide flags, so a world-wide denial is
        // handled the same way as a dominion that denies entry.
        boolean entryAllowed = Others.checkPrivilegeFlagSilence(destination, Flags.TELEPORT, player, null);
        return needsRelocation(true, entryAllowed);
    }

    static boolean needsRelocation(boolean inDominion, boolean entryAllowed) {
        return inDominion && !entryAllowed;
    }

    /**
     * Moves the player to the nearest allowed place. Each search step runs on the region
     * thread that owns the blocks it reads; on Folia a location outside the anchor's
     * region is never inspected directly.
     */
    private static void relocate(Player player, Location anchor) {
        if (!isPaper()) {
            applyRelocation(player, findRelocation(anchor, player));
            return;
        }
        Scheduler.runLocationTask(() -> {
            Location found = findRelocation(anchor, player);
            if (found != null) {
                deliver(player, found);
                return;
            }
            World world = anchor.getWorld();
            if (!FOLIA || world == null) {
                deliver(player, null);
                return;
            }
            Location spawn = world.getSpawnLocation();
            Scheduler.runLocationTask(() -> deliver(player, spawnFallback(world, player)), spawn);
        }, anchor);
    }

    private static void deliver(Player player, @Nullable Location found) {
        if (!isPaper()) {
            applyRelocation(player, found);
            return;
        }
        Scheduler.runEntityTask(() -> applyRelocation(player, found), player);
    }

    private static void applyRelocation(Player player, @Nullable Location found) {
        if (!player.isOnline()) {
            return;
        }
        if (found == null) {
            player.kickPlayer(message("kick", DEFAULT_KICK_REASON));
            return;
        }
        if (isPaper()) {
            player.teleportAsync(found, TeleportCause.PLUGIN);
        } else {
            player.teleport(found, TeleportCause.PLUGIN);
        }
    }

    /**
     * Resolves an alternative destination inside the current thread's region:
     * <ol>
     *   <li>search outward from the anchor for an allowed, standable spot;</li>
     *   <li>on Spigot/Paper, fall back to a nearby safe spot around another player;</li>
     *   <li>fall back to the force-loaded world spawn;</li>
     *   <li>return {@code null} when nothing is usable. On Folia the remaining regions
     *   are searched by {@link #relocate(Player, Location)} on their own threads.</li>
     * </ol>
     */
    static @Nullable Location findRelocation(Location anchor, @Nullable Player player) {
        World world = anchor.getWorld();
        if (world == null) {
            return null;
        }
        Location outward = searchOutward(anchor, player);
        if (outward != null) {
            return outward;
        }
        if (FOLIA) {
            return null;
        }
        Location nearPlayer = randomPlayerArea(world, player);
        if (nearPlayer != null) {
            return nearPlayer;
        }
        return forceLoadedSpawn(world, player);
    }

    private static @Nullable Location searchOutward(Location anchor, @Nullable Player player) {
        World world = anchor.getWorld();
        if (world == null) {
            return null;
        }
        long deadline = System.nanoTime() + SEARCH_BUDGET_MILLIS * 1_000_000L;
        for (int radius = SEARCH_STEP; radius <= SEARCH_LIMIT; radius += SEARCH_STEP) {
            for (int[] direction : SEARCH_DIRECTIONS) {
                if (System.nanoTime() > deadline) {
                    return null;
                }
                int x = anchor.getBlockX() + direction[0] * radius;
                int z = anchor.getBlockZ() + direction[1] * radius;
                if (FOLIA && !world.isChunkLoaded(x >> 4, z >> 4)) {
                    continue;
                }
                Location candidate = new Location(world, x + 0.5, anchor.getY(), z + 0.5,
                        anchor.getYaw(), anchor.getPitch());
                // On Folia another region may own this candidate; reading its blocks here
                // would violate the region threading model.
                if (FOLIA && !Bukkit.isOwnedByCurrentRegion(candidate)) {
                    continue;
                }
                if (!isAllowed(candidate, player)) {
                    continue;
                }
                Location safe = FOLIA
                        // Stay in the candidate's own chunk column, which the current
                        // region owns, instead of scanning up to 8 blocks sideways.
                        ? SafeLocationFinder.findNearestSafeLocation(candidate, 0,
                        SafeLocationFinder.DEFAULT_VERTICAL_RADIUS, 1024,
                        SafeLocationFinder.DEFAULT_BUDGET_MILLIS)
                        : SafeLocationFinder.findNearestSafeLocation(candidate);
                if (safe != null && isAllowed(safe, player)) {
                    return safe;
                }
            }
        }
        return null;
    }

    /** A location is allowed when no dominion forbids this player from being there. */
    private static boolean isAllowed(Location location, @Nullable Player player) {
        DominionDTO dominion = CacheManager.instance.getDominion(location);
        if (dominion == null) {
            return true;
        }
        if (player == null) {
            return false;
        }
        return Others.checkPrivilegeFlagSilence(dominion, Flags.TELEPORT, player, null);
    }

    /**
     * On Folia chunks only stay loaded around players. Picking an online player's location
     * guarantees the destination chunk is loaded and standable, but the player must also be
     * allowed to enter any dominion covering that spot.
     */
    private static @Nullable Location randomPlayerArea(World world, @Nullable Player player) {
        List<Player> players = new ArrayList<>(world.getPlayers());
        players.remove(player);
        if (players.isEmpty()) {
            return null;
        }
        // Randomising avoids every relocating player landing on the same host.
        Collections.shuffle(players);
        List<Location> candidates = new ArrayList<>(players.size());
        for (Player online : players) {
            Location base = online.getLocation();
            // Offset the target so the player does not appear inside the host.
            Location nearby = new Location(base.getWorld(),
                    base.getX() + 2.5, base.getY(), base.getZ() + 2.5,
                    base.getYaw(), base.getPitch());
            Location safe = SafeLocationFinder.findNearestSafeLocation(nearby);
            if (safe != null) {
                candidates.add(safe);
            }
        }
        return pickAllowedCandidate(candidates, location -> isAllowed(location, player));
    }

    /** Returns the first candidate the predicate accepts, or {@code null}. */
    static @Nullable Location pickAllowedCandidate(List<Location> candidates,
                                                   java.util.function.Predicate<Location> allowed) {
        for (Location candidate : candidates) {
            if (allowed.test(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * Force-loaded spawn area, resolved to a standable spot. The force-loaded chunks make
     * this a reliable last resort on every platform.
     */
    private static @Nullable Location forceLoadedSpawn(World world, @Nullable Player player) {
        Location spawn = world.getSpawnLocation();
        Location safe = SafeLocationFinder.findNearestSafeLocation(spawn);
        return safe != null && isAllowed(safe, player) ? safe : null;
    }

    /**
     * Spawn-area fallback executed on the spawn region's thread. Only the spawn column is
     * scanned (horizontal radius {@code 0}) so every block read stays in that region.
     */
    private static @Nullable Location spawnFallback(World world, @Nullable Player player) {
        Location spawn = world.getSpawnLocation();
        Location safe = SafeLocationFinder.findNearestSafeLocation(spawn, 0,
                SafeLocationFinder.DEFAULT_VERTICAL_RADIUS, 1024,
                SafeLocationFinder.DEFAULT_BUDGET_MILLIS);
        if (safe != null && isAllowed(safe, player)) {
            return safe;
        }
        return isAllowed(spawn, player) ? spawn : null;
    }

    /**
     * Returns whether Nether travel to the destination must be blocked.
     * A nearby existing Nether portal always allows travel.
     */
    static boolean blocks(@Nullable Location destination) {
        if (destination == null || destination.getWorld() == null) {
            return false;
        }
        if (hasNearbyPortal(destination)) {
            return false;
        }
        boolean allowed = Others.checkEnvironmentFlag(destination, Flags.NETHER_PORTAL_CREATE, null);
        return shouldBlock(true, allowed);
    }

    /** A destination is blocked only inside a scope that does not allow this player to enter. */
    static boolean shouldBlock(boolean inDominion, boolean flagAllowed) {
        return inDominion && !flagAllowed;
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

    /**
     * Resolves a configurable text from the {@code nether_portal_create} entry
     * in {@code permissions.yml}; {@code &} color codes are supported.
     */
    private static String message(String key, String fallback) {
        String configured = PermissionConfigApplier.optionMessage(
                Flags.NETHER_PORTAL_CREATE.getFlagName(), key);
        String text = configured == null || configured.isBlank() ? fallback : configured;
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    private static boolean detectFolia() {
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            return true;
        } catch (ClassNotFoundException ignored) {
            return false;
        }
    }
}
