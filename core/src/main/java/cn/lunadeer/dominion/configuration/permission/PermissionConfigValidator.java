package cn.lunadeer.dominion.configuration.permission;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Parses and validates the permission settings schema.
 * <p>
 * Validation is strict. A boolean option only accepts real YAML booleans;
 * strings such as {@code "yes"} or numbers are rejected instead of being
 * silently coerced. Structural problems are collected so the whole file can
 * be fixed in one pass.
 */
public final class PermissionConfigValidator {

    private static final Pattern ID_PATTERN = Pattern.compile("[a-z0-9_-]+");
    private static final Pattern ICON_PATTERN = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final String RESERVED_GROUP_ID = "ungrouped";

    /** Fields a permission option may declare; anything else is ignored by the loader. */
    private static final Set<String> OPTION_FIELDS = Set.of(
            "display-name", "description", "type", "default", "enabled", "material", "icon", "messages");

    /**
     * Material names that only exist on newer server versions. They are accepted so one bundled
     * preset keeps working on 1.20.1, where the flag falls back to its declared material.
     */
    private static final Set<String> FORWARD_COMPATIBLE_MATERIALS = Set.of("WIND_CHARGE");

    private PermissionConfigValidator() {
    }

    /**
     * Validates and converts a parsed YAML document.
     *
     * @param root the {@code permissions.yml} root section
     * @return the immutable schema
     * @throws PermissionConfigException when one or more entries are invalid
     */
    public static @NotNull PermissionSchema validate(@NotNull ConfigurationSection root) {
        Objects.requireNonNull(root, "root");
        List<String> errors = new ArrayList<>();

        int schemaVersion = readSchemaVersion(root, errors);
        String defaultType = readDefaultType(root, errors);
        Map<String, PermissionValueType> valueTypes = readValueTypes(root, errors);
        requireBooleanType(valueTypes, defaultType, errors);
        List<PermissionCategory> categories = readCategories(root, defaultType, valueTypes, errors);

        if (!errors.isEmpty()) {
            throw new PermissionConfigException(errors);
        }
        return new PermissionSchema(schemaVersion, defaultType, valueTypes, categories);
    }

    /**
     * Lists option fields that are not recognised and will be ignored at runtime.
     * <p>
     * Unknown fields are reported as warnings rather than validation errors: a single typo or
     * a stray nested block must not make the whole permission configuration fall back to the
     * built-in defaults.
     *
     * @return dotted paths of the ignored fields, empty when everything is recognised
     */
    static List<String> collectUnknownOptionFields(@NotNull ConfigurationSection root) {
        List<String> unknown = new ArrayList<>();
        ConfigurationSection categories = root.getConfigurationSection("categories");
        if (categories == null) {
            return unknown;
        }
        for (String categoryId : categories.getKeys(false)) {
            ConfigurationSection category = categories.getConfigurationSection(categoryId);
            if (category == null) continue;
            ConfigurationSection groups = category.getConfigurationSection("groups");
            if (groups == null) continue;
            for (String groupId : groups.getKeys(false)) {
                ConfigurationSection group = groups.getConfigurationSection(groupId);
                if (group == null) continue;
                ConfigurationSection options = group.getConfigurationSection("options");
                if (options == null) continue;
                for (String optionId : options.getKeys(false)) {
                    ConfigurationSection option = options.getConfigurationSection(optionId);
                    if (option == null) continue;
                    for (String key : option.getKeys(false)) {
                        if (!OPTION_FIELDS.contains(key)) {
                            unknown.add("categories." + categoryId + ".groups." + groupId
                                    + ".options." + optionId + "." + key);
                        }
                    }
                }
            }
        }
        return unknown;
    }

    private static int readSchemaVersion(ConfigurationSection root, List<String> errors) {
        if (!root.isInt("schema-version")) {
            errors.add("schema-version must be an integer");
            return 0;
        }
        int version = root.getInt("schema-version");
        if (version < 1) {
            errors.add("schema-version must be greater than 0");
        }
        return version;
    }

