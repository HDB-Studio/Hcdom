package cn.lunadeer.dominion.configuration.permission;

import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * A reusable value type declared under {@code value-types}.
 * <p>
 * A value type binds an option to a UI widget and defines the legal value
 * range. Only the {@link #BOOLEAN} type is currently supported, but options
 * reference the type by id so new types can be added without changing the
 * option or group structure.
 *
 * @param id            stable type id, for example {@code boolean}
 * @param widget        chest UI widget id, for example {@code toggle}
 * @param allowedValues legal values serialized as lower-case strings
 */
public record PermissionValueType(@NotNull String id,
                                  @NotNull String widget,
                                  @NotNull List<String> allowedValues) {

    /** The only value type implemented by the current permission UI. */
    public static final String BOOLEAN = "boolean";

    public PermissionValueType {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(widget, "widget");
        Objects.requireNonNull(allowedValues, "allowedValues");
        allowedValues = allowedValues.stream()
                .map(value -> value.toLowerCase(Locale.ROOT))
                .toList();
    }

    /**
     * Returns whether this type represents a boolean switch.
     *
     * @return {@code true} for the {@code boolean} type
     */
    public boolean isBoolean() {
        return BOOLEAN.equals(id);
    }

    /**
     * Checks whether a boolean value is inside the declared range.
     *
     * @param value the value to check
     * @return {@code true} when the value is allowed
     */
    public boolean allows(boolean value) {
        return allowedValues.contains(Boolean.toString(value));
    }
}
