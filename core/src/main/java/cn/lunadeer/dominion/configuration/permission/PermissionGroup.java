package cn.lunadeer.dominion.configuration.permission;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * An ordered group of permission options, rendered as one chest UI page.
 *
 * @param id          stable group id
 * @param displayName group label shown in the group list
 * @param description group explanation shown in the item lore
 * @param material    Bukkit Material name used for the group item
 * @param icon        optional native sprite path
 * @param options     options in display order
 */
public record PermissionGroup(@NotNull String id,
                              @NotNull String displayName,
                              @NotNull String description,
                              @NotNull String material,
                              @Nullable String icon,
                              @NotNull List<PermissionOption> options) {

    public PermissionGroup {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(displayName, "displayName");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(material, "material");
        Objects.requireNonNull(options, "options");
        options = List.copyOf(options);
    }
}
