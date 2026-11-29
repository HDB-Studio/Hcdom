package cn.lunadeer.dominion.configuration.permission;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.EnvFlagGroup;
import cn.lunadeer.dominion.api.dtos.flag.Flag;
import cn.lunadeer.dominion.api.dtos.flag.FlagGroups;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import cn.lunadeer.dominion.api.dtos.flag.PriFlagGroup;
import cn.lunadeer.dominion.utils.XLogger;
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
    private static final Map<String, DeclaredFlag> declaredFlags = new LinkedHashMap<>();
    private static final java.util.Set<String> warnedPendingIds = new java.util.HashSet<>();
    private static volatile Map<String, Map<String, String>> optionMessages = Map.of();
    private static PermissionSchema schema;

    /** Values a flag was constructed with, captured before the first configuration apply. */
    private record DeclaredFlag(String displayName, String description, boolean defaultValue,
                                boolean enabled, Material material, String icon) {
    }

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
        warnedPendingIds.clear();
        // Options removed from the file would otherwise keep the values applied by the
        // previous reload, so reset every flag to what it declared before re-applying.
        captureDeclaredFlags();
        restoreDeclaredFlags();
        optionMessages = collectMessages(newSchema);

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
        warnUnknownOptions();
    }

    /**
     * Warns once about option ids that stayed pending because no flag with that id exists.
     * Without this, a typo in {@code permissions.yml} silently hides the option from the UI.
     */
    private static void warnUnknownOptions() {
        warnPending(pendingEnvironment, "environment");
        warnPending(pendingPrivilege, "privilege");
    }

    private static void warnPending(Map<String, List<PermissionOption>> pending, String kind) {
        for (Map.Entry<String, List<PermissionOption>> entry : pending.entrySet()) {
            for (PermissionOption option : entry.getValue()) {
                if (warnedPendingIds.add(option.id())) {
                    XLogger.warn("Unknown {0} option id ''{1}'' in group ''{2}'': no matching flag is registered; the option is ignored.",
                            kind, option.id(), entry.getKey());
                }
            }
        }
    }

    private static void captureDeclaredFlags() {
        if (!declaredFlags.isEmpty()) {
            return;
        }
        for (Flag flag : Flags.getActiveFlags()) {
            declaredFlags.put(flag.getFlagName(), new DeclaredFlag(flag.getDisplayName(),
                    flag.getDescription(), flag.getDefaultValue(), flag.getEnable(),
                    flag.getMaterial(), flag.getIcon()));
        }
    }

    private static void restoreDeclaredFlags() {
        for (Flag flag : Flags.getActiveFlags()) {
            DeclaredFlag state = declaredFlags.get(flag.getFlagName());
            if (state == null) {
                continue;
            }
            flag.setDisplayName(state.displayName());
            flag.setDescription(state.description());
            flag.setDefaultValue(state.defaultValue());
            flag.setEnable(state.enabled());
            flag.setMaterial(state.material().name());
            flag.setIcon(state.icon());
        }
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
        applyMaterial(flag, option);
        flag.setIcon(option.icon());
    }

    /**
     * Applies the configured material while keeping the flag's real item on modern servers.
     * <p>
     * Older templates used {@code FIRE_CHARGE} as a 1.20.1-safe placeholder for wind-charge
     * options. On a server that actually provides {@code WIND_CHARGE} that stale placeholder
     * must not override the declared material, otherwise the permission menu shows a fire
     * charge instead of a wind charge.
     */
    private static void applyMaterial(Flag flag, PermissionOption option) {
        Material configured = option.material() == null
                ? null : Material.matchMaterial(option.material());
        if (configured == Material.FIRE_CHARGE) {
            DeclaredFlag declared = declaredFlags.get(flag.getFlagName());
            if (declared != null && declared.material() != Material.FIRE_CHARGE) {
                flag.setMaterial(declared.material().name());
                return;
            }
        }
        if (configured != null) {
            flag.setMaterial(configured.name());
        }
    }

    private static Map<String, Map<String, String>> collectMessages(PermissionSchema schema) {
        Map<String, Map<String, String>> messages = new LinkedHashMap<>();
        for (PermissionCategory category : schema.categories()) {
            for (PermissionGroup group : category.groups()) {
                for (PermissionOption option : group.options()) {
                    if (!option.messages().isEmpty()) {
                        messages.put(option.id(), option.messages());
                    }
                }
            }
        }
        return Map.copyOf(messages);
    }

    /**
     * Looks up an operator-configured text such as a portal block title.
     *
     * @param optionId the stable option/flag id
     * @param key      message key such as {@code title} or {@code subtitle}
     * @return the configured text, or {@code null} when it is not declared
     */
    public static @Nullable String optionMessage(@NotNull String optionId, @NotNull String key) {
        Map<String, String> messages = optionMessages.get(optionId);
        return messages == null ? null : messages.get(key);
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
