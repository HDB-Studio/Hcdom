package cn.lunadeer.dominion.configuration.permission;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PermissionConfigValidatorTest {

    private static final String VALID = """
            schema-version: 1
            defaults:
              type: boolean
            value-types:
              boolean:
                widget: toggle
                allowed-values: [true, false]
            categories:
              environment:
                flag-type: environment
                display-name: Environment
                description: Environment flags.
                groups:
                  test-group:
                    display-name: Test Group
                    description: Test group.
                    material: STONE
                    options:
                      test_flag:
                        display-name: Test Flag
                        description: A test flag.
                        type: boolean
                        default: true
                        enabled: true
                        material: LEVER
            """;

    @Test
    void acceptsValidBooleanSchema() {
        PermissionSchema schema = parse(VALID);

        assertEquals(1, schema.schemaVersion());
        assertEquals("boolean", schema.defaultType());
        assertEquals(1, schema.categories().size());
        PermissionOption option = schema.option("test_flag");
        assertTrue(option.defaultValue());
        assertTrue(option.enabled());
        assertEquals("environment", schema.categories().get(0).flagType().id());
    }

    @Test
    void rejectsQuotedBooleanDefault() {
        String yaml = VALID.replace("default: true", "default: \"yes\"");

        PermissionConfigException exception = assertThrows(PermissionConfigException.class,
                () -> parse(yaml));

        assertTrue(exception.getMessage().contains(
                "categories.environment.groups.test-group.options.test_flag.default must be a boolean"));
    }

    @Test
    void rejectsNumericBooleanDefault() {
        String yaml = VALID.replace("default: true", "default: 1");

        PermissionConfigException exception = assertThrows(PermissionConfigException.class,
                () -> parse(yaml));

        assertTrue(exception.getMessage().contains("must be a boolean"));
    }

    @Test
    void rejectsIncompleteBooleanRange() {
        String yaml = VALID.replace("allowed-values: [true, false]", "allowed-values: [true]");

        PermissionConfigException exception = assertThrows(PermissionConfigException.class,
                () -> parse(yaml));

        assertTrue(exception.getMessage().contains("value-types.boolean.allowed-values must be exactly"));
    }

    @Test
    void rejectsDefaultOutsideAllowedValues() {
        String yaml = VALID
                .replace("allowed-values: [true, false]", "allowed-values: [false]")
                .replace("default: true", "default: true");

        PermissionConfigException exception = assertThrows(PermissionConfigException.class,
                () -> parse(yaml));

        assertTrue(exception.getMessage().contains("default true is outside the allowed values"));
    }

    @Test
    void rejectsUnknownType() {
        String yaml = VALID.replace("type: boolean", "type: integer");

        PermissionConfigException exception = assertThrows(PermissionConfigException.class,
                () -> parse(yaml));

        assertTrue(exception.getMessage().contains("type 'integer' is not declared"));
    }

    @Test
    void reportsUnknownOptionFieldsWithoutFailingValidation() {
        String yaml = VALID.replace("material: LEVER",
                "material: LEVER\n"
                + "            stray-block:\n"
                + "              nested: true");
        YamlConfiguration parsed = YamlConfiguration.loadConfiguration(new java.io.StringReader(yaml));

        assertEquals(List.of("categories.environment.groups.test-group.options.test_flag.stray-block"),
                PermissionConfigValidator.collectUnknownOptionFields(parsed));
        // Unknown fields are warnings only; the document itself must still be accepted.
        assertEquals(1, PermissionConfigLoader.parse(parsed).categories().size());
    }

    @Test
    void rejectsDuplicateOptionIdsAcrossGroups() {
        String yaml = """
                schema-version: 1
                defaults:
                  type: boolean
                value-types:
                  boolean:
                    widget: toggle
                    allowed-values: [true, false]
                categories:
                  environment:
                    flag-type: environment
                    display-name: Environment
                    description: Environment flags.
                    groups:
                      test-group:
                        display-name: Test Group
                        description: Test group.
                        material: STONE
                        options:
                          test_flag:
                            display-name: Test Flag
                            description: A test flag.
                            type: boolean
                            default: true
                            enabled: true
                            material: LEVER
                      duplicate-group:
                        display-name: Duplicate Group
                        description: Duplicate group.
                        material: STONE
                        options:
                          test_flag:
                            display-name: Duplicate Flag
                            description: Duplicate flag.
                            type: boolean
                            default: false
                            enabled: true
                            material: LEVER
                """;

        PermissionConfigException exception = assertThrows(PermissionConfigException.class,
                () -> parse(yaml));

        assertTrue(exception.getMessage().contains("duplicates another option id"));
    }

    @Test
    void rejectsReservedGroupId() {
        String yaml = VALID.replace("test-group", "ungrouped");

        PermissionConfigException exception = assertThrows(PermissionConfigException.class,
                () -> parse(yaml));

        assertTrue(exception.getMessage().contains("reserved group id 'ungrouped'"));
    }

    @Test
    void acceptsOptionalMessages() {
        String yaml = VALID.replace("material: LEVER",
                "material: LEVER\n" + " ".repeat(12) + "messages:\n"
                        + " ".repeat(14) + "title: Blocked");

        PermissionOption option = parse(yaml).option("test_flag");

        assertEquals("Blocked", option.message("title"));
        assertEquals(null, option.message("subtitle"));
    }

    @Test
    void rejectsNonStringMessage() {
        String yaml = VALID.replace("material: LEVER",
                "material: LEVER\n" + " ".repeat(12) + "messages:\n"
                        + " ".repeat(14) + "title: 1");

        PermissionConfigException exception = assertThrows(PermissionConfigException.class,
                () -> parse(yaml));

        assertTrue(exception.getMessage().contains("messages.title must be a string"));
    }

    @Test
    void rejectsInvalidMaterial() {
        String yaml = VALID.replace("material: LEVER", "material: NOT_A_BLOCK");

        PermissionConfigException exception = assertThrows(PermissionConfigException.class,
                () -> parse(yaml));

        assertTrue(exception.getMessage().contains("is not a valid Bukkit Material"));
    }

    @Test
    void acceptsForwardCompatibleWindChargeMaterial() {
        // paper-api 1.20.1 has no WIND_CHARGE material; the bundled preset still declares it so
        // newer servers show the wind charge item while 1.20.1 falls back to the flag material.
        String yaml = VALID.replace("material: LEVER", "material: WIND_CHARGE");

        assertEquals("WIND_CHARGE", parse(yaml).option("test_flag").material());
    }

    private static PermissionSchema parse(String content) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(content);
        } catch (org.bukkit.configuration.InvalidConfigurationException exception) {
            throw new IllegalArgumentException(exception);
        }
        return PermissionConfigLoader.parse(yaml);
    }
}
