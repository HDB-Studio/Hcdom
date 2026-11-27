package cn.lunadeer.dominion.configuration.permission;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlagGroup;
import cn.lunadeer.dominion.api.dtos.flag.FlagGroups;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.bukkit.Material;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PermissionConfigApplierTest {

    @AfterEach
    void restoreDefaults() {
        FlagGroups.replaceConfiguredGroups(
                FlagGroups.defaultEnvironmentGroups(),
                FlagGroups.defaultPrivilegeGroups()
        );
    }

    @Test
    void appliesSchemaToRuntimeFlagsAndGroups() {
        String oldName = Flags.ANIMAL_SPAWN.getDisplayName();
        String oldDescription = Flags.ANIMAL_SPAWN.getDescription();
        boolean oldDefault = Flags.ANIMAL_SPAWN.getDefaultValue();
        boolean oldEnable = Flags.ANIMAL_SPAWN.getEnable();
        Material oldMaterial = Flags.ANIMAL_SPAWN.getMaterial();
        String oldIcon = Flags.ANIMAL_SPAWN.getIcon();
        try {
            PermissionSchema schema = schema();

            PermissionConfigApplier.apply(schema);

            assertSame(schema, PermissionConfigApplier.currentSchema());
            EnvFlagGroup group = FlagGroups.getEnvFlagGroup("configured-spawn");
            assertNotNull(group);
            assertEquals("Configured Spawn Group", group.getDisplayName());
            assertTrue(group.containsFlag(Flags.ANIMAL_SPAWN));
            assertTrue(FlagGroups.getPriFlagGroups().isEmpty());
            assertEquals("Configured Spawn", Flags.ANIMAL_SPAWN.getDisplayName());
            assertEquals("Configured description.", Flags.ANIMAL_SPAWN.getDescription());
            assertFalse(Flags.ANIMAL_SPAWN.getDefaultValue());
            assertTrue(Flags.ANIMAL_SPAWN.getEnable());
            assertEquals(Material.WHEAT, Flags.ANIMAL_SPAWN.getMaterial());
        } finally {
            Flags.ANIMAL_SPAWN.setDisplayName(oldName);
            Flags.ANIMAL_SPAWN.setDescription(oldDescription);
            Flags.ANIMAL_SPAWN.setDefaultValue(oldDefault);
            Flags.ANIMAL_SPAWN.setEnable(oldEnable);
            Flags.ANIMAL_SPAWN.setMaterial(oldMaterial.name());
            Flags.ANIMAL_SPAWN.setIcon(oldIcon);
        }
    }

    private static PermissionSchema schema() {
        PermissionValueType booleanType = new PermissionValueType(
                PermissionValueType.BOOLEAN, "toggle", List.of("true", "false"));
        PermissionOption option = new PermissionOption(
                Flags.ANIMAL_SPAWN.getFlagName(),
                "Configured Spawn",
                "Configured description.",
                PermissionValueType.BOOLEAN,
                false,
                true,
                Material.WHEAT.name(),
                null
        );
        PermissionGroup group = new PermissionGroup(
                "configured-spawn",
                "Configured Spawn Group",
                "Configured group.",
                Material.SPAWNER.name(),
                null,
                List.of(option)
        );
        PermissionCategory category = new PermissionCategory(
                "environment",
                PermissionCategory.FlagType.ENVIRONMENT,
                "Environment",
                "Environment flags.",
                null,
                List.of(group)
        );
        return new PermissionSchema(1, PermissionValueType.BOOLEAN,
                Map.of(PermissionValueType.BOOLEAN, booleanType), List.of(category));
    }
}
