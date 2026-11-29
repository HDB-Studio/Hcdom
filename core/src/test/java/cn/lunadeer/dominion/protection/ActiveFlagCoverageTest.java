package cn.lunadeer.dominion.protection;

import cn.lunadeer.dominion.api.dtos.flag.Flag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.configuration.permission.PermissionCategory;
import cn.lunadeer.dominion.configuration.permission.PermissionConfigLoader;
import cn.lunadeer.dominion.configuration.permission.PermissionGroup;
import cn.lunadeer.dominion.configuration.permission.PermissionOption;
import cn.lunadeer.dominion.configuration.permission.PermissionSchema;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the permission menu against shipping an enabled switch that nothing reads.
 */
class ActiveFlagCoverageTest {

    /** Switches enforced in commands or the menu instead of a protection listener. */
    private static final Set<String> COMMAND_OR_UI_ONLY = Set.of(
            "admin", "fly", "rename_dominion", "resize", "show_border", "teleport");

    @Test
    void everyEnabledPresetSwitchHasARuntimeReader() throws Exception {
        PermissionSchema schema = bundledSchema();
        String sources = readMainSources();
        Map<Flag, Set<String>> constantNames = constantNames();

        List<String> missing = new ArrayList<>();
        for (PermissionCategory category : schema.categories()) {
            for (PermissionGroup group : category.groups()) {
                for (PermissionOption option : group.options()) {
                    if (!option.enabled() || COMMAND_OR_UI_ONLY.contains(option.id())) continue;
                    Flag flag = findFlag(option.id());
                    assertNotNull(flag, option.id());
                    Set<String> names = constantNames.getOrDefault(flag, Set.of());
                    boolean referenced = names.stream()
                            .anyMatch(name -> sources.contains("Flags." + name));
                    if (!referenced) {
                        missing.add(option.id());
                    }
                }
            }
        }
        assertTrue(missing.isEmpty(), "enabled switches without a runtime reader: " + missing);
    }

    @Test
    void everyEnabledGuestSwitchHasARuntimeReader() throws Exception {
        PermissionSchema schema = bundledSchema();
        String sources = readMainSources();
        Map<Flag, Set<String>> constantNames = constantNames();

        List<String> missing = new ArrayList<>();
        for (PermissionCategory category : schema.categories()) {
            if (category.flagType() != PermissionCategory.FlagType.PRIVILEGE) continue;
            for (PermissionGroup group : category.groups()) {
                for (PermissionOption option : group.options()) {
                    if (!option.enabled() || COMMAND_OR_UI_ONLY.contains(option.id())) continue;
                    Flag flag = findFlag(option.id());
                    assertNotNull(flag, option.id());
                    boolean referenced = constantNames.getOrDefault(flag, Set.of()).stream()
                            .anyMatch(name -> sources.contains("Flags." + name));
                    if (!referenced) {
                        missing.add(option.id());
                    }
                }
            }
        }
        assertTrue(missing.isEmpty(), "guest switches without a runtime reader: " + missing);
    }

    @Test
    void everyActiveGuestSwitchIsListedInTheBundledPreset() throws Exception {
        PermissionSchema schema = bundledSchema();
        Set<String> listed = new HashSet<>();
        for (PermissionCategory category : schema.categories()) {
            if (category.flagType() != PermissionCategory.FlagType.PRIVILEGE) continue;
            for (PermissionGroup group : category.groups()) {
                for (PermissionOption option : group.options()) {
                    listed.add(option.id());
                }
            }
        }
        List<String> missing = Flags.getActivePriFlags().stream()
                .map(Flag::getFlagName)
                .filter(id -> !listed.contains(id))
                .toList();
        assertTrue(missing.isEmpty(), "guest switches missing from permissions.yml: " + missing);
    }

    private static Flag findFlag(String id) {
        for (Flag flag : Flags.getActiveFlags()) {
            if (flag.getFlagName().equals(id)) return flag;
        }
        return null;
    }

    private static Map<Flag, Set<String>> constantNames() throws Exception {
        Map<Flag, Set<String>> names = new HashMap<>();
        for (Field field : Flags.class.getDeclaredFields()) {
            if (!Flag.class.isAssignableFrom(field.getType())) continue;
            field.setAccessible(true);
            Object value = field.get(null);
            if (!(value instanceof Flag flag)) continue;
            Flag target = Flags.resolveReadFlag(flag);
            names.computeIfAbsent(target, ignored -> new HashSet<>()).add(field.getName());
        }
        return names;
    }

    private static String readMainSources() throws Exception {
        StringBuilder builder = new StringBuilder();
        for (Path root : List.of(Path.of("src/main/java"),
                Path.of("../versions/v26_2/src/main/java"))) {
            if (!Files.isDirectory(root)) continue;
            try (Stream<Path> files = Files.walk(root)) {
                files.filter(path -> path.toString().endsWith(".java"))
                        .sorted()
                        .forEach(path -> {
                            try {
                                builder.append(Files.readString(path, StandardCharsets.UTF_8)).append('\n');
                            } catch (java.io.IOException exception) {
                                throw new UncheckedIOException(exception);
                            }
                        });
            }
        }
        return builder.toString();
    }

    private static PermissionSchema bundledSchema() throws Exception {
        try (InputStream stream = ActiveFlagCoverageTest.class.getResourceAsStream("/permissions.yml")) {
            assertNotNull(stream, "bundled permissions.yml");
            return PermissionConfigLoader.parse(YamlConfiguration.loadConfiguration(
                    new InputStreamReader(stream, StandardCharsets.UTF_8)));
        }
    }
}
