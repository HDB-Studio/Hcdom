package cn.lunadeer.dominion.configuration.permission;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * A top-level permission category such as environment or privilege flags.
 *
 * @param id          stable category id
 * @param flagType    runtime flag registry this category feeds
 * @param displayName category label
 * @param description category explanation
 * @param icon        optional native sprite path
 * @param groups      ordered UI groups
 */
public record PermissionCategory(@NotNull String id,
                                 @NotNull FlagType flagType,
                                 @NotNull String displayName,
                                 @NotNull String description,
                                 @Nullable String icon,
                                 @NotNull List<PermissionGroup> groups) {

    public PermissionCategory {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(flagType, "flagType");
        Objects.requireNonNull(displayName, "displayName");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(groups, "groups");
        groups = List.copyOf(groups);
    }

    /** The runtime flag registry a category is applied to. */
    public enum FlagType {
        ENVIRONMENT("environment"),
        PRIVILEGE("privilege");

        private final String id;

        FlagType(String id) {
            this.id = id;
        }

        /**
         * Returns the YAML identifier of this flag type.
         *
         * @return {@code environment} or {@code privilege}
         */
        public String id() {
            return id;
        }

        /**
         * Resolves a YAML flag type identifier.
         *
         * @param id the configured identifier
         * @return the matching type, or {@code null} when unknown
         */
        public static @Nullable FlagType fromId(String id) {
            for (FlagType type : values()) {
                if (type.id.equals(id)) {
                    return type;
                }
            }
            return null;
        }
    }
}
