package cn.lunadeer.dominion.doos;

import cn.lunadeer.dominion.Dominion;
import cn.lunadeer.dominion.api.dtos.*;
import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import cn.lunadeer.dominion.cache.CacheManager;
import cn.lunadeer.dominion.cache.CacheSyncManager;
import cn.lunadeer.dominion.configuration.Configuration;
import cn.lunadeer.dominion.flags.FlagValues;
import cn.lunadeer.dominion.storage.repository.DominionRepository;
import cn.lunadeer.dominion.utils.ItemIcons;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;

public class DominionDOO implements DominionDTO {

    private DominionCuboid cuboid;
    private Integer id;
    private UUID owner;
    private String name;
    private String joinMessage = "";
    private String leaveMessage = "";
    private final FlagValues<EnvFlag> envFlags = new FlagValues<>();
    private final FlagValues<PriFlag> preFlags = new FlagValues<>();
    private String tp_location = "default";
    private String color = "#00BFFF";
    private ItemStack icon = null;
    private UUID world_uid;
    private Integer serverId;

    // Cache for the parsed UUID to avoid repeated string parsing
    private UUID cachedWorldUid = null;

    private static DominionDOO parse(DominionRepository.DominionRow row) {
        if (row == null) return null;
        DominionCuboid cuboid = new DominionCuboid(
                row.x1(), row.y1(), row.z1(), row.x2(), row.y2(), row.z2());
        return new DominionDOO(
                row.id(),
                row.owner(),
                row.name(),
                row.worldUid(),
                cuboid,
                row.joinMessage(),
                row.leaveMessage(),
                row.envFlags(),
                row.guestFlags(),
                row.tpLocation(),
                row.color(),
                ItemIcons.decode(row.icon()),
                row.serverId()
        );
    }

    public static List<DominionDOO> selectAll(Integer serverId) throws SQLException {
        return DominionRepository.selectAll(serverId).stream().map(DominionDOO::parse).toList();
    }

    public static DominionDOO rootDominion() {
        return new DominionDOO(-1,
                UUID.fromString("00000000-0000-0000-0000-000000000000"),
                "根领地", UUID.fromString("00000000-0000-0000-0000-000000000000"),
                new DominionCuboid(-2147483648, -2147483648, -2147483648, 2147483647, 2147483647, 2147483647),
                "null", "null",
                new HashMap<>(), new HashMap<>(),
                "default", "#00BFFF", null, -1);
    }

    public static @Nullable DominionDOO select(Integer id) throws SQLException {
        if (id == -1) {
            return rootDominion();
        }
        return parse(DominionRepository.select(id));
    }

    public static @Nullable DominionDOO select(String name) throws SQLException {
        return parse(DominionRepository.select(name));
    }

    public static @NotNull DominionDOO insert(DominionDOO dominion) throws SQLException {
        DominionDOO inserted = parse(DominionRepository.insert(dominion.toRow()));
        if (inserted == null) {
            throw new SQLException("Failed to insert dominion.");
        }
        var targetCache = CacheManager.instance.getCache(inserted.entityServerId());
        if (targetCache != null) {
            targetCache.getDominionCache().load(inserted.getId());
        }
        if (CacheSyncManager.instance != null) {
            CacheSyncManager.instance.notifyDominion(inserted.getId(), inserted.entityServerId());
        }
        return inserted;
    }

    /**
     * Deletes a dominion by id.
     *
     * @return the number of rows removed ({@code 0} when the dominion was already gone)
     */
    public static int deleteById(Integer dominion) throws SQLException {
        // The owning server must be captured before the row disappears, otherwise consumers
        // cannot tell which server cache has to drop the entry.
        DominionRepository.DominionRow existing = DominionRepository.select(dominion);
        int entityServerId = existing == null || existing.serverId() == null
                ? Configuration.multiServer.serverId : existing.serverId();
        int removed = DominionRepository.deleteById(dominion);
        if (removed <= 0) {
            return 0;
        }
        var targetCache = CacheManager.instance.getCache(entityServerId);
        if (targetCache != null) {
            targetCache.getDominionCache().delete(dominion);
        }
        if (CacheSyncManager.instance != null) {
            CacheSyncManager.instance.notifyDominionDelete(dominion, entityServerId);
        }
        return removed;
    }

