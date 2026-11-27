package cn.lunadeer.dominion.configuration.permission;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.EnvFlagGroup;
import cn.lunadeer.dominion.api.dtos.flag.Flag;
import cn.lunadeer.dominion.api.dtos.flag.FlagGroups;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import cn.lunadeer.dominion.api.dtos.flag.PriFlagGroup;
import org.bukkit.Material;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Applies a validated {@link PermissionSchema} to the runtime flag registry.
 * <p>
 * The schema is translated into the existing {@link Flags} and
 * {@link FlagGroups} structures. Because the chest permission menus iterate
 * those registries, the UI renders the configured categories, groups and
 * switches without any menu-specific code.
 * <p>
 * Options that reference a flag before an add-on has registered it are kept
 * pending and resolved by {@link #resolvePending()} after custom flags apply.
 */
public final class PermissionConfigApplier {

    private static final Map<String, List<PermissionOption>> pendingEnvironment = new LinkedHashMap<>();
    private static final Map<String, List<PermissionOption>> pendingPrivilege = new LinkedHashMap<>();
    private static PermissionSchema schema;

    private PermissionConfigApplier() {
    }

    /**
     * Replaces the permission structure with the schema.
     * <p>
     * This method is idempotent and is called on every configuration load.
     *
     * @param newSchema the validated schema
     */
    public static synchronized void apply(@NotNull PermissionSchema newSchema) {
        Objects.requireNonNull(newSchema, "newSchema");
        schema = newSchema;
        pendingEnvironment.clear();
        pendingPrivilege.clear();

        List<EnvFlagGroup> environment = new ArrayList<>();
        List<PriFlagGroup> privilege = new ArrayList<>();
        for (PermissionCategory category : newSchema.categories()) {
            if (category.flagType() == PermissionCategory.FlagType.ENVIRONMENT) {
                for (PermissionGroup group : category.groups()) {
                    environment.add(buildEnvironmentGroup(group));
                }
            } else {
                for (PermissionGroup group : category.groups()) {
                    privilege.add(buildPrivilegeGroup(group));
                }
            }
        }
        FlagGroups.replaceConfiguredGroups(environment, privilege);
    }

    /**
     * Resolves options that were pending because their add-on flag had not
     * been registered yet. Should be called immediately before an apply pass.
     */
    public static synchronized void resolvePending() {
        if (schema == null) {
            return;
        }
        resolveEnvironment();
        resolvePrivilege();
    }

    private static EnvFlagGroup buildEnvironmentGroup(PermissionGroup group) {
        List<EnvFlag> flags = new ArrayList<>();
        List<PermissionOption> pending = new ArrayList<>();
        for (PermissionOption option : group.options()) {
            EnvFlag flag = Flags.getActiveEnvFlag(option.id());
            if (flag == null) {
                pending.add(option);
                continue;
            }
            applyOption(flag, option);
            if (!flags.contains(flag)) {
                flags.add(flag);
            }
        }
        remember(pendingEnvironment, group.id(), pending);
        return new EnvFlagGroup(group.id(), group.displayName(), group.description(),
                material(group.material(), Material.BUNDLE), group.icon(), flags);
    }

    private static PriFlagGroup buildPrivilegeGroup(PermissionGroup group) {
        List<PriFlag> flags = new ArrayList<>();
        List<PermissionOption> pending = new ArrayList<>();
        for (PermissionOption option : group.options()) {
            PriFlag flag = Flags.getActivePriFlag(option.id());
            if (flag == null) {
                pending.add(option);
                continue;
            }
            applyOption(flag, option);
            if (!flags.contains(flag)) {
                flags.add(flag);
            }
        }
        remember(pendingPrivilege, group.id(), pending);
        return new PriFlagGroup(group.id(), group.displayName(), group.description(),
                material(group.material(), Material.BUNDLE), group.icon(), flags);
    }

    private static void resolveEnvironment() {
        Iterator<Map.Entry<String, List<PermissionOption>>> iterator = pendingEnvironment.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, List<PermissionOption>> entry = iterator.next();
            EnvFlagGroup group = FlagGroups.getEnvFlagGroup(entry.getKey());
            if (group == null) {
                iterator.remove();
                continue;
            }
            List<PermissionOption> remaining = new ArrayList<>();
            for (PermissionOption option : entry.getValue()) {
                EnvFlag flag = Flags.getActiveEnvFlag(option.id());
                if (flag == null) {
                    remaining.add(option);
                } else {
                    applyOption(flag, option);
                    group.addFlag(flag);
                }
            }
            if (remaining.isEmpty()) {
                iterator.remove();
            } else {
                entry.setValue(List.copyOf(remaining));
            }
        }
    }

    private static void resolvePrivilege() {
        Iterator<Map.Entry<String, List<PermissionOption>>> iterator = pendingPrivilege.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, List<PermissionOption>> entry = iterator.next();
            PriFlagGroup group = FlagGroups.getPriFlagGroup(entry.getKey());
            if (group == null) {
                iterator.remove();
                continue;
            }
            List<PermissionOption> remaining = new ArrayList<>();
            for (PermissionOption option : entry.getValue()) {
                PriFlag flag = Flags.getActivePriFlag(option.id());
                if (flag == null) {
                    remaining.add(option);
                } else {
                    applyOption(flag, option);
                    group.addFlag(flag);
                }
            }
            if (remaining.isEmpty()) {
                iterator.remove();
            } else {
                entry.setValue(List.copyOf(remaining));
            }
        }
    }

    private static void applyOption(Flag flag, PermissionOption option) {
        flag.setDisplayName(option.displayName());
        flag.setDescription(option.description());
        flag.setDefaultValue(option.defaultValue());
        flag.setEnable(option.enabled());
        flag.setMaterial(option.material());
        flag.setIcon(option.icon());
    }

    private static Material material(String name, Material fallback) {
        Material material = name == null ? null : Material.matchMaterial(name);
        return material == null ? fallback : material;
    }

    private static void remember(Map<String, List<PermissionOption>> target,
                                 String groupId,
                                 List<PermissionOption> options) {
        if (!options.isEmpty()) {
            target.put(groupId, List.copyOf(options));
        }
    }

    /**
     * Returns the schema currently applied, or {@code null} before the first
     * successful load.
     *
     * @return the active schema, or {@code null}
     */
    public static synchronized @Nullable PermissionSchema currentSchema() {
        return schema;
    }
}
