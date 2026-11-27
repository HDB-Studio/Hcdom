package cn.lunadeer.dominion.configuration;

import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.api.dtos.flag.Flag;
import cn.lunadeer.dominion.api.dtos.flag.FlagGroups;
import cn.lunadeer.dominion.api.dtos.flag.EnvFlagGroup;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlagConfigurationMigrationTest {

    @ParameterizedTest
    @ValueSource(ints = {1, 5})
    void netherPortalDefinitionDefaultsToProtectionAndPreservesConfiguredValues(int schemaVersion) throws Exception {
        Map<Flag, Boolean> oldDefaults = new HashMap<>();
        Map<Flag, Boolean> oldEnables = new HashMap<>();
        for (Flag flag : Flags.getActiveFlags()) {
            oldDefaults.put(flag, flag.getDefaultValue());
            oldEnables.put(flag, flag.getEnable());
        }
        try {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.set("schema-version", schemaVersion);
            for (Flag flag : List.of(Flags.PLACE, Flags.IGNITE, Flags.TELEPORT)) {
                yaml.set(flag.getConfigurationDefaultKey(), true);
                yaml.set(flag.getConfigurationEnableKey(), false);
            }

            FlagConfiguration.reconcileFlagDefinitions(yaml, schemaVersion < 5);

            String defaultKey = Flags.NETHER_PORTAL_CREATE.getConfigurationDefaultKey();
            String enableKey = Flags.NETHER_PORTAL_CREATE.getConfigurationEnableKey();
            assertTrue(yaml.contains(defaultKey));
            assertFalse(yaml.getBoolean(defaultKey));
            assertTrue(yaml.getBoolean(enableKey));
            assertFalse(Flags.NETHER_PORTAL_CREATE.getDefaultValue());
            assertTrue(Flags.NETHER_PORTAL_CREATE.getEnable());

            yaml.set(defaultKey, true);
            yaml.set(enableKey, false);
            yaml.set("schema-version", 5);
            YamlConfiguration reloaded = new YamlConfiguration();
            reloaded.loadFromString(yaml.saveToString());
            FlagConfiguration.reconcileFlagDefinitions(reloaded, false);

            assertTrue(reloaded.getBoolean(defaultKey));
            assertFalse(reloaded.getBoolean(enableKey));
            assertTrue(Flags.NETHER_PORTAL_CREATE.getDefaultValue());
            assertFalse(Flags.NETHER_PORTAL_CREATE.getEnable());
            String firstReload = reloaded.saveToString();
            FlagConfiguration.reconcileFlagDefinitions(reloaded, false);
            assertEquals(firstReload, reloaded.saveToString());
        } finally {
            oldDefaults.forEach(Flag::setDefaultValue);
            oldEnables.forEach(Flag::setEnable);
        }
    }

    @Test
    void splitDefinitionInheritsLegacyDefaultAndEnableOnlyOnce() {
        boolean oldDefault = Flags.MONSTER_SPAWN_EGG.getDefaultValue();
        boolean oldEnable = Flags.MONSTER_SPAWN_EGG.getEnable();
        // reconcileFlagDefinitions mutates every active flag, including the legacy source.
        boolean sourceDefault = Flags.MONSTER_SPAWN.getDefaultValue();
        boolean sourceEnable = Flags.MONSTER_SPAWN.getEnable();
        try {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.set(Flags.MONSTER_SPAWN.getConfigurationDefaultKey(), false);
            yaml.set(Flags.MONSTER_SPAWN.getConfigurationEnableKey(), false);

            FlagConfiguration.reconcileFlagDefinitions(yaml, true);
            assertFalse(yaml.getBoolean(Flags.MONSTER_SPAWN_EGG.getConfigurationDefaultKey()));
            assertFalse(yaml.getBoolean(Flags.MONSTER_SPAWN_EGG.getConfigurationEnableKey()));

            yaml.set(Flags.MONSTER_SPAWN_EGG.getConfigurationDefaultKey(), true);
            yaml.set(Flags.MONSTER_SPAWN_EGG.getConfigurationEnableKey(), true);
            FlagConfiguration.reconcileFlagDefinitions(yaml, true);
            assertTrue(Flags.MONSTER_SPAWN_EGG.getDefaultValue());
            assertTrue(Flags.MONSTER_SPAWN_EGG.getEnable());
        } finally {
            Flags.MONSTER_SPAWN_EGG.setDefaultValue(oldDefault);
            Flags.MONSTER_SPAWN_EGG.setEnable(oldEnable);
            Flags.MONSTER_SPAWN.setDefaultValue(sourceDefault);
            Flags.MONSTER_SPAWN.setEnable(sourceEnable);
        }
    }

    @Test
    void containerSplitDefinitionsInheritTheirFormerCoarseFlags() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set(Flags.CONTAINER.getConfigurationDefaultKey(), false);
        yaml.set(Flags.CONTAINER.getConfigurationEnableKey(), false);
        yaml.set(Flags.HOPPER.getConfigurationDefaultKey(), true);
        yaml.set(Flags.HOPPER.getConfigurationEnableKey(), false);

        FlagConfiguration.reconcileFlagDefinitions(yaml, true);

        assertFalse(yaml.getBoolean(Flags.CHEST.getConfigurationDefaultKey()));
        assertFalse(yaml.getBoolean(Flags.BARREL.getConfigurationDefaultKey()));
        assertFalse(yaml.getBoolean(Flags.SHULKER_BOX.getConfigurationDefaultKey()));
        assertTrue(yaml.getBoolean(Flags.DROPPER.getConfigurationDefaultKey()));
        assertTrue(yaml.getBoolean(Flags.FLOWER_POT.getConfigurationDefaultKey()));
        assertFalse(yaml.getBoolean(Flags.CHEST.getConfigurationEnableKey()));
        assertFalse(yaml.getBoolean(Flags.DROPPER.getConfigurationEnableKey()));
    }

    @Test
    void burnEntitySplitPrefersIntermediateFlagAndFallsBackToHistoricalBurn() {
        YamlConfiguration current = new YamlConfiguration();
        current.set(Flags.BURN_ENTITY.getConfigurationDefaultKey(), true);
        current.set(Flags.BURN_ENTITY.getConfigurationEnableKey(), false);
        current.set(Flags.BURN.getConfigurationDefaultKey(), false);
        current.set(Flags.BURN.getConfigurationEnableKey(), true);

        FlagConfiguration.reconcileFlagDefinitions(current, true);

        assertTrue(current.getBoolean(Flags.BURN_ENTITY_FIRE.getConfigurationDefaultKey()));
        assertFalse(current.getBoolean(Flags.BURN_ENTITY_FIRE.getConfigurationEnableKey()));
        assertTrue(current.getBoolean(Flags.BURN_ENTITY_LAVA.getConfigurationDefaultKey()));
        assertFalse(current.getBoolean(Flags.BURN_ENTITY_LAVA.getConfigurationEnableKey()));

        YamlConfiguration historical = new YamlConfiguration();
        historical.set(Flags.BURN.getConfigurationDefaultKey(), false);
        historical.set(Flags.BURN.getConfigurationEnableKey(), true);

        FlagConfiguration.reconcileFlagDefinitions(historical, true);

        assertFalse(historical.getBoolean(Flags.BURN_ENTITY_FIRE.getConfigurationDefaultKey()));
        assertTrue(historical.getBoolean(Flags.BURN_ENTITY_FIRE.getConfigurationEnableKey()));
        assertFalse(historical.getBoolean(Flags.BURN_ENTITY_LAVA.getConfigurationDefaultKey()));
        assertTrue(historical.getBoolean(Flags.BURN_ENTITY_LAVA.getConfigurationEnableKey()));
    }

    @Test
    void flagsConfigurationStoresGroupStructureAndMaterial() {
        YamlConfiguration yaml = new YamlConfiguration();
        FlagGroups.replaceConfiguredGroups(
                FlagGroups.defaultEnvironmentGroups(),
                FlagGroups.defaultPrivilegeGroups()
        );

        FlagConfiguration.writeConfiguredFlagGroups(yaml);

        String path = "groups.environment.spawning";
        assertNull(yaml.get(path + ".display-name"));
        assertNull(yaml.get(path + ".description"));
        assertTrue(yaml.isString(path + ".material"));
        assertTrue(yaml.isList(path + ".flags"));
    }

    @Test
    void schemaFiveConfiguredGroupsAreLoadedWithoutDefaultGroupReplacement() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("schema-version", 5);
        yaml.set("groups.privilege.custom.material", Material.PAPER.name());
        yaml.set("groups.privilege.custom.flags", List.of("cake"));

        invokeLoadConfiguredFlagGroups(yaml);
        try {
            assertEquals("custom", FlagGroups.getPriFlagGroup("custom").getId());
            assertNull(FlagGroups.getPriFlagGroup("storage"));
            assertNull(FlagGroups.getEnvFlagGroup("spawning"));
        } finally {
            FlagGroups.replaceConfiguredGroups(
                    FlagGroups.defaultEnvironmentGroups(),
                    FlagGroups.defaultPrivilegeGroups()
            );
        }
    }

    private void invokeLoadConfiguredFlagGroups(YamlConfiguration yaml) throws Exception {
        var method = FlagConfiguration.class.getDeclaredMethod("loadConfiguredFlagGroups", YamlConfiguration.class);
        method.setAccessible(true);
        method.invoke(null, yaml);
    }

    private record MaterialState(String material, String icon) {
    }
}