    // full constructor
    private DominionDOO(Integer id, UUID owner, String name, UUID world_uid,
                        DominionCuboid cuboid,
                        String joinMessage, String leaveMessage,
                        Map<EnvFlag, Boolean> envFlags,
                        Map<PriFlag, Boolean> preFlags,
                        String tp_location,
                        String color,
                        ItemStack icon,
                        Integer serverId) {
        this.id = id;
        this.owner = owner;
        this.name = name;
        this.world_uid = world_uid;
        this.cuboid = cuboid;
        this.joinMessage = joinMessage;
        this.leaveMessage = leaveMessage;
        this.envFlags.copyFrom(envFlags);
        this.preFlags.copyFrom(preFlags);
        this.tp_location = tp_location;
        this.color = color;
        this.icon = icon;
        this.serverId = serverId;
    }

    // constructor for new dominion
    public DominionDOO(@NotNull UUID owner,
                       @NotNull String name,
                        @NotNull UUID world_uid,
                        @NotNull CuboidDTO cuboid) {
        this.owner = owner;
        this.name = name;
        this.world_uid = world_uid;
        this.cuboid = new DominionCuboid(cuboid);
        this.joinMessage = Configuration.pluginMessage.defaultEnterMessage;
        this.leaveMessage = Configuration.pluginMessage.defaultLeaveMessage;
        this.serverId = Configuration.multiServer.serverId;
        for (EnvFlag flag : Flags.getActiveEnvFlagsEnable()) {
            this.envFlags.set(flag, flag.getDefaultValue());
        }
        for (PriFlag flag : Flags.getActivePriFlagsEnable()) {
            this.preFlags.set(flag, flag.getDefaultValue());
        }
    }

    private DominionRepository.DominionRow toRow() {
        return new DominionRepository.DominionRow(
                id, owner, name, world_uid,
                cuboid.x1(), cuboid.y1(), cuboid.z1(), cuboid.x2(), cuboid.y2(), cuboid.z2(),
                joinMessage, leaveMessage, envFlags.activeValues(), preFlags.activeValues(), tp_location, color,
                icon == null ? null : ItemIcons.encode(icon), serverId
        );
    }

    private static class DominionCuboid extends CuboidDTO {
        public DominionCuboid(int x1, int y1, int z1, int x2, int y2, int z2) {
            super(x1, y1, z1, x2, y2, z2);
        }

        public DominionCuboid(CuboidDTO superObj) {
            super(superObj.x1(), superObj.y1(), superObj.z1(), superObj.x2(), superObj.y2(), superObj.z2());
        }

        public DominionCuboid(ResultSet rs) throws SQLException {
            super(rs.getInt("x1"), rs.getInt("y1"), rs.getInt("z1"),
                    rs.getInt("x2"), rs.getInt("y2"), rs.getInt("z2"));
        }

    }

    // getters and setters
    @Override
    public @NotNull Integer getId() {
        return id;
    }

    /**
     * 设置领地ID，该方法不会更新数据库，仅用于构造对象
     *
     * @param id 领地ID
     * @return 领地
     */
    public @NotNull DominionDOO setId(Integer id) {
        this.id = id;
        return this;
    }

    @Override
    public @NotNull UUID getOwner() {
        return owner;
    }

    @Override
    public @NotNull PlayerDTO getOwnerDTO() {
        return Objects.requireNonNullElse(CacheManager.instance.getPlayer(getOwner()), PlayerDTO.UNKNOWN);
    }

    @Override
    public @NotNull DominionDOO setOwner(UUID owner) throws SQLException {
        // Persist before mutating: a failed write must leave the cached snapshot unchanged.
        DominionRepository.updateOwner(id, owner);
        this.owner = owner;
        var targetCache = CacheManager.instance.getCache(entityServerId());
        if (targetCache != null) {
            targetCache.getDominionCache().load(getId());
        }
        if (CacheSyncManager.instance != null) {
            CacheSyncManager.instance.notifyDominion(getId(), entityServerId());
        }
        return this;
    }

    @Override
    public @NotNull DominionDOO setOwner(Player owner) throws SQLException {
        return setOwner(owner.getUniqueId());
    }

    @Override
    public @NotNull String getName() {
        return name;
    }

