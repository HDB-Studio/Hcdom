package cn.lunadeer.dominion.api.dtos.flag;

import org.bukkit.Material;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * Base type for an environment or privilege flag.
 * <p>
 * A flag has a stable configuration name, presentation metadata, a default
 * value, and an enabled state. The concrete subclasses provide the
 * configuration-key namespace used by Dominion.
 */
public abstract class Flag {
    private final String flag_name;
    private String display_name;
    private String description;
    private Boolean default_value;
    private Boolean enable;
    private final Boolean declared_enable;
    private Material material;
    private String icon;
    private Flag readAlias;

    /**
     * Constructs a new Flag with the specified parameters.
     *
     * @param flag_name     the stable name of the flag
     * @param display_name  the default display name of the flag
     * @param description   the default description of the flag
     * @param default_value the default value of the flag
     * @param enable        the enable status of the flag
     * @param material      the material used to represent the flag in chest UIs
     */
    public Flag(@NotNull String flag_name, @NotNull String display_name, @NotNull String description, @NotNull Boolean default_value, @NotNull Boolean enable, @NotNull Material material) {
        this(flag_name, display_name, description, default_value, enable, material, null);
    }

    /**
     * Constructs a flag with an explicit native icon sprite path.
     *
     * @param flag_name     the stable name of the flag
     * @param display_name  the default display name of the flag
     * @param description   the default description of the flag
     * @param default_value the default value of the flag
     * @param enable        the enable status of the flag
     * @param material      the material used to represent the flag in chest UIs
     * @param icon          resource path in {@code namespace:atlas/sprite} form;
     *                      {@code null} or blank means no icon
     */
    public Flag(@NotNull String flag_name, @NotNull String display_name, @NotNull String description,
                @NotNull Boolean default_value, @NotNull Boolean enable, @NotNull Material material,
                @Nullable String icon) {
        this.flag_name = flag_name;
        this.display_name = display_name;
        this.description = description;
        this.default_value = default_value;
        this.enable = enable;
        this.declared_enable = enable;
        this.material = Objects.requireNonNull(material, "material");
        this.icon = normalizeIcon(icon);
    }

    /**
     * Returns the name of the flag.
     *
     * @return the name of the flag
     */
    public @NotNull String getFlagName() {
        return flag_name;
    }

    /**
     * Returns the display name of the flag.
     * This is the name that will be displayed to the user.
     * Can be translated in language files.
     *
     * @return the display name of the flag
     */
    public @NotNull String getDisplayName() {
        return display_name;
    }

    /**
     * Returns the description of the flag.
     * Can be translated in language files.
     *
     * @return the description of the flag
     */
    public @NotNull String getDescription() {
        return description;
    }

    /**
     * Returns the default value of the flag. Legacy aliases read their current
     * replacement's configured default.
     *
     * @return the default value of the flag
     */
    public @NotNull Boolean getDefaultValue() {
        return readAlias == null ? default_value : readAlias.getDefaultValue();
    }

    /**
     * Returns whether the flag is enabled in the current configuration.
     * Legacy aliases use their current replacement's enabled state.
     *
     * @return the enable status of the flag
     */
    public @NotNull Boolean getEnable() {
        return readAlias == null ? enable : readAlias.getEnable();
    }

    /**
     * Returns this flag's own default without resolving compatibility aliases.
     * Historical aliases retain their original default; active flags preserve
     * any custom {@link #getDefaultValue()} implementation.
     */
    @ApiStatus.Internal
    public @NotNull Boolean getMigrationDefaultValue() {
        return readAlias == null ? getDefaultValue() : default_value;
    }

    /** Returns the historical alias state or the active flag's custom enabled state. */
    @ApiStatus.Internal
    public @NotNull Boolean getMigrationEnable() {
        return readAlias == null ? getEnable() : enable;
    }

