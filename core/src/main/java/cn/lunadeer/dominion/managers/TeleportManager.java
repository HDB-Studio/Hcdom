package cn.lunadeer.dominion.managers;

import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.cache.CacheManager;
import cn.lunadeer.dominion.configuration.Configuration;
import cn.lunadeer.dominion.configuration.Language;
import cn.lunadeer.dominion.storage.repository.TeleportRepository;
import cn.lunadeer.dominion.utils.Notification;
import cn.lunadeer.dominion.utils.XLogger;
import cn.lunadeer.dominion.utils.configuration.ConfigurationPart;
import cn.lunadeer.dominion.utils.scheduler.CancellableTask;
import cn.lunadeer.dominion.utils.scheduler.Scheduler;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.Chunk;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

import static cn.lunadeer.dominion.Dominion.adminPermission;
import static cn.lunadeer.dominion.misc.Others.checkPrivilegeFlag;
import static cn.lunadeer.dominion.utils.Misc.isPaper;
import static cn.lunadeer.dominion.utils.SafeLocationFinder.findNearestSafeLocation;

/**
 * Handles cross-server and in-place dominion teleports.
 * <p>
 * {@code TELEPORT.enabled=false} in {@code permissions.yml} only hides the switch from the
 * permission UI and makes {@link cn.lunadeer.dominion.misc.Others} treat it as allowed; it does
 * not disable teleportation globally. Use the per-group limitation
 * ({@code teleportation.enable}) when a server wants to turn teleportation off.
 */
public class TeleportManager implements Listener {

    public static class TeleportManagerText extends ConfigurationPart {
        public String coolingDown = "Please wait for {0} seconds before teleporting again.";
        public String disabled = "Teleportation is disabled for your permission group.";
        public String delay = "Will teleport in {0} seconds, don't move...";
        public String unfinishedCancelled = "Cancelled previous unfinished teleportation.";
        public String cancelMove = "Cancelled teleportation due to movement.";
        public String unsafeTarget = "Teleport cancelled: no safe standing spot was found near the target.";
        public String unsafeDestination = "Teleport cancelled: the destination is not safe.";
        public String requestExpired = "Teleport cancelled: the pending request has expired.";
        public String teleportFailed = "Teleport failed, please try again.";
    }

    /**
     * A cross-server request older than this is dropped instead of firing on a later login.
     */
    public static final long REQUEST_TTL_MILLIS = 5 * 60 * 1000L;

