package cn.lunadeer.dominion.configuration;

import cn.lunadeer.dominion.Dominion;
import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.EnvFlagGroup;
import cn.lunadeer.dominion.api.dtos.flag.Flag;
import cn.lunadeer.dominion.api.dtos.flag.FlagGroup;
import cn.lunadeer.dominion.api.dtos.flag.FlagGroups;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import cn.lunadeer.dominion.api.dtos.flag.PriFlagGroup;
import cn.lunadeer.dominion.configuration.permission.PermissionConfigApplier;
import cn.lunadeer.dominion.configuration.permission.PermissionConfigLoader;
import cn.lunadeer.dominion.configuration.permission.PermissionSchema;
import cn.lunadeer.dominion.utils.XLogger;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * Owns the flags.yml lifecycle. General plugin configuration only delegates
 * its loading entry to this class.
 */
public final class FlagConfiguration {

    private static final int SCHEMA_VERSION = 12;
    private static final int SPLIT_FLAGS_SCHEMA_VERSION = 5;
    private static final Map<String, List<String>> unresolvedEnvironmentGroupFlags = new HashMap<>();
    private static final Map<String, List<String>> unresolvedPrivilegeGroupFlags = new HashMap<>();

    private FlagConfiguration() {
    }

    public static synchronized void load() throws IOException {
        XLogger.info(Language.configurationText.loadingFlag);
        File yamlFile = new File(Dominion.instance.getDataFolder(), "flags.yml");
        boolean existed = yamlFile.exists();
        if (!existed) {
            yamlFile.createNewFile();
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(yamlFile);
        int schemaVersion = yaml.getInt("schema-version", existed ? 1 : SCHEMA_VERSION);
        boolean migrateSplitFlags = existed && schemaVersion < SPLIT_FLAGS_SCHEMA_VERSION;
        // permissions.yml is the declarative definition layer. It supplies categories, groups,
        // labels, materials and presets; flags.yml remains the per-server value override layer.
        PermissionSchema permissionSchema = loadPermissionSchema();
        if (permissionSchema != null) {
            PermissionConfigApplier.apply(permissionSchema);
        }
        reconcileFlagDefinitions(yaml, migrateSplitFlags);
        // Schema 7 introduced the "player" / "creature" two-level layout; schema 8 reclassified the
        // groups inside both menus so each behaviour appears under exactly one heading (the two
        // explosion groups duplicated every source, and flower pots were split across groups).
        // Schema 9 enables basic creature spawning (including monsters) by default and drops the
        // animal spawn-egg switch, so the built-in groups are replaced once instead of merged in.
        // When permissions.yml is available its groups are authoritative; the legacy flags.yml
        // group sections are only used as a fallback for installations without the new file.
        if (permissionSchema == null) {
            if (!existed || schemaVersion < SCHEMA_VERSION) {
                FlagGroups.replaceConfiguredGroups(
                        FlagGroups.defaultEnvironmentGroups(),
                        FlagGroups.defaultPrivilegeGroups()
                );
                unresolvedEnvironmentGroupFlags.clear();
                unresolvedPrivilegeGroupFlags.clear();
            } else {
                loadConfiguredFlagGroups(yaml);
            }
        }
        if (!existed || schemaVersion < SCHEMA_VERSION) {
            applySpawnDefaults(yaml);
        }
        // Language files are the single runtime source for display text. Applying them
        // after the permission schema prevents English fallbacks in permissions.yml
        // from overwriting localized flag and group names.
        Language.applyConfiguredTexts();
        yaml.set("schema-version", SCHEMA_VERSION);
        writeConfiguredFlagGroups(yaml);
        yaml.save(yamlFile);
        XLogger.info(Language.configurationText.loadFlagSuccess);
    }

    private static PermissionSchema loadPermissionSchema() {
        File file = new File(Dominion.instance.getDataFolder(), PermissionConfigLoader.FILE_NAME);
        try (InputStream template = Dominion.instance.getResource(PermissionConfigLoader.FILE_NAME)) {
            return PermissionConfigLoader.load(file, template);
        } catch (Exception exception) {
            XLogger.warn("Failed to load {0}: {1}. Falling back to the built-in permission definitions.",
                    PermissionConfigLoader.FILE_NAME, exception.getMessage());
            return null;
        }
    }

    /**
     * Persists the current flag/group registry without reloading unrelated
     * Dominion configuration.
     */
    public static synchronized void saveRuntimeConfiguration() throws IOException {
        File yamlFile = new File(Dominion.instance.getDataFolder(), "flags.yml");
        if (!yamlFile.exists()) {
            yamlFile.createNewFile();
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(yamlFile);
        reconcileFlagDefinitions(yaml, false);
        yaml.set("schema-version", SCHEMA_VERSION);
        writeConfiguredFlagGroups(yaml);
        yaml.save(yamlFile);
    }

    /**
     * Resolves names that were kept in YAML before an add-on registered its
     * custom flags. This is invoked immediately before an apply pass.
     */
    static synchronized void resolveAvailableGroupFlags() {
        resolveEnvironmentFlags();
        resolvePrivilegeFlags();
    }

    private static void resolveEnvironmentFlags() {
        Iterator<Map.Entry<String, List<String>>> groups = unresolvedEnvironmentGroupFlags.entrySet().iterator();
        while (groups.hasNext()) {
            Map.Entry<String, List<String>> entry = groups.next();
            EnvFlagGroup group = FlagGroups.getEnvFlagGroup(entry.getKey());
            if (group == null) {
                continue;
            }
            List<String> remaining = new ArrayList<>();
            for (String name : entry.getValue()) {
                EnvFlag flag = Flags.getActiveEnvFlag(name);
                if (flag == null) {
                    remaining.add(name);
                } else {
                    group.addFlag(flag);
                }
            }
            if (remaining.isEmpty()) {
                groups.remove();
            } else {
                entry.setValue(List.copyOf(remaining));
            }
        }
    }

    private static void resolvePrivilegeFlags() {
        Iterator<Map.Entry<String, List<String>>> groups = unresolvedPrivilegeGroupFlags.entrySet().iterator();
        while (groups.hasNext()) {
            Map.Entry<String, List<String>> entry = groups.next();
            PriFlagGroup group = FlagGroups.getPriFlagGroup(entry.getKey());
            if (group == null) {
                continue;
            }
            List<String> remaining = new ArrayList<>();
            for (String name : entry.getValue()) {
                PriFlag flag = Flags.getActivePriFlag(name);
                if (flag == null) {
                    remaining.add(name);
                } else {
                    group.addFlag(flag);
                }
            }
            if (remaining.isEmpty()) {
                groups.remove();
            } else {
                entry.setValue(List.copyOf(remaining));
            }
        }
    }

    static void reconcileFlagDefinitions(YamlConfiguration yaml, boolean migrateSplitFlags) {
        for (Flag flag : Flags.getActiveFlags()) {
            if (yaml.contains(flag.getConfigurationDefaultKey())) {
                flag.setDefaultValue(yaml.getBoolean(flag.getConfigurationDefaultKey()));
            } else {
                boolean value = migratedValue(yaml, flag, migrateSplitFlags, false);
                flag.setDefaultValue(value);
                yaml.set(flag.getConfigurationDefaultKey(), value);
            }
            if (yaml.contains(flag.getConfigurationEnableKey())) {
                flag.setEnable(yaml.getBoolean(flag.getConfigurationEnableKey()));
            } else {
                boolean value = migratedValue(yaml, flag, migrateSplitFlags, true);
                flag.setEnable(value);
                yaml.set(flag.getConfigurationEnableKey(), value);
            }
            if (yaml.contains(flag.getConfigurationMaterialKey())) {
                flag.setMaterial(yaml.getString(flag.getConfigurationMaterialKey()));
            } else {
                yaml.set(flag.getConfigurationMaterialKey(), flag.getMaterial().name());
            }
            yaml.setInlineComments(
                    flag.getConfigurationNameKey(),
                    Collections.singletonList(flag.getDisplayName() + "-" + flag.getDescription())
            );
        }
    }

    private static boolean migratedValue(YamlConfiguration yaml, Flag flag, boolean migrateSplitFlags, boolean enable) {
        if (!migrateSplitFlags) {
            return enable ? flag.getEnable() : flag.getDefaultValue();
        }
        List<Flag> sources = migrationSources(yaml, flag, enable);
        if (sources.isEmpty()) {
            return enable ? flag.getEnable() : flag.getDefaultValue();
        }
        // A split permission is restrictive when any former source was
        // restrictive by default, while an enabled definition is retained if
        // at least one former definition was enabled.
        boolean value = enable ? false : true;
        for (Flag source : sources) {
            boolean sourceValue = enable
                    ? yaml.getBoolean(source.getConfigurationEnableKey(), source.getMigrationEnable())
                    : yaml.getBoolean(source.getConfigurationDefaultKey(), source.getMigrationDefaultValue());
            value = enable ? value || sourceValue : value && sourceValue;
        }
        return value;
    }

    private static List<Flag> migrationSources(YamlConfiguration yaml, Flag flag, boolean enable) {
        if (flag != Flags.BURN_ENTITY_FIRE && flag != Flags.BURN_ENTITY_LAVA) {
            return Flags.getLegacySources(flag);
        }
        String currentKey = enable
                ? Flags.BURN_ENTITY.getConfigurationEnableKey()
                : Flags.BURN_ENTITY.getConfigurationDefaultKey();
        String historicalKey = enable
                ? Flags.BURN.getConfigurationEnableKey()
                : Flags.BURN.getConfigurationDefaultKey();
        if (yaml.contains(currentKey)) return List.of(Flags.BURN_ENTITY);
        if (yaml.contains(historicalKey)) return List.of(Flags.BURN);
        return List.of(Flags.BURN_ENTITY);
    }

    /**
     * Applies the spawning defaults once: basic creature spawning (including monsters) is allowed
     * in new dominions, endermen keep their independent switch, and the switches that are no longer
     * part of the plugin are removed from the file. Spawner blocks are unrestricted since schema 10,
     * the animal spawn egg is a player action rather than an environment change, and schema 12
     * merges the creeper and wither explosion switches into one per source.
     */
    private static void applySpawnDefaults(YamlConfiguration yaml) {
        resetDefault(yaml, Flags.MONSTER_SPAWN, true);
        resetDefault(yaml, Flags.ENDER_MAN_SPAWN, true);
        yaml.set("environment.animal_spawn_egg", null);
        yaml.set("environment.animal_spawner", null);
        yaml.set("environment.villager_spawner", null);
        yaml.set("environment.monster_spawner", null);
        // Schema 12 merges every creeper and wither explosion switch into one per source.
        yaml.set("environment.creeper_damage_entity", null);
        yaml.set("environment.creeper_damage_armor_stand", null);
        yaml.set("environment.creeper_damage_hanging_entity", null);
        yaml.set("environment.wither_skull_explode", null);
        yaml.set("environment.wither_skull_damage_entity", null);
        yaml.set("environment.wither_skull_damage_armor_stand", null);
        yaml.set("environment.wither_skull_damage_hanging_entity", null);
    }

    private static void resetDefault(YamlConfiguration yaml, EnvFlag flag, boolean value) {
        flag.setDefaultValue(value);
        yaml.set(flag.getConfigurationDefaultKey(), value);
    }

    private static void loadConfiguredFlagGroups(YamlConfiguration yaml) {
        unresolvedEnvironmentGroupFlags.clear();
        unresolvedPrivilegeGroupFlags.clear();
        List<EnvFlagGroup> environment = loadEnvironmentGroups(
                yaml.getConfigurationSection("groups.environment"));
        List<PriFlagGroup> privilege = loadPrivilegeGroups(
                yaml.getConfigurationSection("groups.privilege"));
        FlagGroups.replaceConfiguredGroups(environment, privilege);
    }

    private static List<EnvFlagGroup> loadEnvironmentGroups(ConfigurationSection section) {
        if (section == null) {
            return List.of();
        }
        Map<String, String> defaultIcons = new HashMap<>();
        for (EnvFlagGroup defaultGroup : FlagGroups.defaultEnvironmentGroups()) {
            defaultIcons.put(defaultGroup.getId(), defaultGroup.getIcon());
        }
        List<EnvFlagGroup> result = new ArrayList<>();
        for (String id : section.getKeys(false)) {
            if (!validGroupId(id)) {
                continue;
            }
            ConfigurationSection group = section.getConfigurationSection(id);
            if (group == null) {
                continue;
            }
            List<EnvFlag> flags = new ArrayList<>();
            List<String> unresolved = new ArrayList<>();
            for (String name : group.getStringList("flags")) {
                EnvFlag flag = Flags.getActiveEnvFlag(name);
                if (flag == null) {
                    unresolved.add(name);
                    XLogger.warn("Unknown or non-environment flag {0} in environment group {1}.", name, id);
                } else if (!flags.contains(flag)) {
                    flags.add(flag);
                }
            }
            if (!unresolved.isEmpty()) {
                unresolvedEnvironmentGroupFlags.put(id, List.copyOf(unresolved));
            }
            Material material = groupMaterial(group.getString("material"));
            result.add(new EnvFlagGroup(
                    id,
                    id,
                    "",
                    material,
                    defaultIcons.get(id),
                    flags
            ));
        }
        return result;
    }

    private static List<PriFlagGroup> loadPrivilegeGroups(ConfigurationSection section) {
        if (section == null) {
            return List.of();
        }
        Map<String, String> defaultIcons = new HashMap<>();
        for (PriFlagGroup defaultGroup : FlagGroups.defaultPrivilegeGroups()) {
            defaultIcons.put(defaultGroup.getId(), defaultGroup.getIcon());
        }
        List<PriFlagGroup> result = new ArrayList<>();
        for (String id : section.getKeys(false)) {
            if (!validGroupId(id)) {
                continue;
            }
            ConfigurationSection group = section.getConfigurationSection(id);
            if (group == null) {
                continue;
            }
            List<PriFlag> flags = new ArrayList<>();
            List<String> unresolved = new ArrayList<>();
            for (String name : group.getStringList("flags")) {
                PriFlag flag = Flags.getActivePriFlag(name);
                if (flag == null) {
                    unresolved.add(name);
                    XLogger.warn("Unknown or non-privilege flag {0} in privilege group {1}.", name, id);
                } else if (!flags.contains(flag)) {
                    flags.add(flag);
                }
            }
            if (!unresolved.isEmpty()) {
                unresolvedPrivilegeGroupFlags.put(id, List.copyOf(unresolved));
            }
            Material material = groupMaterial(group.getString("material"));
            result.add(new PriFlagGroup(
                    id,
                    id,
                    "",
                    material,
                    defaultIcons.get(id),
                    flags
            ));
        }
        return result;
    }

    private static boolean validGroupId(String id) {
        if (id.equals("ungrouped")) {
            XLogger.warn("Flag group id 'ungrouped' is reserved for the dynamic fallback group.");
            return false;
        }
        if (id.matches("[a-z0-9_-]+")) {
            return true;
        }
        XLogger.warn("Invalid flag group id {0}; expected [a-z0-9_-]+.", id);
        return false;
    }

    private static Material groupMaterial(String value) {
        Material material = value == null ? null : Material.matchMaterial(value);
        if (material == null) {
            if (value != null) {
                XLogger.warn("Invalid flag group material {0}; using BUNDLE.", value);
            }
            return Material.BUNDLE;
        }
        return material;
    }

    private static void warn(String message, Object... args) {
        if (XLogger.instance != null) XLogger.warn(message, args);
    }

    static void writeConfiguredFlagGroups(YamlConfiguration yaml) {
        yaml.set("groups", null);
        yaml.createSection("groups");
        yaml.createSection("groups.environment");
        yaml.createSection("groups.privilege");
        for (EnvFlagGroup group : FlagGroups.getEnvFlagGroups()) {
            writeGroup(
                    yaml,
                    "groups.environment." + group.getId(),
                    group,
                    unresolvedEnvironmentGroupFlags.getOrDefault(group.getId(), List.of())
            );
        }
        for (PriFlagGroup group : FlagGroups.getPriFlagGroups()) {
            writeGroup(
                    yaml,
                    "groups.privilege." + group.getId(),
                    group,
                    unresolvedPrivilegeGroupFlags.getOrDefault(group.getId(), List.of())
            );
        }
    }

    private static void writeGroup(YamlConfiguration yaml,
                                   String path,
                                   FlagGroup<?> group,
                                   List<String> unresolved) {
        yaml.set(path + ".material", group.getMaterial().name());
        LinkedHashSet<String> names = new LinkedHashSet<>();
        group.getFlags().forEach(flag -> names.add(flag.getFlagName()));
        names.addAll(unresolved);
        yaml.set(path + ".flags", new ArrayList<>(names));
    }
}
