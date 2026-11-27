package cn.lunadeer.dominion.misc;

import cn.lunadeer.dominion.api.dtos.CuboidDTO;
import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.GroupDTO;
import cn.lunadeer.dominion.api.dtos.MemberDTO;
import cn.lunadeer.dominion.api.dtos.PlayerDTO;
import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import cn.lunadeer.dominion.cache.CacheManager;
import cn.lunadeer.dominion.configuration.Configuration;
import cn.lunadeer.dominion.configuration.Language;
import cn.lunadeer.dominion.configuration.WorldWide;
import cn.lunadeer.dominion.doos.DominionDOO;
import cn.lunadeer.dominion.doos.MemberDOO;
import cn.lunadeer.dominion.doos.PlayerDOO;
import cn.lunadeer.dominion.utils.MessageDisplay;
import cn.lunadeer.dominion.utils.XLogger;
import cn.lunadeer.dominion.utils.configuration.ConfigurationPart;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.jetbrains.annotations.NotNull;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import static cn.lunadeer.dominion.Dominion.adminPermission;
import static cn.lunadeer.dominion.misc.Asserts.checkDominionAdmin;
import static cn.lunadeer.dominion.utils.Misc.formatString;

public class Others {

    public static class OthersText extends ConfigurationPart {
        public String autoCleanStart = "Start auto clean players who have not logged in for {0} days.";
        public String autoCleaningPlayer = "Cleaned {0}'s data.";
        public String autoCleanEnd = "Auto clean finished.";
        public String noPermissionForFlag = "&4&lYou do not have {0}({1}) permission.";
    }

    public static boolean bypassLimit(Player player) {
        return player.isOp() || player.hasPermission(adminPermission) || player.hasPermission("dominion.admin");
    }

    /**
     * Builds the automatic claim area centered on the player's current chunk.
     * <p>
     * Claims use chunk mode: the horizontal range is {@code radius} chunks in each
     * direction (radius 1 gives a 3x3 chunk grid) and the vertical range always spans
     * the whole world height, so the Y axis can no longer be adjusted by players.
     *
     * @param player the player claiming the dominion
     * @return the cuboid covering the claim area
     */
    public static CuboidDTO autoCuboid(Player player) {
        int radius = Math.max(0, Configuration.autoCreateRadius);
        World world = player.getWorld();
        int chunkX = player.getLocation().getBlockX() >> 4;
        int chunkZ = player.getLocation().getBlockZ() >> 4;
        return new CuboidDTO(
                (chunkX - radius) << 4, world.getMinHeight(), (chunkZ - radius) << 4,
                (chunkX + radius + 1) << 4, world.getMaxHeight(), (chunkZ + radius + 1) << 4);
    }

    /**
     * Calculates the automatic diagonal points for a player's claim area.
     *
     * @param player The player for whom to calculate the automatic points.
     * @return An array of two locations representing the diagonal points of the claim cuboid.
     */
    public static Location[] autoPoints(Player player) {
        CuboidDTO cuboid = autoCuboid(player);
        World world = player.getWorld();
        return new Location[]{cuboid.getLoc1(world), cuboid.getLoc2(world)};
    }

    /**
     * Expands a raw selection to whole chunks and the full height of the world.
     *
     * @param world  the world the cuboid belongs to
     * @param cuboid the raw selection
     * @return a chunk-aligned cuboid spanning the full world height
     */
    public static CuboidDTO toChunkCuboid(World world, CuboidDTO cuboid) {
        int x1 = Math.floorDiv(cuboid.x1(), 16) * 16;
        int z1 = Math.floorDiv(cuboid.z1(), 16) * 16;
        int x2 = (Math.floorDiv(cuboid.x2() - 1, 16) + 1) * 16;
        int z2 = (Math.floorDiv(cuboid.z2() - 1, 16) + 1) * 16;
        return new CuboidDTO(x1, world.getMinHeight(), z1, x2, world.getMaxHeight(), z2);
    }