    public TeleportManager(JavaPlugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    public static Map<UUID, Integer> teleportCooldown = new ConcurrentHashMap<>();
    public static Map<UUID, CancellableTask> teleportDelayTasks = new ConcurrentHashMap<>();

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        // The pending request lives in the database; reading and deleting it belongs off the
        // join thread, while the actual teleport is scheduled back onto the entity thread.
        Scheduler.runTaskAsync(() -> {
            TeleportRepository.TeleportRequest request;
            try {
                request = TeleportRepository.getRequest(player.getUniqueId());
                if (request == null) {
                    return;
                }
                TeleportRepository.delete(player.getUniqueId());
            } catch (Exception e) {
                XLogger.error("Failed to read the pending teleport request for {0}", player.getUniqueId());
                XLogger.error(e);
                return;
            }
            Integer dominionId = request.dominionId();
            boolean expired = isRequestExpired(request.requestedAt(), System.currentTimeMillis());
            Scheduler.runEntityTask(() -> {
                if (expired) {
                    // A request left behind by an earlier session must not fire now.
                    Notification.warn(player, Language.teleportManagerText.requestExpired);
                    return;
                }
                // Permissions or the dominion itself may have changed while the player
                // travelled between servers, so the request is checked again here.
                DominionDTO dominion = revalidate(player, dominionId);
                if (dominion == null) return;
                doTeleportSafely(player, dominion.getTpLocation());
            }, player);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        CancellableTask pending = teleportDelayTasks.remove(uuid);
        if (pending != null) pending.cancel();
        // Only prune a cooldown that already elapsed; dropping a live one would let a
        // player reset the cooldown just by reconnecting.
        Integer cooldownUntil = teleportCooldown.get(uuid);
        if (cooldownUntil != null && cooldownUntil <= System.currentTimeMillis() / 1000) {
            teleportCooldown.remove(uuid);
        }
    }

    /**
     * A request is stale once it is older than {@link #REQUEST_TTL_MILLIS}. Rows written
     * before the expiry column existed carry {@code 0} and therefore count as expired.
     *
     * @param requestedAt epoch millis when the request was accepted
     * @param now         current epoch millis
     * @return true when the request must not be executed any more
     */
    static boolean isRequestExpired(long requestedAt, long now) {
        return now - requestedAt > REQUEST_TTL_MILLIS;
    }

    /**
     * Re-reads the dominion and re-checks every gate that can change while a teleport is
     * pending: deletion, ownership transfer, a revoked TELEPORT flag or a disabled feature.
     *
     * @return the current dominion state, or {@code null} when the teleport must be abandoned
     */
    static @Nullable DominionDTO revalidate(Player player, Integer dominionId) {
        DominionDTO dominion = CacheManager.instance.getDominion(dominionId);
        if (dominion == null) {
            Notification.error(player, Language.convertsText.unknownDominion, dominionId);
            return null;
        }
        if (!Objects.equals(dominion.getServerId(), Configuration.multiServer.serverId)) {
            // The dominion moved to another server; this request no longer routes here.
            return null;
        }
        if (!Configuration.getPlayerLimitation(player).teleportation.enable
                && !(player.hasPermission(adminPermission) && Configuration.adminBypass)) {
            Notification.warn(player, Language.teleportManagerText.disabled);
            return null;
        }
        if (!checkPrivilegeFlag(dominion, Flags.TELEPORT, player, null)) {
            return null;
        }
        return dominion;
    }

    @EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        if (!teleportDelayTasks.containsKey(event.getPlayer().getUniqueId())) {
            return;
        }
        Location from = event.getFrom();
        Location to = event.getTo();
        if (from.getBlockX() == to.getBlockX() && from.getBlockY() == to.getBlockY() && from.getBlockZ() == to.getBlockZ()) {
            return;
        }
        CancellableTask task = teleportDelayTasks.remove(event.getPlayer().getUniqueId());
        if (task != null) task.cancel();
        Notification.warn(event.getPlayer(), Language.teleportManagerText.cancelMove);
    }

    /**
     * Teleports a player to a specified dominion.
     * <p>
     * This method checks if the player has the privilege to teleport to the dominion.
     * If the dominion is on the same server, it teleports the player safely to the dominion's location.
     * If the dominion is on a different server, it sends a teleport action message to the target server
     * and connects the player to that server.
     *
     * @param player   The player to be teleported.
     * @param dominion The dominion to which the player will be teleported.
     */
    public static boolean teleportToDominion(Player player, DominionDTO dominion) {
        // check privilege
        if (!Configuration.getPlayerLimitation(player).teleportation.enable &&
                !(player.hasPermission(adminPermission) && Configuration.adminBypass)) {
            Notification.warn(player, Language.teleportManagerText.disabled);
            return false;
        }
        // A disabled TELEPORT switch is treated as allowed by checkPrivilegeFlag; only the
        // dominion's own stored value (or the per-group limitation above) can deny it.
        if (!checkPrivilegeFlag(dominion, Flags.TELEPORT, player, null)) {
            return false;
        }
        boolean needCooldown = Configuration.getPlayerLimitation(player).teleportation.cooldown > 0;
        int delaySec = Configuration.getPlayerLimitation(player).teleportation.delay;
        if (player.hasPermission(adminPermission) && Configuration.adminBypass) {
            needCooldown = false;
            delaySec = 0;
        }
        // cooldown
        if (needCooldown) {
            int currentTs = (int) (System.currentTimeMillis() / 1000);
            if (teleportCooldown.containsKey(player.getUniqueId())) {
                if (teleportCooldown.get(player.getUniqueId()) > currentTs) {
                    Notification.warn(player, Language.teleportManagerText.coolingDown, teleportCooldown.get(player.getUniqueId()) - currentTs);
                    return false;
                }
            }
            teleportCooldown.put(player.getUniqueId(), currentTs + Configuration.getPlayerLimitation(player).teleportation.cooldown);
        }
        // delay
        CancellableTask existTask = teleportDelayTasks.remove(player.getUniqueId());
        if (existTask != null) {
            existTask.cancel();
            Notification.warn(player, Language.teleportManagerText.unfinishedCancelled);
        }
        if (delaySec > 0) {
            Notification.info(player, Language.teleportManagerText.delay, delaySec);
        }
        // teleport
        CancellableTask task = Scheduler.runTaskLaterAsync(() -> {
            if (dominion.getServerId() == Configuration.multiServer.serverId) {
                Integer dominionId = dominion.getId();
                Scheduler.runEntityTask(() -> {
                    // The delay window is long enough for a revocation, a transfer or a
                    // deletion, so the decision is taken again right before teleporting.
                    DominionDTO current = revalidate(player, dominionId);
                    if (current == null) return;
                    doTeleportSafely(player, current.getTpLocation());
                }, player);
            } else {
                if (!Configuration.multiServer.enable) return;
                try {
                    TeleportRepository.upsert(player.getUniqueId(), dominion.getId(), System.currentTimeMillis());
                    String serverName = MultiServerManager.instance.getServerName(dominion.getServerId());
                    Scheduler.runEntityTask(() -> MultiServerManager.instance.connectToServer(player, serverName), player);
                } catch (Exception e) {
                    Scheduler.runEntityTask(() -> Notification.error(player, e), player);
                }
            }
        }, delaySec * 20L);
        Scheduler.runTaskLaterAsync(() -> {
            teleportDelayTasks.remove(player.getUniqueId());    // remove task from map for cleanup
        }, delaySec * 20L + 1);
        if (task != null) teleportDelayTasks.put(player.getUniqueId(), task);
        return true;
    }

    /**
     * Teleports a player to a specified location safely.
     * <p>
     * The destination is resolved to a standable spot first. If none exists, the teleport is
     * refused instead of dropping the player onto the original (possibly lethal) coordinates.
     *
     * @param player   The player to be teleported.
     * @param location The target location to which the player will be teleported.
     */
    public static void doTeleportSafely(Player player, Location location) {
        if (location == null || location.getWorld() == null) {
            return;
        }
        if (!player.getPassengers().isEmpty()) {
            player.getPassengers().forEach(player::removePassenger);
        }
        if (player.isInsideVehicle()) {
            // Already on the player's entity thread; leaving also removes it from the vehicle.
            // A deferred vehicle task would run after getVehicle() has become null.
            player.leaveVehicle();
        }
        if (!isPaper()) {
            Location loc = findNearestSafeLocation(location);
            if (loc == null) {
                Notification.warn(player, Language.teleportManagerText.unsafeTarget);
                return;
            }
            if (!player.teleport(loc, PlayerTeleportEvent.TeleportCause.PLUGIN)) {
                Notification.warn(player, Language.teleportManagerText.teleportFailed);
            }
        } else {
            Location targetLocation = location.clone();
            // The search radius can cross a chunk border, so every candidate chunk is loaded
            // before the (region-owned) search runs.
            preloadSearchArea(targetLocation).whenComplete((ignored, failure) ->
                    Scheduler.runLocationTask(() -> {
                        if (failure != null) {
                            Notification.warn(player, Language.teleportManagerText.unsafeDestination);
                            return;
                        }
                        Location safeLocation = findNearestSafeLocation(targetLocation);
                        if (safeLocation == null) {
                            Notification.warn(player, Language.teleportManagerText.unsafeTarget);
                            return;
                        }
                        Scheduler.runEntityTask(() -> player
                                        .teleportAsync(safeLocation, PlayerTeleportEvent.TeleportCause.PLUGIN)
                                        .whenComplete((success, error) -> {
                                            if (error == null && Boolean.TRUE.equals(success)) return;
                                            Scheduler.runEntityTask(() -> {
                                                if (player.isOnline()) {
                                                    Notification.warn(player, Language.teleportManagerText.teleportFailed);
                                                }
                                            }, player);
                                        }),
                                player);
                    }, targetLocation));
        }
    }

    /**
     * Loads the 3x3 chunk area around the target so the safe-spot search never touches an
     * unloaded chunk on a region thread.
     */
    private static CompletableFuture<Void> preloadSearchArea(Location target) {
        World world = target.getWorld();
        if (world == null) return CompletableFuture.completedFuture(null);
        int centerX = target.getBlockX() >> 4;
        int centerZ = target.getBlockZ() >> 4;
        List<CompletableFuture<Chunk>> futures = new ArrayList<>(9);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                futures.add(world.getChunkAtAsyncUrgently(
                        new Location(world, (centerX + dx) << 4, target.getY(), (centerZ + dz) << 4)));
            }
        }
        return CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]));
    }

}