    private static String readDefaultType(ConfigurationSection root, List<String> errors) {
        ConfigurationSection defaults = root.getConfigurationSection("defaults");
        if (defaults == null) {
            return PermissionValueType.BOOLEAN;
        }
        return readOptionalString(defaults, "defaults", "type", PermissionValueType.BOOLEAN, errors);
    }

    private static Map<String, PermissionValueType> readValueTypes(ConfigurationSection root,
                                                                  List<String> errors) {
        Map<String, PermissionValueType> types = new LinkedHashMap<>();
        ConfigurationSection section = root.getConfigurationSection("value-types");
        if (section == null) {
            errors.add("value-types is required");
            return types;
        }
        for (String typeId : section.getKeys(false)) {
            String path = "value-types." + typeId;
            if (!ID_PATTERN.matcher(typeId).matches()) {
                errors.add(path + " has an invalid type id; expected [a-z0-9_-]+");
            }
            ConfigurationSection type = section.getConfigurationSection(typeId);
            if (type == null) {
                errors.add(path + " must be a section");
                continue;
            }
            String widget = readOptionalString(type, path, "widget", "toggle", errors);
            List<String> allowed = readAllowedValues(type, path, errors);
            types.put(typeId, new PermissionValueType(typeId, widget, allowed));
        }
        return types;
    }

    private static List<String> readAllowedValues(ConfigurationSection type,
                                                  String path,
                                                  List<String> errors) {
        if (!type.isList("allowed-values")) {
            errors.add(path + ".allowed-values must be a list");
            return List.of();
        }
        List<?> raw = type.getList("allowed-values");
        Set<String> values = new LinkedHashSet<>();
        if (raw != null) {
            for (Object value : raw) {
                if (!(value instanceof Boolean)) {
                    errors.add(path + ".allowed-values must only contain booleans, found '"
                            + value + "'");
                    continue;
                }
                values.add(value.toString().toLowerCase(Locale.ROOT));
            }
        }
        if (values.isEmpty()) {
            errors.add(path + ".allowed-values must not be empty");
        }
        return List.copyOf(values);
    }

    private static void requireBooleanType(Map<String, PermissionValueType> valueTypes,
                                           String defaultType,
                                           List<String> errors) {
        PermissionValueType booleanType = valueTypes.get(PermissionValueType.BOOLEAN);
        if (booleanType == null) {
            errors.add("value-types.boolean is required");
        } else if (!booleanType.allowedValues().containsAll(List.of("true", "false"))
                || booleanType.allowedValues().size() != 2) {
            errors.add("value-types.boolean.allowed-values must be exactly [true, false]");
        }
        if (!valueTypes.containsKey(defaultType)) {
            errors.add("defaults.type '" + defaultType + "' is not declared in value-types");
        }
    }

    private static List<PermissionCategory> readCategories(ConfigurationSection root,
                                                           String defaultType,
                                                           Map<String, PermissionValueType> valueTypes,
                                                           List<String> errors) {
        ConfigurationSection section = root.getConfigurationSection("categories");
        if (section == null) {
            errors.add("categories is required");
            return List.of();
        }
        List<PermissionCategory> categories = new ArrayList<>();
        Set<String> optionIds = new HashSet<>();
        for (String categoryId : section.getKeys(false)) {
            String path = "categories." + categoryId;
            if (!ID_PATTERN.matcher(categoryId).matches()) {
                errors.add(path + " has an invalid category id; expected [a-z0-9_-]+");
            }
            ConfigurationSection category = section.getConfigurationSection(categoryId);
            if (category == null) {
                errors.add(path + " must be a section");
                continue;
            }
            PermissionCategory.FlagType flagType = readFlagType(category, path, errors);
            String displayName = readRequiredString(category, path, "display-name", errors);
            String description = readOptionalString(category, path, "description", "", errors);
            String icon = readIcon(category, path, errors);
            List<PermissionGroup> groups = readGroups(category, path, defaultType, valueTypes,
                    optionIds, errors);
            categories.add(new PermissionCategory(categoryId, flagType, displayName, description,
                    icon, groups));
        }
        return categories;
    }