    @Override
    public @NotNull DominionDOO setName(String name) throws SQLException {
        String oldName = this.name;
        // Persist before mutating: a failed write must leave the cached snapshot unchanged.
        DominionRepository.updateName(id, name);
        this.name = name;
        var targetCache = CacheManager.instance.getCache(entityServerId());
        if (targetCache != null) {
            targetCache.getDominionCache().dominionNameUpdate(oldName, name, getId());
        }
        if (CacheSyncManager.instance != null) {
            CacheSyncManager.instance.notifyDominion(getId(), entityServerId());
        }
        return this;
    }

    @Override
    public @Nullable World getWorld() {
        return Dominion.instance.getServer().getWorld(getWorldUid());
    }

    @Override
    public @NotNull UUID getWorldUid() {
        // Return cached UUID if available
        if (cachedWorldUid == null) {
            cachedWorldUid = world_uid;
        }
        return cachedWorldUid;
    }

    @Override
    public @NotNull CuboidDTO getCuboid() {
        return cuboid;
    }

    @Override
    public @NotNull DominionDOO setCuboid(@NotNull CuboidDTO cuboid) throws SQLException {
        DominionCuboid updated = new DominionCuboid(cuboid);
        // Persist before mutating: a failed write must leave the cached snapshot unchanged.
        DominionRepository.updateCuboid(id, updated.x1(), updated.y1(), updated.z1(),
                updated.x2(), updated.y2(), updated.z2());
        this.cuboid = updated;
        var targetCache = CacheManager.instance.getCache(entityServerId());
        if (targetCache != null) {
            targetCache.getDominionCache().load(getId());
        }
        if (CacheSyncManager.instance != null) {
            CacheSyncManager.instance.notifyDominion(getId(), entityServerId());
        }
        return this;
    }

    @Override
    public @NotNull String getJoinMessage() {
        return joinMessage;
    }

    @Override
    public @NotNull DominionDOO setJoinMessage(String joinMessage) throws SQLException {
        DominionRepository.updateJoinMessage(id, joinMessage);
        this.joinMessage = joinMessage;
        if (CacheSyncManager.instance != null) {
            CacheSyncManager.instance.notifyDominion(getId(), entityServerId());
        }
        return this;
    }

    @Override
    public @NotNull String getLeaveMessage() {
        return leaveMessage;
    }

    @Override
    public @NotNull DominionDOO setLeaveMessage(String leaveMessage) throws SQLException {
        DominionRepository.updateLeaveMessage(id, leaveMessage);
        this.leaveMessage = leaveMessage;
        if (CacheSyncManager.instance != null) {
            CacheSyncManager.instance.notifyDominion(getId(), entityServerId());
        }
        return this;
    }

    @Override
    public @NotNull Map<EnvFlag, Boolean> getEnvironmentFlagValue() {
        return envFlags.asMap();
    }

    /**
     * 获取领地某个环境配置的值
     *
     * @param flag 权限
     * @return 权限值
     */
    @Override
    public boolean getEnvFlagValue(@NotNull EnvFlag flag) {
        return envFlags.getOrDefault(flag, false);
    }

    @Override
    public @NotNull Map<PriFlag, Boolean> getGuestPrivilegeFlagValue() {
        return preFlags.asMap();
    }

    /**
     * 获取领地某个访客权限的值
     *
     * @param flag 权限
     * @return 权限值
     */
    @Override
    public boolean getGuestFlagValue(@NotNull PriFlag flag) {
        return preFlags.getOrDefault(flag, false);
    }

    @Override
    public @NotNull DominionDOO setEnvFlagValue(@NotNull EnvFlag flag, @NotNull Boolean value) throws SQLException {
        // Reject read-only aliases and persist before mutating the cached flag map.
        FlagValues.assertWritable(flag);
        DominionRepository.updateEnvFlag(id, flag, value);
        envFlags.set(flag, value);
        if (CacheSyncManager.instance != null) {
            CacheSyncManager.instance.notifyDominion(getId(), entityServerId());
        }
        return this;
    }

    @Override
    public @NotNull DominionDOO setGuestFlagValue(@NotNull PriFlag flag, @NotNull Boolean value) throws SQLException {
        // Reject read-only aliases and persist before mutating the cached flag map.
        FlagValues.assertWritable(flag);
        DominionRepository.updateGuestFlag(id, flag, value);
        preFlags.set(flag, value);
        if (CacheSyncManager.instance != null) {
            CacheSyncManager.instance.notifyDominion(getId(), entityServerId());
        }
        return this;
    }


