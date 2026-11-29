package cn.lunadeer.dominion.configuration.permission;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.EnvFlagGroup;
import cn.lunadeer.dominion.api.dtos.flag.Flag;
import cn.lunadeer.dominion.api.dtos.flag.FlagGroups;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import cn.lunadeer.dominion.api.dtos.flag.PriFlagGroup;
import cn.lunadeer.dominion.configuration.PermissionConfiguration;
import cn.lunadeer.dominion.configuration.WorldWide;
import cn.lunadeer.dominion.storage.repository.PermissionFlagMaintenanceRepository;
import cn.lunadeer.dominion.utils.XLogger;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Backs {@code /hcdom pnode}: node lookup, status reporting and persistent edits.
 * <p>
 * File edits are serialized per plugin instance and validated before they touch the disk.
 */
public final class PermissionNodeService {

    private static final ReentrantLock FILE_LOCK = new ReentrantLock();

    /**
     * One node as shown to operators.
     *
     * @param flag     the resolved flag
     * @param category {@code environment} or {@code privilege}
     * @param groupId  the configured group id, or {@code ungrouped}
     * @param range    the line range in {@code permissions.yml}, or {@code null} when absent
     */
    public record NodeInfo(@NotNull Flag flag, @NotNull String category, @NotNull String groupId,
                           @Nullable PermissionSourceIndex.Range range) {
        public boolean declaredInConfig() {
            return range != null;
        }
    }

    /**
     * Node counters for the statistics command.
     */
    public record Stats(int total, int visible, int hidden,
                        int environmentTotal, int environmentHidden,
                        int privilegeTotal, int privilegeHidden) {
    }

    /**
     * Result of a forced override; every value counts rows/files that actually changed.
     */
    public record ForceResult(int dominion, int member, int group, int template, int worlds) {
        public boolean noChange() {
            return dominion == 0 && member == 0 && group == 0 && template == 0 && worlds == 0;
        }

        public ForceResult withWorlds(int changedWorlds) {
            return new ForceResult(dominion, member, group, template, changedWorlds);
        }
    }

    private PermissionNodeService() {
    }

    /**
     * Resolves a node id exactly as shown in the permission menu.
     *
     * @param input the user input
     * @return the active flag, or {@code null} when unknown or a legacy alias
     */
    public static @Nullable Flag resolve(@Nullable String input) {
        if (input == null || input.isBlank()) return null;
        String id = input.trim();
        for (Flag flag : Flags.getActiveFlags()) {
            if (flag.getFlagName().equals(id)) return flag;
        }
        String lower = id.toLowerCase(Locale.ROOT);
        for (Flag flag : Flags.getActiveFlags()) {
            if (flag.getFlagName().equals(lower)) return flag;
        }
        return null;
    }

    /**
     * Returns a few close node ids for an unknown input.
     *
     * @param input the user input
     * @return up to five candidate ids
     */
    public static @NotNull List<String> suggestions(@Nullable String input) {
        if (input == null || input.isBlank()) return List.of();
        String needle = input.trim().toLowerCase(Locale.ROOT).replace('-', '_');
        List<String> matches = new ArrayList<>();
        for (Flag flag : Flags.getActiveFlags()) {
            String id = flag.getFlagName();
            if (id.contains(needle) || needle.contains(id)) {
                matches.add(id);
                if (matches.size() == 5) break;
            }
        }
        if (matches.isEmpty()) {
            for (Flag flag : Flags.getActiveFlags()) {
                matches.add(flag.getFlagName());
                if (matches.size() == 5) break;
            }
        }
        return List.copyOf(matches);
    }

    /**
     * Returns node ids for tab completion.
     * <p>
     * Only nodes declared in {@code permissions.yml} are offered, because undeclared nodes
     * cannot be edited. Prefix matching is case-insensitive; an empty prefix lists everything.
     *
     * @param prefix the token being completed, may be {@code null} or blank
     * @return matching node ids in registration order
     */
    public static @NotNull List<String> completableNodes(@Nullable String prefix) {
        String normalized = prefix == null ? "" : prefix.trim().toLowerCase(Locale.ROOT);
        List<String> declared = new ArrayList<>();
        for (Flag flag : Flags.getActiveFlags()) {
            String id = flag.getFlagName();
            if (!id.startsWith(normalized)) continue;
            if (PermissionSourceIndex.option(id).isPresent()) declared.add(id);
        }
        if (!declared.isEmpty() || !normalized.isEmpty()) {
            return List.copyOf(declared);
        }
        // The index is empty before the first successful load; fall back to every active node.
        for (Flag flag : Flags.getActiveFlags()) {
            declared.add(flag.getFlagName());
        }
        return List.copyOf(declared);
    }

