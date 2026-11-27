package cn.lunadeer.dominion.flags;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.EnvFlagGroup;
import cn.lunadeer.dominion.api.dtos.flag.Flag;
import cn.lunadeer.dominion.api.dtos.flag.FlagGroup;
import cn.lunadeer.dominion.api.dtos.flag.FlagGroups;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import cn.lunadeer.dominion.api.dtos.flag.PriFlagGroup;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the permission UI contract:
 * <ul>
 *     <li>the "creature" category covers every environment flag exactly once;</li>
 *     <li>the "player" category covers every privilege flag exactly once;</li>
 *     <li>no built-in flag is silently disabled, because a disabled flag is both hidden from
 *     the menu and skipped by the runtime check.</li>
 * </ul>
 */
class FlagGroupCoverageTest {

    @Test
    void everyCreatureFlagIsInExactlyOneGroup() {
        assertCoveredExactlyOnce(Flags.getActiveEnvFlags(), FlagGroups.defaultEnvironmentGroups());
    }

    @Test
    void everyPlayerFlagIsInExactlyOneGroup() {
        assertCoveredExactlyOnce(Flags.getActivePriFlags(), FlagGroups.defaultPrivilegeGroups());
    }

    @Test
    void noBuiltInFlagIsSilentlyDisabled() {
        for (Flag flag : Flags.getActiveFlags()) {
            assertTrue(flag.getDeclaredEnable(),
                    "flag '" + flag.getFlagName() + "' is declared disabled: it is hidden in the "
                            + "menu and its rule is never enforced");
        }
    }

    @Test
    void requiredCreatureSwitchesAreVisibleAndIndependent() {
        List<EnvFlag> required = List.of(
                Flags.CREEPER_EXPLODE,
                Flags.WITHER_BREAK_BLOCK,
                Flags.DRAGON_BREAK_BLOCK,
                Flags.ENDER_MAN_PICKUP_BLOCK,
                Flags.ALLAY_PICKUP_ITEM,
                Flags.SNOW_GOLEM_LEAVE_TRAIL
        );
        Map<EnvFlag, Integer> counts = countGroups(FlagGroups.defaultEnvironmentGroups());
        for (EnvFlag flag : required) {
            assertTrue(flag.getDeclaredEnable(), flag.getFlagName() + " must be visible in the menu");
            assertEquals(1, counts.getOrDefault(flag, 0),
                    flag.getFlagName() + " must appear in exactly one creature group");
        }
    }

    @Test
    void groupsHaveUniqueIdsAndNoDuplicatedFlags() {
        Map<String, Integer> envIds = new HashMap<>();
        for (EnvFlagGroup group : FlagGroups.defaultEnvironmentGroups()) {
            envIds.merge(group.getId(), 1, Integer::sum);
        }
        envIds.forEach((id, count) -> assertEquals(1, count, "duplicate creature group id: " + id));

        Map<String, Integer> priIds = new HashMap<>();
        for (PriFlagGroup group : FlagGroups.defaultPrivilegeGroups()) {
            priIds.merge(group.getId(), 1, Integer::sum);
        }
        priIds.forEach((id, count) -> assertEquals(1, count, "duplicate player group id: " + id));
    }

    private static void assertCoveredExactlyOnce(List<? extends Flag> activeFlags,
                                                 List<? extends FlagGroup<?>> groups) {
        Map<Flag, Integer> counts = new HashMap<>();
        for (FlagGroup<?> group : groups) {
            for (Flag flag : group.getFlags()) {
                counts.merge(flag, 1, Integer::sum);
            }
        }
        for (Flag flag : activeFlags) {
            assertEquals(1, counts.getOrDefault(flag, 0),
                    "flag '" + flag.getFlagName() + "' must be in exactly one group");
        }
        assertEquals(activeFlags.size(), counts.size(),
                "a group contains a flag that is not active (likely a legacy alias)");
    }

    private static Map<EnvFlag, Integer> countGroups(List<EnvFlagGroup> groups) {
        Map<EnvFlag, Integer> counts = new HashMap<>();
        for (EnvFlagGroup group : groups) {
            for (EnvFlag flag : group.getFlags()) {
                counts.merge(flag, 1, Integer::sum);
            }
        }
        return counts;
    }
}
