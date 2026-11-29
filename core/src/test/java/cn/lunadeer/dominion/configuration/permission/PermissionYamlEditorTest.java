package cn.lunadeer.dominion.configuration.permission;

import cn.lunadeer.dominion.api.dtos.flag.Flag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PermissionYamlEditorTest {

    @TempDir
    Path directory;

    @Test
    void replacesDefaultAndKeepsCommentsAndOrder() throws Exception {
        Path file = preset();
        List<String> before = Files.readAllLines(file, StandardCharsets.UTF_8);

        PermissionYamlEditor.Prepared prepared = PermissionYamlEditor.prepare(
                file, "wind_charge_launch", PermissionYamlEditor.Field.DEFAULT, true);
        PermissionYamlEditor.commit(file, prepared);

        List<String> after = Files.readAllLines(file, StandardCharsets.UTF_8);
        assertEquals(before.size(), after.size());
        String text = String.join("\n", after);
        assertTrue(text.contains("# 发射风弹：玩家是否可以发射风弹。"), "comment must survive");
        assertTrue(text.contains("          wind_charge_launch:"));
        assertTrue(prepared.schema().option("wind_charge_launch").defaultValue());
        assertFalse(prepared.schema().option("wind_charge_hit").defaultValue());
    }

    @Test
    void insertsEnabledWhenTheOptionDoesNotDeclareIt() throws Exception {
        Path file = directory.resolve("minimal.yml");
        Files.writeString(file, MINIMAL, StandardCharsets.UTF_8);

        PermissionYamlEditor.Prepared prepared = PermissionYamlEditor.prepare(
                file, "test_flag", PermissionYamlEditor.Field.ENABLED, false);
        assertFalse(prepared.schema().option("test_flag").enabled());
        assertTrue(prepared.lines().contains("            enabled: false"));

        PermissionYamlEditor.commit(file, prepared);
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file.toFile());
        assertFalse(yaml.getBoolean("categories.environment.groups.test-group.options.test_flag.enabled", true));
    }

    @Test
    void reportsUnchangedValueWithoutTouchingTheFile() throws Exception {
        Path file = directory.resolve("minimal.yml");
        Files.writeString(file, MINIMAL, StandardCharsets.UTF_8);
        byte[] before = Files.readAllBytes(file);

        PermissionYamlEditor.Prepared prepared = PermissionYamlEditor.prepare(
                file, "test_flag", PermissionYamlEditor.Field.DEFAULT, true);
        assertTrue(PermissionYamlEditor.isUnchanged(prepared));

        PermissionYamlEditor.commit(file, prepared);
        assertTrue(java.util.Arrays.equals(before, Files.readAllBytes(file)));
    }

    @Test
    void rejectsUnknownOptionAndDuplicateField() throws Exception {
        Path file = directory.resolve("minimal.yml");
        Files.writeString(file, MINIMAL, StandardCharsets.UTF_8);

        assertThrows(PermissionConfigException.class, () -> PermissionYamlEditor.prepare(
                file, "missing_flag", PermissionYamlEditor.Field.DEFAULT, true));

        Path duplicate = directory.resolve("duplicate.yml");
        Files.writeString(duplicate, MINIMAL.replace(
                "            default: true",
                "            default: true\n            default: false"), StandardCharsets.UTF_8);
        assertThrows(PermissionConfigException.class, () -> PermissionYamlEditor.prepare(
                duplicate, "test_flag", PermissionYamlEditor.Field.DEFAULT, true));
    }

    @Test
    void preservesBomAndCrlf() throws Exception {
        Path file = preset();
        String text = Files.readString(file, StandardCharsets.UTF_8).replace("\n", "\r\n");
        Files.write(file, ("\uFEFF" + text).getBytes(StandardCharsets.UTF_8));

        PermissionYamlEditor.Prepared prepared = PermissionYamlEditor.prepare(
                file, "wind_charge_launch", PermissionYamlEditor.Field.DEFAULT, true);
        PermissionYamlEditor.commit(file, prepared);

        byte[] bytes = Files.readAllBytes(file);
        assertEquals((byte) 0xEF, bytes[0]);
        assertEquals((byte) 0xBB, bytes[1]);
        assertEquals((byte) 0xBF, bytes[2]);
        String after = new String(bytes, StandardCharsets.UTF_8).substring(1);
        assertTrue(after.contains("\r\n"));
        assertFalse(after.replace("\r\n", "").contains("\n"));
    }

    @Test
    void abortsWhenTheFileChangedAfterPreparation() throws Exception {
        Path file = preset();
        PermissionYamlEditor.Prepared prepared = PermissionYamlEditor.prepare(
                file, "wind_charge_launch", PermissionYamlEditor.Field.DEFAULT, true);
        Files.writeString(file, Files.readString(file, StandardCharsets.UTF_8) + "\n# external edit\n",
                StandardCharsets.UTF_8);

        assertThrows(java.io.IOException.class, () -> PermissionYamlEditor.commit(file, prepared));
        assertTrue(Files.readString(file, StandardCharsets.UTF_8).contains("# external edit"));
    }

    @ParameterizedTest
    @MethodSource("activeFlags")
    void everyActiveFlagSupportsBothEdits(Flag flag) throws Exception {
        Path file = preset();
        boolean defaultTarget = !flag.getDefaultValue();

        PermissionYamlEditor.Prepared defaultEdit = PermissionYamlEditor.prepare(
                file, flag.getFlagName(), PermissionYamlEditor.Field.DEFAULT, defaultTarget);
        PermissionYamlEditor.commit(file, defaultEdit);
        assertEquals(defaultTarget,
                persisted(file).option(flag.getFlagName()).defaultValue());

        boolean enabledTarget = !flag.getEnable();
        PermissionYamlEditor.Prepared enabledEdit = PermissionYamlEditor.prepare(
                file, flag.getFlagName(), PermissionYamlEditor.Field.ENABLED, enabledTarget);
        PermissionYamlEditor.commit(file, enabledEdit);
        assertEquals(enabledTarget,
                persisted(file).option(flag.getFlagName()).enabled());
    }

    private static PermissionSchema persisted(Path file) {
        return PermissionConfigLoader.parse(YamlConfiguration.loadConfiguration(file.toFile()));
    }

    static Stream<Flag> activeFlags() {
        return Flags.getActiveFlags().stream();
    }

    private Path preset() throws Exception {
        Path file = directory.resolve("permissions.yml");
        try (InputStream stream = getClass().getResourceAsStream("/permissions.yml")) {
            assertNotNull(stream, "bundled permissions.yml");
            Files.copy(stream, file, StandardCopyOption.REPLACE_EXISTING);
        }
        return file;
    }

    private static final String MINIMAL = String.join("\n",
            "schema-version: 1",
            "defaults:",
            "  type: boolean",
            "value-types:",
            "  boolean:",
            "    widget: toggle",
            "    allowed-values: [true, false]",
            "categories:",
            "  environment:",
            "    flag-type: environment",
            "    display-name: Environment",
            "    description: Environment flags.",
            "    groups:",
            "      test-group:",
            "        display-name: Test Group",
            "        description: Test group.",
            "        material: STONE",
            "        options:",
            "          test_flag:",
            "            display-name: Test Flag",
            "            description: A test flag.",
            "            type: boolean",
            "            default: true",
            "            material: LEVER",
            "");
}
