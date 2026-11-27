package cn.lunadeer.dominion.configuration.permission;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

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
 */
public record PermissionOption(@NotNull String id,
                               @NotNull String displayName,
                               @NotNull String description,
                               @NotNull String type,
                               boolean defaultValue,
                               boolean enabled,
                               @NotNull String material,
                               @Nullable String icon) {

    public PermissionOption {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(displayName, "displayName");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(material, "material");
    }
}
