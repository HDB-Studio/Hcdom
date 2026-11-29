package cn.lunadeer.dominion.doos;

import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.GroupDTO;
import cn.lunadeer.dominion.api.dtos.MemberDTO;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import cn.lunadeer.dominion.cache.CacheManager;
import cn.lunadeer.dominion.cache.CacheSyncManager;
import cn.lunadeer.dominion.configuration.Configuration;
import cn.lunadeer.dominion.flags.FlagValues;
import cn.lunadeer.dominion.storage.repository.GroupRepository;
import cn.lunadeer.dominion.utils.ColorParser;
import cn.lunadeer.dominion.utils.XLogger;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.sql.SQLException;
import java.util.*;

public class GroupDOO implements GroupDTO {

    private Integer id;
    private Integer dom_id;
    private String name_raw;
    private String name_color;
    private final FlagValues<PriFlag> flags = new FlagValues<>();

    private static GroupDOO parse(GroupRepository.GroupRow row) {
        if (row == null) return null;
        return new GroupDOO(row.id(), row.domID(), row.namePlain(), row.flags(), row.nameColored());
    }

    @Override
    public @NotNull Integer getId() {
        return id;
    }

    @Override
    public @NotNull Integer getDomID() {
        return dom_id;
    }

    /**
     * The server that owns the dominion this group belongs to; used to route cross-server
     * cache invalidations to the right server cache.
     */
    private int entityServerId() {
        Integer resolved = resolveServerId(dom_id);
        return resolved == null ? Configuration.multiServer.serverId : resolved;
    }

    /**
     * Returns the server that owns the dominion, or {@code null} when the dominion is not
     * cached. Callers must not fall back to the current server for cross-server logs: a log
     * written against the wrong owner would make another server refresh the wrong cache.
     */
    private static @Nullable Integer resolveServerId(Integer domId) {
        DominionDTO dominion = CacheManager.instance == null ? null : CacheManager.instance.getDominion(domId);
        return dominion == null ? null : dominion.getServerId();
    }

    /** Notifies other servers, skipping the write when the owning server is unknown. */
    private void notifyChange(int groupId) {
        if (CacheSyncManager.instance == null) return;
        Integer serverId = resolveServerId(dom_id);
        if (serverId == null) {
            XLogger.warn("Skipped cache notification for group {0}: dominion {1} is not cached.",
                    groupId, dom_id);
            return;
        }
        CacheSyncManager.instance.notifyGroup(groupId, serverId);
    }

    @Override
    public @NotNull String getNameRaw() {
        return name_color;
    }

    @Override
    public @NotNull String getNamePlain() {
        return name_raw;
    }

    @Override
    public @NotNull Component getNameColoredComponent() {
        return ColorParser.getComponentType(name_color);
    }

    @Override
    public @NotNull String getNameColoredBukkit() {
        return ColorParser.getBukkitType(name_color);
    }

    @Override
    public @NotNull Boolean getFlagValue(@NotNull PriFlag flag) {
        return flags.get(flag);
    }

    @Override
    public @NotNull Map<PriFlag, Boolean> getFlagsValue() {
        return flags.asMap();
    }

    @Override
    public @NotNull GroupDOO setName(@NotNull String name) throws SQLException {
        String plain = ColorParser.getPlainText(name);
        // Persist before mutating: a failed write must leave the cached snapshot unchanged.
        GroupRepository.updateName(id, plain, name);
        this.name_color = name;
        this.name_raw = plain;
        notifyChange(getId());
        return this;
    }

    @Override
    public @NotNull GroupDOO setFlagValue(@NotNull PriFlag flag, @NotNull Boolean value) throws SQLException {
        // Reject read-only aliases and persist before mutating the cached flag map.
        FlagValues.assertWritable(flag);
        GroupRepository.updateFlag(id, flag, value);
        flags.set(flag, value);
        notifyChange(getId());
        return this;
    }

    @Override
    public List<MemberDTO> getMembers() {
        DominionDTO dominion = CacheManager.instance.getDominion(getDomID());
        if (dominion == null) return new ArrayList<>();
        List<MemberDTO> members = dominion.getMembers();
        List<MemberDTO> result = new ArrayList<>();
        for (MemberDTO member : members) {
            if (Objects.equals(member.getGroupId(), getId())) {
                result.add(member);
            }
        }
        return result;
    }

    public static GroupDOO create(String name, DominionDTO dominionDTO) throws SQLException {
        GroupDOO group = new GroupDOO(name, dominionDTO.getId());
        GroupDOO inserted = parse(GroupRepository.create(group.dom_id, group.name_raw, group.name_color, group.flags.activeValues()));
        if (inserted == null) {
            throw new SQLException("Failed to insert dominion.");
        }
        var targetCache = CacheManager.instance.getCache(inserted.entityServerId());
        if (targetCache != null) {
            targetCache.getGroupCache().load(inserted.getId());
        }
        inserted.notifyChange(inserted.getId());
        return inserted;
    }

    public static void deleteById(Integer id) throws SQLException {
        // Capture the owning server before the row disappears.
        GroupRepository.GroupRow existing = GroupRepository.select(id);
        Integer ownerId = existing == null ? null : resolveServerId(existing.domID());
        int entityServerId = ownerId == null ? Configuration.multiServer.serverId : ownerId;
        GroupRepository.deleteById(id);
        var targetCache = CacheManager.instance.getCache(entityServerId);
        if (targetCache != null) {
            targetCache.getGroupCache().delete(id);
        }
        if (CacheSyncManager.instance != null && ownerId != null) {
            CacheSyncManager.instance.notifyGroupDelete(id, ownerId);
        }
        List<MemberDOO> players = MemberDOO.selectByGroupId(id);
        for (MemberDOO player : players) {
            player.setGroupId(-1);
        }
        if (targetCache != null) {
            targetCache.getMemberCache().load();
        }
    }

    public static List<GroupDOO> select() throws SQLException {
        return GroupRepository.select().stream().map(GroupDOO::parse).toList();
    }

    public static GroupDOO select(Integer id) throws SQLException {
        return parse(GroupRepository.select(id));
    }

    public static List<GroupDOO> selectByDominionId(Integer domID) throws SQLException {
        return GroupRepository.selectByDominionId(domID).stream().map(GroupDOO::parse).toList();
    }

    private GroupDOO(String name, Integer domID) {
        this.dom_id = domID;
        this.name_raw = ColorParser.getPlainText(name);
        this.name_color = name;
        for (PriFlag f : Flags.getActivePriFlagsEnable()) {
            flags.set(f, f.getDefaultValue());
        }
    }

    private GroupDOO(Integer id, Integer domID, String name, Map<PriFlag, Boolean> flags, String nameColored) {
        this.id = id;
        this.dom_id = domID;
        this.name_raw = name;
        this.flags.copyFrom(flags);
        this.name_color = nameColored;
    }
}
