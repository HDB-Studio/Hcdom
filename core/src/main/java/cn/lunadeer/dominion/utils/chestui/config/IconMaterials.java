package cn.lunadeer.dominion.utils.chestui.config;

import cn.lunadeer.dominion.utils.XLogger;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Resolved default icon materials, one per dimension.
 * <p>
 * Every value is validated while loading the layout file: names that do not resolve to a
 * usable Bukkit {@link Material} fall back to the configured fallback entry instead of
 * failing at render time.
 */
public record IconMaterials(Material overworld, Material nether, Material end, Material fallback) {

    /** Last-resort material used when even the configured fallback is unusable. */
    private static final Material SAFETY_NET = Material.GRASS_BLOCK;

    /**
     * Resolves the default icon material for a world.
     *
     * @param world the dominion world, may be {@code null} when it is not loaded
     * @return the configured material of that dimension, or the fallback entry
     */
    public @NotNull Material forWorld(@Nullable World world) {
        if (world == null) return fallback;
        return switch (world.getEnvironment()) {
            case NETHER -> nether;
            case THE_END -> end;
            default -> overworld;
        };
    }

    /**
     * Reads and validates the {@code icon-materials} section.
     *
     * @param section the configuration section, may be {@code null}
     * @return the resolved materials
     */
    public static @NotNull IconMaterials read(@Nullable ConfigurationSection section) {
        Material fallback = resolve(section, "fallback", SAFETY_NET);
        return new IconMaterials(
                resolve(section, "overworld", fallback),
                resolve(section, "nether", fallback),
                resolve(section, "end", fallback),
                fallback
        );
    }

    private static Material resolve(ConfigurationSection section, String key, Material fallback) {
        String raw = section == null ? null : section.getString(key);
        if (raw == null || raw.isBlank()) return fallback;
        Material material = Material.matchMaterial(raw.trim());
        if (material == null || material.isAir() || !material.isItem()) {
            XLogger.warn("Invalid icon material '{0}' for '{1}', falling back to {2}.",
                    raw, key, fallback.name());
            return fallback;
        }
        return material;
    }
}
