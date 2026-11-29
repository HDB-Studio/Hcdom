package cn.lunadeer.dominion.configuration.permission;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Objects;

/**
 * One configurable permission switch.
 *
 * @param id           stable flag id used by the runtime flag registry
 * @param displayName  label rendered on the chest UI item
 * @param description  explanation rendered in the item lore
 * @param type         value type id declared in {@code value-types}
 * @param defaultValue preset applied to new dominions
 * @param enabled      whether the switch is offered in the UI
 * @param material     Bukkit Material name used for the item
 * @param icon         optional native sprite path
 * @param messages     optional operator-facing texts keyed by name, such as
 *                     the title and subtitle shown when the switch blocks an action
 */
public record PermissionOption(@NotNull String id,
                               @NotNull String displayName,
                               @NotNull String description,
                               @NotNull String type,
                               boolean defaultValue,
                               boolean enabled,
                               @NotNull String material,
                               @Nullable String icon,
                               @NotNull Map<String, String> messages) {

    public PermissionOption {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(displayName, "displayName");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(material, "material");
        messages = messages == null ? Map.of() : Map.copyOf(messages);
    }

    /**
     * Looks up an operator-configured text for this option.
     *
     * @param key message key such as {@code title} or {@code subtitle}
     * @return the configured text, or {@code null} when it is not declared
     */
    public @Nullable String message(@NotNull String key) {
        return messages.get(key);
    }
}
