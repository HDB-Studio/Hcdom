package cn.lunadeer.dominion.configuration.permission;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable, validated model of {@code permissions.yml}.
 * <p>
 * The schema is the definition layer of the permission settings framework:
 * categories contain ordered groups, groups contain ordered options, and
 * options reference a reusable value type.
 *
 * @param schemaVersion file schema revision
 * @param defaultType   value type used when an option omits {@code type}
 * @param valueTypes    declared value types keyed by id
 * @param categories    ordered permission categories
 */
public record PermissionSchema(int schemaVersion,
                               @NotNull String defaultType,
                               @NotNull Map<String, PermissionValueType> valueTypes,
                               @NotNull List<PermissionCategory> categories) {

    private static final Map<String, PermissionOption> EMPTY_INDEX = Map.of();

    public PermissionSchema {
        Objects.requireNonNull(defaultType, "defaultType");
        Objects.requireNonNull(valueTypes, "valueTypes");
        Objects.requireNonNull(categories, "categories");
        valueTypes = Map.copyOf(valueTypes);
        categories = List.copyOf(categories);
    }

    /**
     * Finds the declared value type by id.
     *
     * @param id the type id
     * @return the value type, or {@code null} when it is not declared
     */
    public @Nullable PermissionValueType valueType(@NotNull String id) {
        return valueTypes.get(id);
    }

    /**
     * Returns every option in category and group order.
     *
     * @return immutable option list
     */
    public @NotNull List<PermissionOption> options() {
        return categories.stream()
                .flatMap(category -> category.groups().stream())
                .flatMap(group -> group.options().stream())
                .toList();
    }

    /**
     * Finds an option by its stable flag id.
     *
     * @param id the option id
     * @return the option, or {@code null} when it is not declared
     */
    public @Nullable PermissionOption option(@NotNull String id) {
        return index().get(id);
    }

    /**
     * Returns all options keyed by their stable flag id.
     *
     * @return immutable id-to-option index
     */
    public @NotNull Map<String, PermissionOption> index() {
        Map<String, PermissionOption> index = new LinkedHashMap<>();
        for (PermissionCategory category : categories) {
            for (PermissionGroup group : category.groups()) {
                for (PermissionOption option : group.options()) {
                    index.putIfAbsent(option.id(), option);
                }
            }
        }
        return index.isEmpty() ? EMPTY_INDEX : Map.copyOf(index);
    }
}
