package cn.lunadeer.dominion.doos;

import cn.lunadeer.dominion.api.dtos.CuboidDTO;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import cn.lunadeer.dominion.storage.repository.DominionRepository;
import cn.lunadeer.dominion.storage.repository.GroupRepository;
import cn.lunadeer.dominion.storage.repository.MemberRepository;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.lang.reflect.Constructor;
import java.sql.SQLException;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mockStatic;

/**
 * R08: the cached snapshot must stay unchanged when the database write fails.
 * <p>
 * Every setter persists first and publishes to memory afterwards, so a rejected write
 * must never leave a dirty value behind in the cache that other players read.
 */
class PersistOrderTest {

    @Test
    void dominionGuestFlagKeepsOldValueWhenWriteFails() {
        DominionDOO dominion = dominion();
        dominion.getGuestPrivilegeFlagValue().put(Flags.CHEST, false);

        try (MockedStatic<DominionRepository> repository = mockStatic(DominionRepository.class)) {
            repository.when(() -> DominionRepository.updateGuestFlag(anyInt(), any(PriFlag.class), anyBoolean()))
                    .thenThrow(new SQLException("database down"));

            assertThrows(SQLException.class, () -> dominion.setGuestFlagValue(Flags.CHEST, true));
        }

        assertFalse(dominion.getGuestFlagValue(Flags.CHEST));
    }

    @Test
    void dominionNameKeepsOldValueWhenWriteFails() {
        DominionDOO dominion = dominion();

        try (MockedStatic<DominionRepository> repository = mockStatic(DominionRepository.class)) {
            repository.when(() -> DominionRepository.updateName(anyInt(), anyString()))
                    .thenThrow(new SQLException("database down"));

            assertThrows(SQLException.class, () -> dominion.setName("renamed"));
        }

        assertEquals("test", dominion.getName());
    }

    @Test
    void dominionCuboidKeepsOldValueWhenWriteFails() {
        DominionDOO dominion = dominion();

        try (MockedStatic<DominionRepository> repository = mockStatic(DominionRepository.class)) {
            repository.when(() -> DominionRepository.updateCuboid(anyInt(), anyInt(), anyInt(),
                            anyInt(), anyInt(), anyInt(), anyInt()))
                    .thenThrow(new SQLException("database down"));

            assertThrows(SQLException.class, () -> dominion.setCuboid(new CuboidDTO(1, 1, 1, 9, 9, 9)));
        }

        assertEquals(0, dominion.getCuboid().x2());
        assertEquals(0, dominion.getCuboid().z2());
    }

    @Test
    void memberFlagKeepsOldValueWhenWriteFails() throws Exception {
        MemberDOO member = member(Map.of(Flags.CHEST, false));

        try (MockedStatic<MemberRepository> repository = mockStatic(MemberRepository.class)) {
            repository.when(() -> MemberRepository.updateFlag(anyInt(), any(PriFlag.class), anyBoolean()))
                    .thenThrow(new SQLException("database down"));

            assertThrows(SQLException.class, () -> member.setFlagValue(Flags.CHEST, true));
        }

        assertFalse(member.getFlagValue(Flags.CHEST));
    }

    @Test
    void memberGroupIdKeepsOldValueWhenWriteFails() throws Exception {
        MemberDOO member = member(Map.of(Flags.CHEST, false));

        try (MockedStatic<MemberRepository> repository = mockStatic(MemberRepository.class)) {
            repository.when(() -> MemberRepository.updateGroupId(anyInt(), any()))
                    .thenThrow(new SQLException("database down"));

            assertThrows(SQLException.class, () -> member.setGroupId(7));
        }

        assertEquals(-1, member.getGroupId());
    }

    @Test
    void memberApplyTemplateKeepsOldFlagsWhenWriteFails() throws Exception {
        MemberDOO member = member(Map.of(Flags.CHEST, false));
        TemplateDOO template = template(Map.of(Flags.CHEST, true));

        try (MockedStatic<MemberRepository> repository = mockStatic(MemberRepository.class)) {
            repository.when(() -> MemberRepository.updateFlags(anyInt(), any()))
                    .thenThrow(new SQLException("database down"));

            assertThrows(SQLException.class, () -> member.applyTemplate(template));
        }

        assertFalse(member.getFlagValue(Flags.CHEST));
    }

    @Test
    void groupFlagKeepsOldValueWhenWriteFails() throws Exception {
        GroupDOO group = group(Map.of(Flags.CHEST, false));

        try (MockedStatic<GroupRepository> repository = mockStatic(GroupRepository.class)) {
            repository.when(() -> GroupRepository.updateFlag(anyInt(), any(PriFlag.class), anyBoolean()))
                    .thenThrow(new SQLException("database down"));

            assertThrows(SQLException.class, () -> group.setFlagValue(Flags.CHEST, true));
        }

        assertFalse(group.getFlagValue(Flags.CHEST));
    }

    @Test
    void groupNameKeepsOldValueWhenWriteFails() throws Exception {
        GroupDOO group = group(Map.of(Flags.CHEST, false));

        try (MockedStatic<GroupRepository> repository = mockStatic(GroupRepository.class)) {
            repository.when(() -> GroupRepository.updateName(anyInt(), anyString(), anyString()))
                    .thenThrow(new SQLException("database down"));

            assertThrows(SQLException.class, () -> group.setName("renamed"));
        }

        assertEquals("test", group.getNamePlain());
    }

    private static DominionDOO dominion() {
        return new DominionDOO(UUID.randomUUID(), "test", UUID.randomUUID(), CuboidDTO.ZERO).setId(1);
    }

    private static MemberDOO member(Map<PriFlag, Boolean> flags) throws Exception {
        Constructor<MemberDOO> constructor = MemberDOO.class.getDeclaredConstructor(
                Integer.class, UUID.class, Integer.class, Map.class, Integer.class);
        constructor.setAccessible(true);
        return constructor.newInstance(1, UUID.randomUUID(), 1, flags, -1);
    }

    private static GroupDOO group(Map<PriFlag, Boolean> flags) throws Exception {
        Constructor<GroupDOO> constructor = GroupDOO.class.getDeclaredConstructor(
                Integer.class, Integer.class, String.class, Map.class, String.class);
        constructor.setAccessible(true);
        return constructor.newInstance(1, 1, "test", flags, "test");
    }

    private static TemplateDOO template(Map<PriFlag, Boolean> flags) throws Exception {
        Constructor<TemplateDOO> constructor = TemplateDOO.class.getDeclaredConstructor(
                Integer.class, UUID.class, String.class, Map.class);
        constructor.setAccessible(true);
        return constructor.newInstance(1, UUID.randomUUID(), "test", flags);
    }
}
