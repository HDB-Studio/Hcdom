package cn.lunadeer.dominion.configuration.permission;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flag;
import cn.lunadeer.dominion.api.dtos.flag.FlagGroups;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PermissionNodeServiceTest {

    @BeforeEach
    void loadDefaultGroups() {
        FlagGroups.replaceConfiguredGroups(
                FlagGroups.defaultEnvironmentGroups(),
                FlagGroups.defaultPrivilegeGroups());
    }

    @AfterEach
    void restoreDefaultGroups() {
        FlagGroups.replaceConfiguredGroups(
                FlagGroups.defaultEnvironmentGroups(),
                FlagGroups.defaultPrivilegeGroups());
    }

    @Test
    void resolvesEveryActiveFlagExactlyAndCaseInsensitively() {
        for (Flag flag : Flags.getActiveFlags()) {
            assertEquals(flag, PermissionNodeService.resolve(flag.getFlagName()));
            assertEquals(flag, PermissionNodeService.resolve(" " + flag.getFlagName() + " "));
            assertEquals(flag, PermissionNodeService.resolve(flag.getFlagName().toUpperCase(Locale.ROOT)));
        }
    }

    @Test
    void rejectsLegacyAliasesAndUnknownIds() {
        assertNull(PermissionNodeService.resolve("shoot"));
        assertNull(PermissionNodeService.resolve("not_a_flag"));
        assertNull(PermissionNodeService.resolve(""));
        assertTrue(PermissionNodeService.suggestions("wind").contains("wind_charge_launch"));
    }

    @Test
    void infoReportsCategoryAndConfiguredGroup() {
        PermissionNodeService.NodeInfo environment =
                PermissionNodeService.info(Flags.ANIMAL_SPAWN);
        assertEquals("environment", environment.category());
        assertEquals("spawning", environment.groupId());

        PermissionNodeService.NodeInfo privilege = PermissionNodeService.info(Flags.MOVE);
        assertEquals("privilege", privilege.category());
        assertNotNull(privilege.groupId());
    }

    @Test
    void statsCoverEveryActiveFlag() {
        PermissionNodeService.Stats stats = PermissionNodeService.stats();
        int total = Flags.getActiveFlags().size();
        assertEquals(total, stats.total());
        assertEquals(total, stats.visible() + stats.hidden());
        assertEquals(total, stats.environmentTotal() + stats.privilegeTotal());
        assertEquals(stats.hidden(), stats.environmentHidden() + stats.privilegeHidden());
        assertTrue(stats.visible() > 0);
    }

    @Test
    void everyConfiguredOptionIdMatchesTheRuntimeFlag() throws Exception {
        PermissionSchema schema = bundledSchema();
        int options = 0;
        for (PermissionCategory category : schema.categories()) {
            boolean environment = category.flagType() == PermissionCategory.FlagType.ENVIRONMENT;
            for (PermissionGroup group : category.groups()) {
                for (PermissionOption option : group.options()) {
                    options++;
                    Flag flag = PermissionNodeService.resolve(option.id());
                    assertNotNull(flag, option.id());
                    assertEquals(option.id(), flag.getFlagName());
                    assertEquals(environment, flag instanceof EnvFlag, option.id());
                }
            }
        }
        assertEquals(Flags.getActiveFlags().size(), options,
                "the bundled permissions.yml must declare every active flag once");
    }

    @Test
    void sourceIndexAndInfoPointAtTheConfiguredOption(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("permissions.yml");
        try (InputStream stream = getClass().getResourceAsStream("/permissions.yml")) {
            assertNotNull(stream, "bundled permissions.yml");
            Files.copy(stream, file);
        }

        PermissionSchema schema = PermissionConfigLoader.load(file.toFile(), null);
        for (PermissionCategory category : schema.categories()) {
            for (PermissionGroup group : category.groups()) {
                for (PermissionOption option : group.options()) {
                    PermissionSourceIndex.Range range =
                            PermissionSourceIndex.option(option.id()).orElse(null);
                    assertNotNull(range, option.id());
                    Flag flag = PermissionNodeService.resolve(option.id());
                    assertNotNull(flag, option.id());
                    PermissionNodeService.NodeInfo info = PermissionNodeService.info(flag);
                    assertTrue(info.declaredInConfig(), option.id());
                    assertEquals(range, info.range(), option.id());
                }
            }
        }
    }

    @Test
    void completableNodesFilterByPrefixAndStayEditable(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("permissions.yml");
        try (InputStream stream = getClass().getResourceAsStream("/permissions.yml")) {
            assertNotNull(stream, "bundled permissions.yml");
            Files.copy(stream, file);
        }
        PermissionConfigLoader.load(file.toFile(), null);

        java.util.List<String> wind = PermissionNodeService.completableNodes("wind_charge");
        assertFalse(wind.isEmpty());
        assertTrue(wind.contains("wind_charge_launch"));
        assertTrue(wind.stream().allMatch(id -> id.startsWith("wind_charge")));
        assertFalse(wind.contains("monster_spawn"));

        assertTrue(PermissionNodeService.completableNodes("WIND_CHARGE").contains("wind_charge_launch"));
        assertTrue(PermissionNodeService.completableNodes("").size() >= wind.size());
        assertTrue(PermissionNodeService.completableNodes("no_such_prefix").isEmpty());
    }

    private static PermissionSchema bundledSchema() throws Exception {
        try (InputStream stream = PermissionNodeServiceTest.class.getResourceAsStream("/permissions.yml")) {
            assertNotNull(stream, "bundled permissions.yml");
            return PermissionConfigLoader.parse(YamlConfiguration.loadConfiguration(
                    new InputStreamReader(stream, StandardCharsets.UTF_8)));
        }
    }
}