    /**
     * Builds the display information for one node.
     *
     * @param flag the node
     * @return the node information
     */
    public static @NotNull NodeInfo info(@NotNull Flag flag) {
        String category = flag instanceof EnvFlag ? "environment" : "privilege";
        String group = groupOf(flag);
        PermissionSourceIndex.Range range = PermissionSourceIndex.option(flag.getFlagName()).orElse(null);
        return new NodeInfo(flag, category, group, range);
    }

    /**
     * Counts every active switch.
     *
     * @return the counters
     */
    public static @NotNull Stats stats() {
        int total = 0;
        int visible = 0;
        int envTotal = 0;
        int envHidden = 0;
        int priTotal = 0;
        int priHidden = 0;
        for (Flag flag : Flags.getActiveFlags()) {
            boolean enabled = flag.getEnable();
            total++;
            if (enabled) visible++;
            if (flag instanceof EnvFlag) {
                envTotal++;
                if (!enabled) envHidden++;
            } else {
                priTotal++;
                if (!enabled) priHidden++;
            }
        }
        return new Stats(total, visible, total - visible, envTotal, envHidden, priTotal, priHidden);
    }

    /**
     * Applies one field change to {@code permissions.yml}, reloads it and verifies the runtime
     * flag. A failed verification restores the previous bytes and reloads again.
     *
     * @param file  the active {@code permissions.yml}
     * @param flag  the node to change
     * @param field the field to change
     * @param value the new value
     * @throws IOException               when the file cannot be read or written
     * @throws PermissionConfigException when the patched document is invalid
     */
    public static void apply(@NotNull Path file, @NotNull Flag flag,
                             @NotNull PermissionYamlEditor.Field field, boolean value)
            throws IOException, PermissionConfigException {
        FILE_LOCK.lock();
        try {
            PermissionYamlEditor.Prepared prepared =
                    PermissionYamlEditor.prepare(file, flag.getFlagName(), field, value);
            PermissionYamlEditor.commit(file, prepared);
            PermissionConfiguration.load();
            boolean actual = field == PermissionYamlEditor.Field.DEFAULT
                    ? flag.getDefaultValue() : flag.getEnable();
            if (actual == value) return;
            PermissionYamlEditor.restore(file, prepared);
            PermissionConfiguration.load();
            throw new PermissionConfigException(List.of(
                    "runtime value did not change; " + PermissionConfigLoader.FILE_NAME + " was restored"));
        } finally {
            FILE_LOCK.unlock();
        }
    }

    /**
     * Forces one flag into every stored scope (dominions, members, groups, templates).
     * <p>
     * Only rows whose value differs are written. This touches the database and must not run on
     * the server thread.
     *
     * @param flag  the node
     * @param value the value to enforce
     * @return changed row counts
     * @throws SQLException when the update fails and rolls back
     */
    public static @NotNull ForceResult forceDatabase(@NotNull Flag flag, boolean value) throws SQLException {
        PermissionFlagMaintenanceRepository.ForceResult rows =
                PermissionFlagMaintenanceRepository.forceFlag(flag, value);
        return new ForceResult(rows.dominion(), rows.member(), rows.group(), rows.template(), 0);
    }

    /**
     * Forces one flag into every world-wide file that stores a different value.
     * <p>
     * Only file I/O and the concurrent world-wide snapshot are touched, so this may run
     * asynchronously; the caller must return to the main thread before reloading caches.
     *
     * @param worldWideRoot the {@code world-wide} directory
     * @param flag          the node
     * @param value         the value to enforce
     * @return the number of files rewritten
     * @throws IOException when a file cannot be read or written
     */
    public static int forceWorlds(@NotNull Path worldWideRoot, @NotNull Flag flag, boolean value)
            throws IOException {
        return WorldWide.forceFlag(worldWideRoot.toFile(), flag, value);
    }

    /**
     * Writes one audit line.
     *
     * @param operator the operator description (name and optional UUID)
     * @param message  the operation detail
     */
    public static void audit(@NotNull String operator, @NotNull String message) {
        XLogger.info("[pnode] {0} | {1}", operator, message);
    }

    private static String groupOf(Flag flag) {
        if (flag instanceof EnvFlag envFlag) {
            for (EnvFlagGroup group : FlagGroups.getEnvFlagGroups()) {
                if (group.containsFlag(envFlag)) return group.getId();
            }
        } else if (flag instanceof PriFlag priFlag) {
            for (PriFlagGroup group : FlagGroups.getPriFlagGroups()) {
                if (group.containsFlag(priFlag)) return group.getId();
            }
        }
        return "ungrouped";
    }
}