    /**
     * Returns the enabled state the flag was declared with, before any configuration file or
     * runtime change. Used to verify that a built-in flag is not shipped silently disabled,
     * which would both hide it from the menu and skip its runtime check.
     *
     * @return the declared enabled state
     */
    @ApiStatus.Internal
    public @NotNull Boolean getDeclaredEnable() {
        return declared_enable;
    }

    void bindReadAlias(Flag target) {
        if (readAlias != null) {
            throw new IllegalStateException("Legacy flag replacement already bound: " + flag_name);
        }
        readAlias = Objects.requireNonNull(target, "target");
    }

    /**
     * Returns the material used by this flag in chest user interfaces.
     *
     * @return the material used by this flag
     */
    public @NotNull Material getMaterial() {
        return material;
    }

    /**
     * Returns the native icon sprite path for this flag.
     *
     * @return resource path in {@code namespace:atlas/sprite} form
     */
    public @Nullable String getIcon() {
        return icon;
    }

    /**
     * Sets the display name of the flag.
     *
     * @param displayName the new display name of the flag
     */
    public void setDisplayName(String displayName) {
        this.display_name = displayName;
    }

    /**
     * Sets the description of the flag.
     *
     * @param description the new description of the flag
     */
    public void setDescription(String description) {
        this.description = description;
    }

    /**
     * Sets the default value of the flag.
     *
     * @param defaultValue the new default value of the flag
     * @throws IllegalArgumentException if this is a read-only legacy alias
     */
    public void setDefaultValue(Boolean defaultValue) {
        rejectLegacyMutation();
        this.default_value = defaultValue;
    }

    /**
     * Sets the enable status of the flag.
     *
     * @param enable the new enable status of the flag
     * @throws IllegalArgumentException if this is a read-only legacy alias
     */
    public void setEnable(Boolean enable) {
        rejectLegacyMutation();
        this.enable = enable;
    }

    private void rejectLegacyMutation() {
        if (readAlias != null) {
            throw new IllegalArgumentException("Legacy flag " + flag_name
                    + " is read-only; configure " + readAlias.getFlagName() + " instead");
        }
    }

    /**
     * Sets the material used by this flag in chest user interfaces.
     * Invalid material names are ignored.
     *
     * @param material the Bukkit material name to use
     */
    public void setMaterial(String material) {
        Material matched = Material.matchMaterial(material);
        if (matched != null) {
            this.material = matched;
        }
    }

    /**
     * Sets the native icon sprite path. Null or blank means no icon.
     * Leading and trailing whitespace is removed.
     *
     * @param icon resource path in {@code namespace:atlas/sprite} form
     */
    public void setIcon(@Nullable String icon) {
        this.icon = normalizeIcon(icon);
    }

    private static @Nullable String normalizeIcon(@Nullable String icon) {
        return icon == null || icon.isBlank() ? null : icon.trim();
    }

    /**
     * Returns the configuration key for the display name of the flag.
     *
     * @return the configuration key for the display name
     */
    public String getDisplayNameKey() {
        return "flags." + flag_name + ".display-name";
    }

    /**
     * Returns the configuration key for the description of the flag.
     *
     * @return the configuration key for the description
     */
    public String getDescriptionKey() {
        return "flags." + flag_name + ".description";
    }

    /**
     * Returns the configuration key for the description of this flag.
     *
     * @return the configuration key for the description
     */
    public abstract String getConfigurationDescKey();

    /**
     * Returns the configuration key for the default value of this flag.
     *
     * @return the configuration key for the default value
     */
    public abstract String getConfigurationDefaultKey();

    /**
     * Returns the configuration key for the enable status of this flag.
     *
     * @return the configuration key for the enable status
     */
    public abstract String getConfigurationEnableKey();

    /**
     * Returns the configuration key for the name of this flag.
     *
     * @return the configuration key for the name
     */
    public abstract String getConfigurationNameKey();

    /**
     * Returns the configuration key for the material of this flag.
     *
     * @return the configuration key for the material
     */
    public abstract String getConfigurationMaterialKey();

}