    /**
     * Automatically cleans up player data for players who have not logged in for a configured number of days.
     * This method checks the last login time of each player and deletes their data if they have not logged in
     * within the configured number of days. It logs the start, progress, and end of the cleaning process.
     */
    public static void autoClean() {
        if (Configuration.autoCleanAfterDays == -1) {
            return;
        }
        XLogger.info(Language.othersText.autoCleanStart, Configuration.autoCleanAfterDays);
        int auto_clean_after_days = Configuration.autoCleanAfterDays;
        try {
            List<PlayerDTO> players = PlayerDOO.all();
            for (PlayerDTO p : players) {
                if (((PlayerDOO) p).getLastJoinAt() + (long) auto_clean_after_days * 24 * 60 * 60 * 1000 < System.currentTimeMillis()) {
                    try {
                        DominionDOO.deleteByPlayerUuid(p.getUuid());
                    } catch (Exception e) {
                        XLogger.error(e);
                    }
                    try {
                        MemberDOO.deleteByPlayerUuid(p.getUuid());
                    } catch (Exception e) {
                        XLogger.error(e);
                    }
                    try {
                        PlayerDOO.delete((PlayerDOO) p);
                    } catch (Exception e) {
                        XLogger.error(e);
                    }
                    XLogger.info(Language.othersText.autoCleaningPlayer, p.getLastKnownName());
                }
            }
        } catch (Exception e) {
            XLogger.error(e);
        }
        XLogger.info(Language.othersText.autoCleanEnd);
    }

    public static boolean checkPrivilegeFlag(@NotNull Location location, @NotNull PriFlag flag, @NotNull Player player, @Nullable Cancellable event) {
        if (checkPrivilegeFlagSilence(location, flag, player, event)) {
            return true;
        } else {
            showNoPermissionMessage(player, flag);
            return false;
        }
    }

    /**
     * Since 4.5.0 should use {@link #checkPrivilegeFlag(Location, PriFlag, Player, Cancellable)} instead,
     * because this method does not check the
     * <a href="https://dominion.lunadeer.cn/notes/doc/owner/config-ref/world-wide/">world-wide privilege</a> flag,
     * which is not recommended to use.
     */
    public static boolean checkPrivilegeFlag(@Nullable DominionDTO dom, @NotNull PriFlag flag, @NotNull Player player, @Nullable Cancellable event) {
        if (checkPrivilegeFlagSilence(dom, flag, player, event)) {
            return true;
        } else {
            showNoPermissionMessage(player, flag);
            return false;
        }
    }

    public static void showNoPermissionMessage(@NotNull Player player, @NotNull PriFlag flag) {
        flag = Flags.resolveReadFlag(flag);
        String msg = formatString(Language.othersText.noPermissionForFlag, flag.getDisplayName(), flag.getDescription());
        msg = "&4" + "&l" + msg;
        MessageDisplay.show(player, MessageDisplay.Place.valueOf(Configuration.pluginMessage.noPermissionDisplayPlace.toUpperCase()), msg);
    }

    public static boolean checkPrivilegeFlagSilence(@NotNull Location location, @NotNull PriFlag flag, @NotNull Player player, @Nullable Cancellable event) {
        flag = Flags.resolveReadFlag(flag);
        if (!flag.getEnable()) {
            return true;
        }
        DominionDTO dom = CacheManager.instance.getDominion(location);
        boolean hasPrivilege;
        if (dom == null) {
            if (!WorldWide.isWorldWideEnabled(location.getWorld()) || bypassLimit(player)) {
                return true;
            }
            hasPrivilege = WorldWide.getGuestFlagValue(location.getWorld(), flag);
        } else {
            if (checkDominionAdmin(player, dom)) {
                return true;
            }
            MemberDTO member = CacheManager.instance.getMember(dom, player);
            if (member != null) {
                GroupDTO group = CacheManager.instance.getGroup(member.getGroupId());
                hasPrivilege = (member.getGroupId() != -1 && group != null)
                        ? group.getFlagValue(flag)
                        : member.getFlagValue(flag);
            } else {
                hasPrivilege = dom.getGuestFlagValue(flag);
            }
        }
        if (hasPrivilege) {
            return true;
        }
        if (event != null) {
            event.setCancelled(true);
        }
        return false;
    }