    private static PermissionCategory.FlagType readFlagType(ConfigurationSection category,
                                                            String path,
                                                            List<String> errors) {
        String typeId = readRequiredString(category, path, "flag-type", errors);
        PermissionCategory.FlagType flagType = PermissionCategory.FlagType.fromId(typeId);
        if (flagType == null) {
            errors.add(path + ".flag-type must be 'environment' or 'privilege', found '"
                    + typeId + "'");
            return PermissionCategory.FlagType.PRIVILEGE;
        }
        return flagType;
    }

    private static List<PermissionGroup> readGroups(ConfigurationSection category,
                                                    String categoryPath,
                                                    String defaultType,
                                                    Map<String, PermissionValueType> valueTypes,
                                                    Set<String> optionIds,
                                                    List<String> errors) {
        ConfigurationSection section = category.getConfigurationSection("groups");
        if (section == null) {
            errors.add(categoryPath + ".groups is required");
            return List.of();
        }
        List<PermissionGroup> groups = new ArrayList<>();
        Set<String> groupIds = new HashSet<>();
        for (String groupId : section.getKeys(false)) {
            String path = categoryPath + ".groups." + groupId;
            if (RESERVED_GROUP_ID.equals(groupId)) {
                errors.add(path + " uses the reserved group id 'ungrouped'");
            } else if (!ID_PATTERN.matcher(groupId).matches()) {
                errors.add(path + " has an invalid group id; expected [a-z0-9_-]+");
            }
            if (!groupIds.add(groupId)) {
                errors.add(path + " is declared more than once");
            }
            ConfigurationSection group = section.getConfigurationSection(groupId);
            if (group == null) {
                errors.add(path + " must be a section");
                continue;
            }
            String displayName = readRequiredString(group, path, "display-name", errors);
            String description = readOptionalString(group, path, "description", "", errors);
            String material = readMaterial(group, path, "BUNDLE", errors);
            String icon = readIcon(group, path, errors);
            List<PermissionOption> options = readOptions(group, path, defaultType, valueTypes,
                    optionIds, errors);
            groups.add(new PermissionGroup(groupId, displayName, description, material, icon, options));
        }
        return groups;
    }

    private static List<PermissionOption> readOptions(ConfigurationSection group,
                                                      String groupPath,
                                                      String defaultType,
                                                      Map<String, PermissionValueType> valueTypes,
                                                      Set<String> optionIds,
                                                      List<String> errors) {
        ConfigurationSection section = group.getConfigurationSection("options");
        if (section == null) {
            errors.add(groupPath + ".options is required");
            return List.of();
        }
        List<PermissionOption> options = new ArrayList<>();
        for (String optionId : section.getKeys(false)) {
            String path = groupPath + ".options." + optionId;
            if (!ID_PATTERN.matcher(optionId).matches()) {
                errors.add(path + " has an invalid option id; expected [a-z0-9_-]+");
            }
            if (!optionIds.add(optionId)) {
                errors.add(path + " duplicates another option id");
            }
            ConfigurationSection option = section.getConfigurationSection(optionId);
            if (option == null) {
                errors.add(path + " must be a section");
                continue;
            }
            String displayName = readRequiredString(option, path, "display-name", errors);
            String description = readRequiredString(option, path, "description", errors);
            String typeId = readOptionalString(option, path, "type", defaultType, errors);
            PermissionValueType valueType = valueTypes.get(typeId);
            if (valueType == null) {
                errors.add(path + ".type '" + typeId + "' is not declared in value-types");
                valueType = valueTypes.get(PermissionValueType.BOOLEAN);
            } else if (!valueType.isBoolean()) {
                errors.add(path + ".type '" + typeId + "' is not supported by the permission UI");
            }
            boolean defaultValue = readRequiredBoolean(option, path, "default", errors);
            if (valueType != null && !valueType.allows(defaultValue)) {
                errors.add(path + ".default " + defaultValue
                        + " is outside the allowed values of type '" + valueType.id() + "'");
            }
            boolean enabled = readOptionalBoolean(option, path, "enabled", true, errors);
            String material = readMaterial(option, path, "STONE", errors);
            String icon = readIcon(option, path, errors);
            Map<String, String> messages = readMessages(option, path, errors);
            options.add(new PermissionOption(optionId, displayName, description, typeId,
                    defaultValue, enabled, material, icon, messages));
        }
        return options;
    }

