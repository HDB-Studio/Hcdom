package cn.lunadeer.dominion.configuration.permission;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlagGroup;
import cn.lunadeer.dominion.api.dtos.flag.FlagGroups;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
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

    @Test
    void legacyFireChargePlaceholderKeepsTheDeclaredMaterial() {
        Material declared = Flags.ANIMAL_SPAWN.getMaterial();
        try {
            PermissionConfigApplier.apply(schemaWithMaterial("FIRE_CHARGE"));

            assertEquals(declared, Flags.ANIMAL_SPAWN.getMaterial(),
                    "an old FIRE_CHARGE placeholder must not replace the flag's real item");
        } finally {
            Flags.ANIMAL_SPAWN.setMaterial(declared.name());
        }
    }

    @Test
    void fireChargeDeclaredFlagStillAcceptsTheConfiguredMaterial() {
        PriFlag flag = Flags.FIREBALL_LAUNCH;
        Material declared = flag.getMaterial();
        try {
            PermissionConfigApplier.apply(privilegeSchemaWithMaterial(flag, "FIRE_CHARGE"));

            assertEquals(Material.FIRE_CHARGE, flag.getMaterial(),
                    "a flag that really declares FIRE_CHARGE must keep accepting the configured value");
        } finally {
            flag.setMaterial(declared.name());
        }
    }

    @Test
    void invalidMaterialKeepsTheDeclaredMaterial() {
        Material declared = Flags.ANIMAL_SPAWN.getMaterial();
        try {
            PermissionConfigApplier.apply(schemaWithMaterial("NOT_A_REAL_MATERIAL"));

            assertEquals(declared, Flags.ANIMAL_SPAWN.getMaterial(),
                    "an unknown material must not clear or replace the flag's item");
        } finally {
            Flags.ANIMAL_SPAWN.setMaterial(declared.name());
        }
    }

    @Test
    void windChargePlaceholderKeepsTheIconDeclaredInTheFile() {
        Material declared = Flags.ANIMAL_SPAWN.getMaterial();
        String declaredIcon = Flags.ANIMAL_SPAWN.getIcon();
        try {
            PermissionConfigApplier.apply(schemaWithMaterial("FIRE_CHARGE",
                    "minecraft:items/item/wind_charge"));

            assertEquals(declared, Flags.ANIMAL_SPAWN.getMaterial());
            assertEquals("minecraft:items/item/wind_charge", Flags.ANIMAL_SPAWN.getIcon(),
                    "the sprite path is still applied even when the material placeholder is ignored");
        } finally {
            Flags.ANIMAL_SPAWN.setMaterial(declared.name());
            Flags.ANIMAL_SPAWN.setIcon(declaredIcon);
        }
    }

    @Test
    void flagsRemovedFromTheSchemaReturnToTheirDeclaredState() {
        String declaredName = Flags.ANIMAL_SPAWN.getDisplayName();
        boolean declaredDefault = Flags.ANIMAL_SPAWN.getDefaultValue();
        boolean declaredEnable = Flags.ANIMAL_SPAWN.getEnable();

        PermissionConfigApplier.apply(schema());
        assertEquals("Configured Spawn", Flags.ANIMAL_SPAWN.getDisplayName());
        assertFalse(Flags.ANIMAL_SPAWN.getDefaultValue());

        PermissionSchema withoutAnimalSpawn = new PermissionSchema(1, PermissionValueType.BOOLEAN,
                Map.of(PermissionValueType.BOOLEAN, new PermissionValueType(
                        PermissionValueType.BOOLEAN, "toggle", List.of("true", "false"))),
                List.of());

        PermissionConfigApplier.apply(withoutAnimalSpawn);

        assertEquals(declaredName, Flags.ANIMAL_SPAWN.getDisplayName(),
                "an option removed from the file must not keep its previous display name");
        assertEquals(declaredDefault, Flags.ANIMAL_SPAWN.getDefaultValue());
        assertEquals(declaredEnable, Flags.ANIMAL_SPAWN.getEnable());
    }

    private static PermissionSchema schema() {
        return schemaWithMaterial(Material.WHEAT.name());
    }

    private static PermissionSchema schemaWithMaterial(String material) {
        return schemaWithMaterial(material, null);
    }

    private static PermissionSchema schemaWithMaterial(String material, String icon) {
        PermissionValueType booleanType = new PermissionValueType(
                PermissionValueType.BOOLEAN, "toggle", List.of("true", "false"));
        PermissionOption option = new PermissionOption(
                Flags.ANIMAL_SPAWN.getFlagName(),
                "Configured Spawn",
                "Configured description.",
                PermissionValueType.BOOLEAN,
                false,
                true,
                material,
                icon,
                Map.of()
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

    private static PermissionSchema privilegeSchemaWithMaterial(PriFlag flag, String material) {
        PermissionValueType booleanType = new PermissionValueType(
                PermissionValueType.BOOLEAN, "toggle", List.of("true", "false"));
        PermissionOption option = new PermissionOption(
                flag.getFlagName(),
                "Configured Combat",
                "Configured combat flag.",
                PermissionValueType.BOOLEAN,
                false,
                true,
                material,
                null,
                Map.of()
        );
        PermissionGroup group = new PermissionGroup(
                "configured-combat",
                "Configured Combat Group",
                "Configured combat group.",
                Material.FIRE_CHARGE.name(),
                null,
                List.of(option)
        );
        PermissionCategory category = new PermissionCategory(
                "privilege",
                PermissionCategory.FlagType.PRIVILEGE,
                "Privilege",
                "Privilege flags.",
                null,
                List.of(group)
        );
        return new PermissionSchema(1, PermissionValueType.BOOLEAN,
                Map.of(PermissionValueType.BOOLEAN, booleanType), List.of(category));
    }
}
