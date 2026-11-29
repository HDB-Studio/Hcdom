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
import static org.junit.jupiter.api.Assertions.assertNull;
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
        assertFalse(schema.option(Flags.MONSTER_DAMAGE.getFlagName()).enabled());
        assertNull(schema.option(Flags.HANGING_ENTITY_MOB_DAMAGE.getFlagName()));
        assertFalse(schema.option(Flags.ENDER_MAN_PICKUP_BLOCK.getFlagName()).defaultValue());
        assertTrue(schema.option(Flags.MOB_TRAMPLE.getFlagName()).defaultValue());
        assertTrue(schema.option(Flags.BURN_BLOCK.getFlagName()).defaultValue());
        assertTrue(schema.option(Flags.FLOW_IN_WATER.getFlagName()).defaultValue());
        assertTrue(schema.option(Flags.GRAVITY_BLOCK.getFlagName()).defaultValue());
        assertTrue(schema.option(Flags.POTION.getFlagName()).defaultValue(),
                "potions are allowed by default; the boundary switch is the protection");
        // gravity_block drives the implemented border barrier, so it stays reachable.
        assertTrue(schema.option(Flags.GRAVITY_BLOCK.getFlagName()).enabled());
        // The preset intentionally keeps show_border hidden: when the flag is disabled the
        // crossing ring is always shown, which is the product decision for this server.
        assertFalse(schema.option(Flags.SHOW_BORDER.getFlagName()).enabled());

        Map<String, Boolean> mechanicDefaults = new LinkedHashMap<>();
        mechanicDefaults.put(Flags.BUTTON_PROJECTILE.getFlagName(), false);
        mechanicDefaults.put(Flags.TARGET_PROJECTILE.getFlagName(), false);
        mechanicDefaults.put(Flags.MOB_BREAK_CROPS.getFlagName(), false);
        mechanicDefaults.put(Flags.COPPER_GOLEM_CHEST.getFlagName(), false);
        mechanicDefaults.put(Flags.ALLAY_PICKUP_ITEM.getFlagName(), false);
        mechanicDefaults.put(Flags.BREEZE_SHOOT_WIND_CHARGE.getFlagName(), false);
        mechanicDefaults.put(Flags.BREEZE_WIND_CHARGE_INTERACT.getFlagName(), true);
        mechanicDefaults.put(Flags.WIND_CHARGE_INTERACT.getFlagName(), true);
        mechanicDefaults.put(Flags.SILVERFISH_INFEST_BLOCK.getFlagName(), false);
        mechanicDefaults.put(Flags.RAVAGER_BREAK_BLOCK.getFlagName(), false);
        mechanicDefaults.put(Flags.MOB_PROJECTILE.getFlagName(), false);
        mechanicDefaults.put(Flags.EVOKER_FANGS_DAMAGE.getFlagName(), false);
        mechanicDefaults.put(Flags.WARDEN_SONIC_BOOM_DAMAGE.getFlagName(), false);
        mechanicDefaults.put(Flags.GUARDIAN_LASER_DAMAGE.getFlagName(), false);
        mechanicDefaults.put(Flags.OMINOUS_SPAWN.getFlagName(), true);
        mechanicDefaults.forEach((id, expected) -> {
            PermissionOption option = schema.option(id);
            assertNotNull(option, id);
            assertEquals(expected, option.defaultValue(), id);
            assertTrue(option.enabled(), id);
        });
    }

    @Test
    void bundledPresetHidesSwitchesThatAreNotImplementedYet() throws Exception {
        PermissionSchema schema = loadBundledTemplate();
        for (String id : List.of("place_flower_pot_content", "break_flower_pot_content",
                "item_frame_interactive", "projectile_charge", "cushion_place", "cushion_break",
                "cushion_mob_damage", "cushion_environment_break")) {
            PermissionOption option = schema.option(id);
            assertNotNull(option, id);
            assertFalse(option.enabled(), id + " must stay hidden until implemented");
        }
    }

    @Test
    void portalOptionExposesConfigurableMessages() throws Exception {
        PermissionSchema schema = loadBundledTemplate();

        PermissionOption option = schema.option(Flags.NETHER_PORTAL_CREATE.getFlagName());
        assertNotNull(option);
        assertEquals("&c传送被阻止", option.message("title"));
        assertEquals("&e目标锚点有领地阻擋", option.message("subtitle"));
        assertEquals("&c传送锚点错误", option.message("kick"));
    }

    @Test
    void bundledWindChargeOptionsUseTheRealMaterial() throws Exception {
        PermissionSchema schema = loadBundledTemplate();
        for (String id : List.of("breeze_shoot_wind_charge", "breeze_wind_charge_interact",
                "wind_charge_interact", "wind_charge_launch", "wind_charge_hit",
                "wind_charge_explode")) {
            PermissionOption option = schema.option(id);
            assertNotNull(option, id);
            assertEquals("WIND_CHARGE", option.material().toUpperCase(java.util.Locale.ROOT), id);
            assertEquals("minecraft:items/item/wind_charge", option.icon(), id);
        }
    }

    @Test
    void bundledPresetKeepsTeleportAndNetherPortalSwitchHidden() throws Exception {
        PermissionSchema schema = loadBundledTemplate();

        // Product decision for this server preset: teleport stays hidden and is treated as
        // "not restricted" at runtime (see TeleportManager).
        assertFalse(schema.option(Flags.TELEPORT.getFlagName()).enabled());
        assertTrue(schema.option(Flags.TELEPORT.getFlagName()).defaultValue());

        // Product decision for this server preset: the portal switch is implemented but stays
        // hidden and off, matching the server data file.
        PermissionOption portal = schema.option(Flags.NETHER_PORTAL_CREATE.getFlagName());
        assertFalse(portal.enabled());
        assertFalse(portal.defaultValue());
    }

    @Test
    void bundledPresetEnablesPressurePlateSwitches() throws Exception {
        PermissionSchema schema = loadBundledTemplate();
        for (String id : List.of("trig_pressure_proj", "trig_pressure_mob", "trig_pressure_drop")) {
            PermissionOption option = schema.option(id);
            assertNotNull(option, id);
            assertTrue(option.enabled(), id + " must be enabled by the preset");
            assertTrue(option.defaultValue(), id + " must default to allow");
        }
    }

    @Test
    void bundledPresetHasNoIgnoredOptionFields() throws Exception {
        List<String> unknown = PermissionConfigValidator.collectUnknownOptionFields(loadBundledYaml());

        assertEquals(List.of(), unknown, "the preset must not contain fields the loader silently ignores");
    }

    @Test
    void defaultDefinitionsStayAvailableAsALegacyFallback() {
        assertNotNull(FlagGroups.defaultEnvironmentGroups());
        assertNotNull(FlagGroups.defaultPrivilegeGroups());
    }

    private static PermissionSchema loadBundledTemplate() throws Exception {
        return PermissionConfigLoader.parse(loadBundledYaml());
    }

    private static YamlConfiguration loadBundledYaml() throws Exception {
        try (InputStream stream = PermissionConfigTemplateTest.class.getResourceAsStream("/permissions.yml")) {
            assertNotNull(stream, "bundled permissions.yml resource");
            return YamlConfiguration.loadConfiguration(
                    new InputStreamReader(stream, StandardCharsets.UTF_8));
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