    /**
     * Since 4.5.0 should use {@link #checkPrivilegeFlag(Location, PriFlag, Player, Cancellable)} instead,
     * because this method does not check the
     * <a href="https://dominion.lunadeer.cn/notes/doc/owner/config-ref/world-wide/">world-wide privilege</a> flag,
     * which is not recommended to use.
     */
    public static boolean checkPrivilegeFlagSilence(@Nullable DominionDTO dom, @NotNull PriFlag flag, @NotNull Player player, @Nullable Cancellable event) {
        flag = Flags.resolveReadFlag(flag);
        if (!flag.getEnable()) {
            return true;
        }
        if (dom == null) {
            return true;
        }
        if (checkDominionAdmin(player, dom)) {
            return true;
        } else {
            boolean hasPrivilege;
            MemberDTO member = CacheManager.instance.getMember(dom, player);
            if (member != null) {
                GroupDTO group = CacheManager.instance.getGroup(member.getGroupId());
                if (member.getGroupId() != -1 && group != null) {
                    hasPrivilege = group.getFlagValue(flag);
                } else {
                    hasPrivilege = member.getFlagValue(flag);
                }
            } else {
                hasPrivilege = dom.getGuestFlagValue(flag);
            }
            if (hasPrivilege) {
                return true;
            } else {
                if (event != null) {
                    event.setCancelled(true);
                }
                return false;
            }
        }
    }

    public static boolean checkEnvironmentFlag(@NotNull Location location, @NotNull EnvFlag flag, @Nullable Cancellable event) {
        flag = Flags.resolveReadFlag(flag);
        if (!flag.getEnable()) {
            return true;
        }
        DominionDTO dom = CacheManager.instance.getDominion(location);
        boolean enabled;
        if (dom == null) {
            if (!WorldWide.isWorldWideEnabled(location.getWorld())) {
                return true;
            }
            enabled = WorldWide.getEnvFlagValue(location.getWorld(), flag);
        } else {
            enabled = dom.getEnvFlagValue(flag);
        }
        if (!enabled && event != null) {
            event.setCancelled(true);
        }
        return enabled;
    }

    /**
     * Since 4.5.0 should use {@link #checkEnvironmentFlag(Location, EnvFlag, Cancellable)} instead,
     * because this method does not check the
     * <a href="https://dominion.lunadeer.cn/notes/doc/owner/config-ref/world-wide/">world-wide environment</a> flag,
     * which is not recommended to use.
     */
    public static boolean checkEnvironmentFlag(@Nullable DominionDTO dom, @NotNull EnvFlag flag, @Nullable Cancellable event) {
        flag = Flags.resolveReadFlag(flag);
        if (!flag.getEnable()) {
            return true;
        }
        if (dom == null) {
            return true;
        }
        if (dom.getEnvFlagValue(flag)) {
            return true;
        }
        if (event != null) {
            event.setCancelled(true);
        }
        return false;
    }

    public static boolean isInDominion(@Nullable DominionDTO dominion, @NotNull Location location) {
        return isInDominion(dominion, location.getWorld().getUID(), location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }

    public static boolean isInDominion(@Nullable DominionDTO dominion, @NotNull UUID world, int x, int y, int z) {
        if (dominion == null) return false;
        if (!Objects.equals(dominion.getWorldUid(), world)) return false;
        return dominion.getCuboid().contain(x, y, z);
    }

    public static Location[] sortLocations(@NotNull Location location1, @NotNull Location location2) {
        int minX = Math.min(location1.getBlockX(), location2.getBlockX());
        int minY = Math.min(location1.getBlockY(), location2.getBlockY());
        int minZ = Math.min(location1.getBlockZ(), location2.getBlockZ());
        int maxX = Math.max(location1.getBlockX(), location2.getBlockX()) + 1;
        int maxY = Math.max(location1.getBlockY(), location2.getBlockY()) + 1;
        int maxZ = Math.max(location1.getBlockZ(), location2.getBlockZ()) + 1;
        return new Location[]{
                new Location(location1.getWorld(), minX, minY, minZ),
                new Location(location1.getWorld(), maxX, maxY, maxZ)
        };
    }
}
