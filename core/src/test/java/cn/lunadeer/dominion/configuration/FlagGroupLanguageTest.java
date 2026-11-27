package cn.lunadeer.dominion.configuration;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlagGroup;
import cn.lunadeer.dominion.api.dtos.flag.FlagGroups;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlagGroupLanguageTest {

    @AfterEach
    void restoreDefaults() {
        FlagGroups.replaceConfiguredGroups(
                FlagGroups.defaultEnvironmentGroups(),
                FlagGroups.defaultPrivilegeGroups()
        );
    }

    @Test
    void languageTextOverridesRuntimeDefaults() {
        EnvFlagGroup group = new EnvFlagGroup("weather", "Weather", "Default", Material.SUNFLOWER);
        FlagGroups.replaceConfiguredGroups(List.of(group), List.of());
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set(group.getDisplayNameKey(), "天气");
        yaml.set(group.getDescriptionKey(), "控制天气。");

        assertFalse(Language.loadFlagGroupTexts(yaml));
        assertEquals("天气", group.getDisplayName());
        assertEquals("控制天气。", group.getDescription());
    }

    @Test
    void missingLanguageTextIsAddedFromApiDefaults() {
        EnvFlagGroup group = new EnvFlagGroup("weather", "Weather", "Controls weather.", Material.SUNFLOWER);
        FlagGroups.replaceConfiguredGroups(List.of(group), List.of());
        YamlConfiguration yaml = new YamlConfiguration();

        assertTrue(Language.loadFlagGroupTexts(yaml));
        assertEquals("Weather", yaml.getString(group.getDisplayNameKey()));
        assertEquals("Controls weather.", yaml.getString(group.getDescriptionKey()));
    }

    @Test
    void flagLanguageTextOverridesPermissionConfigFallback() {
        String oldName = Flags.ANIMAL_SPAWN.getDisplayName();
        String oldDescription = Flags.ANIMAL_SPAWN.getDescription();
        try {
            // Simulate PermissionConfigApplier writing English fallback text first.
            Flags.ANIMAL_SPAWN.setDisplayName("Animal Spawn");
            Flags.ANIMAL_SPAWN.setDescription("Config fallback description.");
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.set(Flags.ANIMAL_SPAWN.getDisplayNameKey(), "动物生成");
            yaml.set(Flags.ANIMAL_SPAWN.getDescriptionKey(), "语言文件说明。");

            // Other flags have no keys in this in-memory document, so the method
            // also reports that it added fallback keys for them.
            assertTrue(Language.applyFlagTexts(yaml));
            assertEquals("动物生成", Flags.ANIMAL_SPAWN.getDisplayName());
            assertEquals("语言文件说明。", Flags.ANIMAL_SPAWN.getDescription());
        } finally {
            Flags.ANIMAL_SPAWN.setDisplayName(oldName);
            Flags.ANIMAL_SPAWN.setDescription(oldDescription);
        }
    }

    @Test
    void missingFlagLanguageTextFallsBackToConfiguredDefinition() {
        String oldName = Flags.ANIMAL_SPAWN.getDisplayName();
        String oldDescription = Flags.ANIMAL_SPAWN.getDescription();
        try {
            Flags.ANIMAL_SPAWN.setDisplayName("Configured Animal Spawn");
            Flags.ANIMAL_SPAWN.setDescription("Configured description.");
            YamlConfiguration yaml = new YamlConfiguration();

            assertTrue(Language.applyFlagTexts(yaml));
            assertEquals("Configured Animal Spawn", yaml.getString(Flags.ANIMAL_SPAWN.getDisplayNameKey()));
            assertEquals("Configured description.", yaml.getString(Flags.ANIMAL_SPAWN.getDescriptionKey()));
            assertEquals("Configured Animal Spawn", Flags.ANIMAL_SPAWN.getDisplayName());
        } finally {
            Flags.ANIMAL_SPAWN.setDisplayName(oldName);
            Flags.ANIMAL_SPAWN.setDescription(oldDescription);
        }
    }
}
