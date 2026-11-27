package cn.lunadeer.dominion.configuration.permission;

import cn.lunadeer.dominion.api.dtos.flag.Flag;
import cn.lunadeer.dominion.api.dtos.flag.FlagGroup;
import cn.lunadeer.dominion.api.dtos.flag.FlagGroups;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PermissionConfigTemplateTest {

    @Test
    void bundledTemplateCoversEveryActiveFlagExactlyOnce() throws Exception {
        PermissionSchema schema = loadBundledTemplate();

        Set<String> expected = new LinkedHashSet<>();
        Flags.getActiveFlags().forEach(flag -> expected.add(flag.getFlagName()));
        Set<String> actual = new LinkedHashSet<>();
        schema.options().forEach(option -> actual.add(option.id()));

        assertEquals(expected, actual);
        assertEquals(expected.size(), schema.options().size());
    }

    @Test
    void templateGroupsMatchTheBuiltInUiLayout() throws Exception {
        PermissionSchema schema = loadBundledTemplate();

        assertEquals(List.of("environment", "privilege"),
                schema.categories().stream().map(PermissionCategory::id).toList());
        assertEquals(groupLayout(FlagGroups.defaultEnvironmentGroups()),
                schemaGroupLayout(schema, PermissionCategory.FlagType.ENVIRONMENT));
        assertEquals(groupLayout(FlagGroups.defaultPrivilegeGroups()),
                schemaGroupLayout(schema, PermissionCategory.FlagType.PRIVILEGE));
    }

    @Test
    void templatePresetsMatchTheDeclaredDefaults() throws Exception {
        PermissionSchema schema = loadBundledTemplate();

        assertTrue(schema.option(Flags.MONSTER_SPAWN.getFlagName()).defaultValue());
        assertTrue(schema.option(Flags.ENDER_MAN_SPAWN.getFlagName()).defaultValue());
        assertFalse(schema.option(Flags.TNT_EXPLODE.getFlagName()).defaultValue());
        assertTrue(schema.option(Flags.MOVE.getFlagName()).defaultValue());
        assertTrue(schema.option(Flags.PICK_UP.getFlagName()).defaultValue());
        assertFalse(schema.option(Flags.PVP.getFlagName()).defaultValue());
        schema.options().forEach(option -> assertTrue(schema.valueType(option.type()).isBoolean()));
        // The bundled preset intentionally disables a few flags and enables some others.
        assertFalse(schema.option(Flags.ALLAY_PICKUP_ITEM.getFlagName()).enabled());
        assertFalse(schema.option(Flags.HANGING_ENTITY_MOB_DAMAGE.getFlagName()).enabled());
        assertFalse(schema.option(Flags.ENDER_MAN_PICKUP_BLOCK.getFlagName()).defaultValue());
        assertTrue(schema.option(Flags.MOB_TRAMPLE.getFlagName()).defaultValue());
        assertTrue(schema.option(Flags.BURN_BLOCK.getFlagName()).defaultValue());
        assertTrue(schema.option(Flags.FLOW_IN_WATER.getFlagName()).defaultValue());
        assertTrue(schema.option(Flags.GRAVITY_BLOCK.getFlagName()).defaultValue());
        assertFalse(schema.option(Flags.GRAVITY_BLOCK.getFlagName()).enabled());
        assertFalse(schema.option(Flags.SHOW_BORDER.getFlagName()).enabled());
    }

    @Test
    void defaultDefinitionsStayAvailableAsALegacyFallback() {
        assertNotNull(FlagGroups.defaultEnvironmentGroups());
        assertNotNull(FlagGroups.defaultPrivilegeGroups());
    }

    private static PermissionSchema loadBundledTemplate() throws Exception {
        try (InputStream stream = PermissionConfigTemplateTest.class.getResourceAsStream("/permissions.yml")) {
            assertNotNull(stream, "bundled permissions.yml resource");
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(
                    new InputStreamReader(stream, StandardCharsets.UTF_8));
            return PermissionConfigLoader.parse(yaml);
        }
    }

    private static Map<String, List<String>> groupLayout(List<? extends FlagGroup<?>> groups) {
        Map<String, List<String>> layout = new LinkedHashMap<>();
        for (FlagGroup<?> group : groups) {
            layout.put(group.getId(), group.getFlags().stream().map(Flag::getFlagName).toList());
        }
        return layout;
    }

    private static Map<String, List<String>> schemaGroupLayout(PermissionSchema schema,
                                                               PermissionCategory.FlagType type) {
        Map<String, List<String>> layout = new LinkedHashMap<>();
        for (PermissionCategory category : schema.categories()) {
            if (category.flagType() != type) {
                continue;
            }
            for (PermissionGroup group : category.groups()) {
                layout.put(group.id(), group.options().stream().map(PermissionOption::id).toList());
            }
        }
        return layout;
    }
}
