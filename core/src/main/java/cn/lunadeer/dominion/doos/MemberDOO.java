package cn.lunadeer.dominion.doos;

import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.MemberDTO;
import cn.lunadeer.dominion.api.dtos.PlayerDTO;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import cn.lunadeer.dominion.cache.CacheManager;
import cn.lunadeer.dominion.cache.CacheSyncManager;
import cn.lunadeer.dominion.configuration.Configuration;
import cn.lunadeer.dominion.flags.FlagValues;
import cn.lunadeer.dominion.storage.repository.MemberRepository;
import org.jetbrains.annotations.NotNull;

import java.sql.SQLException;
import java.util.*;

public class MemberDOO implements MemberDTO {

    private Integer id;
    private UUID playerUUID;
    private Integer domID;
    private Integer groupId;
    private final FlagValues<PriFlag> flags = new FlagValues<>();

    private static MemberDOO parse(MemberRepository.MemberRow row) {
        if (row == null) return null;
        return new MemberDOO(row.id(), row.playerUUID(), row.domID(), row.flags(), row.groupId());
    }

    public static MemberDOO insert(MemberDOO player) throws SQLException {
        MemberDOO inserted = parse(MemberRepository.insert(player.playerUUID, player.domID, player.flags.activeValues()));
        CacheManager.instance.getCache().getMemberCache().load(inserted.getId());
        if (CacheSyncManager.instance != null) {
            CacheSyncManager.instance.notifyMember(inserted.getId(), inserted.entityServerId());
        }
        return inserted;
    }

    public static List<MemberDOO> select() throws SQLException {
        return MemberRepository.select().stream().map(MemberDOO::parse).toList();
    }

    public static MemberDOO select(Integer id) throws SQLException {
        return parse(MemberRepository.select(id));
    }

    public static List<MemberDOO> selectByDominionId(Integer dom_id) throws SQLException {
        return MemberRepository.selectByDominionId(dom_id).stream().map(MemberDOO::parse).toList();
    }

    public static void deleteById(Integer id) throws SQLException {
        // Capture the owning server before the row disappears.
        MemberRepository.MemberRow existing = MemberRepository.select(id);
        int entityServerId = existing == null
                ? Configuration.multiServer.serverId : resolveServerId(existing.domID());
        MemberRepository.deleteById(id);
        CacheManager.instance.getCache().getMemberCache().delete(id);
        if (CacheSyncManager.instance != null) {
            CacheSyncManager.instance.notifyMemberDelete(id, entityServerId);
        }
    }

    public static List<MemberDOO> selectByGroupId(Integer groupId) throws SQLException {
        return MemberRepository.selectByGroupId(groupId).stream().map(MemberDOO::parse).toList();
    }

    @Override
    public Integer getId() {
        return id;
    }

    @Override
    public UUID getPlayerUUID() {
        return playerUUID;
    }

    @Override
    public Integer getDomID() {
        return domID;
    }

    @Override
    public Integer getGroupId() {
        return groupId;
    }

    /**
     * The server that owns the dominion this member belongs to; used to route cross-server
     * cache invalidations to the right server cache.
     */
    private int entityServerId() {
        return resolveServerId(domID);
    }

    private static int resolveServerId(Integer domId) {
        DominionDTO dominion = CacheManager.instance == null ? null : CacheManager.instance.getDominion(domId);
        Integer id = dominion == null ? null : dominion.getServerId();
        return id == null ? Configuration.multiServer.serverId : id;
    }


    @Override
    public @NotNull Boolean getFlagValue(PriFlag flag) {
        return flags.get(flag);
    }

    @Override
    public @NotNull Map<PriFlag, Boolean> getFlagsValue() {
        return flags.asMap();
    }

    @Override
    public MemberDOO setFlagValue(@NotNull PriFlag flag, @NotNull Boolean value) throws SQLException {
        // Reject read-only aliases and persist before mutating the cached flag map.
        FlagValues.assertWritable(flag);
        MemberRepository.updateFlag(id, flag, value);
        flags.set(flag, value);
        if (CacheSyncManager.instance != null) {
            CacheSyncManager.instance.notifyMember(getId(), entityServerId());
        }
        return this;
    }

    @Override
    public @NotNull PlayerDTO getPlayer() {
        return Objects.requireNonNull(CacheManager.instance.getPlayer(getPlayerUUID()));
    }

    public MemberDOO setGroupId(Integer groupId) throws SQLException {
        // Persist before mutating: a failed write must leave the cached snapshot unchanged.
        MemberRepository.updateGroupId(id, groupId);
        this.groupId = groupId;
        if (CacheSyncManager.instance != null) {
            CacheSyncManager.instance.notifyMember(getId(), entityServerId());
        }
        return this;
    }

    public void applyTemplate(TemplateDOO template) throws SQLException {
        Map<PriFlag, Boolean> updated = new HashMap<>();
        for (PriFlag flag : Flags.getActivePriFlagsEnable()) {
            updated.put(flag, template.getFlagValue(flag));
        }
        // Persist before mutating: a failed write must leave the cached flags unchanged.
        MemberRepository.updateFlags(id, updated);
        flags.copyFrom(updated);
        if (CacheSyncManager.instance != null) {
            CacheSyncManager.instance.notifyMember(getId(), entityServerId());
        }
    }

    /**
     * Delete member by player UUID.
     * <p>
     * THIS SHOULD ONLY BE USED TO CLEAR LEGACY DATA.
     *
     * @param playerUUID the UUID of the player to delete
     * @throws SQLException if a database access error occurs
     */
    public static void deleteByPlayerUuid(UUID playerUUID) throws SQLException {
        MemberRepository.deleteByPlayerUuid(playerUUID);
    }

    private MemberDOO(Integer id, UUID playerUUID, Integer domID, Map<PriFlag, Boolean> flags, Integer groupId) {
        this.id = id;
        this.playerUUID = playerUUID;
        this.domID = domID;
        this.groupId = groupId;
        this.flags.copyFrom(flags);
    }

    public MemberDOO(UUID playerUUID, DominionDTO dom) {
        this.playerUUID = playerUUID;
        this.domID = dom.getId();
        this.groupId = -1;
        this.flags.copyFrom(dom.getGuestPrivilegeFlagValue());
    }

}