    @Override
    public @NotNull Location getTpLocation() {
        if (Objects.equals(tp_location, "default")) {
            return new Location(getWorld(),
                    (double) (cuboid.x1() + cuboid.x2()) / 2,
                    (double) (cuboid.y1() + cuboid.y2()) / 2,
                    (double) (cuboid.z1() + cuboid.z2()) / 2);
        } else {
            // 0:0:0
            String[] loc = tp_location.split(":");
            World w = getWorld();
            if (loc.length == 3 && w != null) {
                return new Location(w, Integer.parseInt(loc[0]), Integer.parseInt(loc[1]), Integer.parseInt(loc[2]));
            } else if (loc.length == 5 && w != null) {
                return new Location(w, Integer.parseInt(loc[0]), Integer.parseInt(loc[1]), Integer.parseInt(loc[2]),
                        Float.parseFloat(loc[3]), Float.parseFloat(loc[4]));
            } else {
                return new Location(getWorld(),
                        (double) (cuboid.x1() + cuboid.x2()) / 2,
                        (double) (cuboid.y1() + cuboid.y2()) / 2,
                        (double) (cuboid.z1() + cuboid.z2()) / 2);
            }
        }
    }

    @Override
    public @NotNull DominionDOO setTpLocation(Location loc) throws SQLException {
        String encoded = loc.getBlockX() + ":" + loc.getBlockY() + ":" + loc.getBlockZ() + ":" + loc.getYaw() + ":" + loc.getPitch();
        DominionRepository.updateTpLocation(id, encoded);
        this.tp_location = encoded;
        if (CacheSyncManager.instance != null) {
            CacheSyncManager.instance.notifyDominion(getId(), entityServerId());
        }
        return this;
    }

    public @NotNull DominionDOO setColor(@NotNull Color color) throws SQLException {
        String encoded = String.format("#%02x%02x%02x", color.getRed(), color.getGreen(), color.getBlue());
        DominionRepository.updateColor(id, encoded);
        this.color = encoded;
        if (CacheSyncManager.instance != null) {
            CacheSyncManager.instance.notifyDominion(getId(), entityServerId());
        }
        return this;
    }

    @Override
    public @Nullable ItemStack getIcon() {
        return icon == null ? null : icon.clone();
    }

    @Override
    public @NotNull DominionDOO setIcon(@Nullable ItemStack icon) throws SQLException {
        String encoded = icon == null ? null : ItemIcons.encode(icon);
        DominionRepository.updateIcon(id, encoded);
        this.icon = icon == null ? null : icon.clone();
        if (CacheSyncManager.instance != null) {
            CacheSyncManager.instance.notifyDominion(getId(), entityServerId());
        }
        return this;
    }

    @Override
    public List<GroupDTO> getGroups() {
        return Objects.requireNonNull(CacheManager.instance.getCache(getServerId())).getGroupCache().getDominionGroups(this);
    }

    @Override
    public List<MemberDTO> getMembers() {
        return Objects.requireNonNull(CacheManager.instance.getCache(getServerId())).getMemberCache().getDominionMembers(this);
    }

    @Override
    public Integer getServerId() {
        return serverId;
    }

    /**
     * The server that owns this dominion; used to route cross-server cache invalidations.
     */
    private int entityServerId() {
        return serverId == null ? Configuration.multiServer.serverId : serverId;
    }

    @Override
    public int getColorR() {
        return Integer.valueOf(getColor().substring(1, 3), 16);
    }

    @Override
    public int getColorG() {
        return Integer.valueOf(getColor().substring(3, 5), 16);
    }

    @Override
    public int getColorB() {
        return Integer.valueOf(getColor().substring(5, 7), 16);
    }

    @Override
    public @NotNull String getColor() {
        return color;
    }

    @Override
    public int getColorHex() {
        return (getColorR() << 16) + (getColorG() << 8) + getColorB();
    }

    /**
     * Delete dominion by player UUID.
     * <p>
     * THIS SHOULD ONLY BE USED TO CLEAR LEGACY DATA.
     *
     * @param playerUUID the UUID of the player to delete
     * @throws SQLException if a database access error occurs
     */
    public static void deleteByPlayerUuid(UUID playerUUID) throws SQLException {
        DominionRepository.deleteByPlayerUuid(playerUUID);
    }

}