    private static String readRequiredString(ConfigurationSection section,
                                             String path,
                                             String key,
                                             List<String> errors) {
        if (!section.isString(key)) {
            errors.add(path + "." + key + " must be a non-empty string");
            return "";
        }
        String value = section.getString(key, "").trim();
        if (value.isEmpty()) {
            errors.add(path + "." + key + " must be a non-empty string");
        }
        return value;
    }

    private static String readOptionalString(ConfigurationSection section,
                                             String path,
                                             String key,
                                             String fallback,
                                             List<String> errors) {
        if (!section.contains(key)) {
            return fallback;
        }
        if (!section.isString(key)) {
            errors.add(path + "." + key + " must be a string");
            return fallback;
        }
        return section.getString(key, fallback);
    }

    private static boolean readRequiredBoolean(ConfigurationSection section,
                                               String path,
                                               String key,
                                               List<String> errors) {
        if (!section.contains(key)) {
            errors.add(path + "." + key + " is required and must be a boolean (true/false)");
            return false;
        }
        if (!section.isBoolean(key)) {
            errors.add(path + "." + key + " must be a boolean (true/false), found '"
                    + section.get(key) + "'");
            return false;
        }
        return section.getBoolean(key);
    }

    private static boolean readOptionalBoolean(ConfigurationSection section,
                                               String path,
                                               String key,
                                               boolean fallback,
                                               List<String> errors) {
        if (!section.contains(key)) {
            return fallback;
        }
        if (!section.isBoolean(key)) {
            errors.add(path + "." + key + " must be a boolean (true/false), found '"
                    + section.get(key) + "'");
            return fallback;
        }
        return section.getBoolean(key);
    }

    private static Map<String, String> readMessages(ConfigurationSection option,
                                                    String path,
                                                    List<String> errors) {
        if (!option.contains("messages")) {
            return Map.of();
        }
        ConfigurationSection section = option.getConfigurationSection("messages");
        if (section == null) {
            errors.add(path + ".messages must be a section");
            return Map.of();
        }
        Map<String, String> messages = new LinkedHashMap<>();
        for (String key : section.getKeys(false)) {
            String keyPath = path + ".messages." + key;
            if (!ID_PATTERN.matcher(key).matches()) {
                errors.add(keyPath + " has an invalid message key; expected [a-z0-9_-]+");
            }
            if (!section.isString(key)) {
                errors.add(keyPath + " must be a string");
                continue;
            }
            String value = section.getString(key, "").trim();
            if (value.isEmpty()) {
                errors.add(keyPath + " must be a non-empty string");
                continue;
            }
            messages.put(key, value);
        }
        return Map.copyOf(messages);
    }

    private static String readMaterial(ConfigurationSection section,
                                       String path,
                                       String fallback,
                                       List<String> errors) {
        String material = readOptionalString(section, path, "material", fallback, errors).trim();
        if (Material.matchMaterial(material) == null
                && !FORWARD_COMPATIBLE_MATERIALS.contains(material.toUpperCase(Locale.ROOT))) {
            errors.add(path + ".material '" + material + "' is not a valid Bukkit Material");
        }
        return material;
    }

    private static String readIcon(ConfigurationSection section,
                                   String path,
                                   List<String> errors) {
        if (!section.contains("icon")) {
            return null;
        }
        if (!section.isString("icon")) {
            errors.add(path + ".icon must be a string in namespace:path form");
            return null;
        }
        String icon = section.getString("icon", "").trim();
        if (icon.isEmpty()) {
            return null;
        }
        if (!ICON_PATTERN.matcher(icon).matches()) {
            errors.add(path + ".icon '" + icon + "' must use namespace:path form");
            return null;
        }
        return icon;
    }
}
