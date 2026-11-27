package cn.lunadeer.dominion.utils;

import cn.lunadeer.dominion.api.dtos.DominionDTO;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Base64;

/**
 * Serializes dominion icons and resolves the per-dimension default icon.
 */
public final class ItemIcons {

    private ItemIcons() {
    }

    /**
     * Serializes an item with all of its metadata into a Base64 string.
     *
     * @param item the item to serialize
     * @return the Base64 payload
     * @throws IllegalStateException if the item cannot be serialized
     */
    public static @NotNull String encode(@NotNull ItemStack item) {
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream();
             BukkitObjectOutputStream out = new BukkitObjectOutputStream(bytes)) {
            out.writeObject(item);
            out.flush();
            return Base64.getEncoder().encodeToString(bytes.toByteArray());
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize dominion icon: " + e.getMessage(), e);
        }
    }

    /**
     * Deserializes an item previously encoded by {@link #encode(ItemStack)}.
     *
     * @param data the Base64 payload
     * @return the restored item, or {@code null} when the payload is empty or invalid
     */
    public static @Nullable ItemStack decode(@Nullable String data) {
        if (data == null || data.isEmpty()) return null;
        try (ByteArrayInputStream bytes = new ByteArrayInputStream(Base64.getDecoder().decode(data));
             BukkitObjectInputStream in = new BukkitObjectInputStream(bytes)) {
            Object value = in.readObject();
            return value instanceof ItemStack item ? item : null;
        } catch (Exception e) {
            XLogger.warn("Failed to read dominion icon: {0}", e.getMessage());
            return null;
        }
    }

    /**
     * Creates the default icon item from a configured material.
     * <p>
     * The material is validated once more here so that an unusable value can never
     * produce a broken menu slot.
     *
     * @param material the configured material, may be {@code null}
     * @return the default icon
     */
    public static @NotNull ItemStack defaultIcon(@Nullable Material material) {
        return new ItemStack(material == null || material.isAir() || !material.isItem()
                ? Material.GRASS_BLOCK : material);
    }

    /**
     * Resolves the icon that should be rendered for a dominion.
     *
     * @param dominion        the dominion, may be {@code null}
     * @param defaultMaterial the configured default material of the dominion's dimension
     * @return the custom icon when present, otherwise the configured default icon
     */
    public static @NotNull ItemStack displayIcon(@Nullable DominionDTO dominion, @Nullable Material defaultMaterial) {
        if (dominion == null) return defaultIcon(defaultMaterial);
        ItemStack custom = dominion.getIcon();
        return custom == null ? defaultIcon(defaultMaterial) : custom;
    }
}
