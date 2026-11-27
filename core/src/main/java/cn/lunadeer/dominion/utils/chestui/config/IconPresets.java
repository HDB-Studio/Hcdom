package cn.lunadeer.dominion.utils.chestui.config;

import cn.lunadeer.dominion.utils.LegacyToMiniMessage;
import cn.lunadeer.dominion.utils.XLogger;
import cn.lunadeer.dominion.utils.chestui.ItemModelSupport;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Loads the preset icon list from {@code languages/chest-ui/icon-presets.yml}.
 * <p>
 * Each entry is either a vanilla item ({@code material} plus optional meta) or a
 * CraftEngine item ({@code craft-engine: namespace:id}), in which case CraftEngine builds
 * the item so every CE attribute (name, model, enchantments, attributes, lore) is preserved.
 * The file is re-read automatically when its modification time changes, so edits take
 * effect without restarting or recompiling.
 */
public final class IconPresets {

    private static final String GLINT_ENCHANTMENT = "UNBREAKING";
    /** Resolved lazily so CraftEngine may load before or after hcdom. */
    private static volatile Method ceById;
    private static volatile Method ceBuild;
    private static volatile long ceCheckedAt;
    private static volatile boolean ceAvailable;
    private static final long CE_CHECK_INTERVAL_MS = 5_000L;

    /**
     * A single preset entry.
     *
     * @param id   the configured identifier, used in log messages
     * @param item the built icon, never {@code null}
     */
    public record Preset(@NotNull String id, @NotNull ItemStack item) {
        /** Returns a defensive copy so callers cannot mutate the cached icon. */
        @Override
        public @NotNull ItemStack item() {
            return item.clone();
        }
    }

    private final File file;
    private final List<Preset> presets;
    private final long modifiedAt;
    private final boolean craftEnginePending;

    private IconPresets(@Nullable File file, List<Preset> presets, long modifiedAt) {
        this(file, presets, modifiedAt, false);
    }

    private IconPresets(@Nullable File file, List<Preset> presets, long modifiedAt, boolean craftEnginePending) {
        this.file = file;
        this.presets = List.copyOf(presets);
        this.modifiedAt = modifiedAt;
        this.craftEnginePending = craftEnginePending;
    }

    public @NotNull List<Preset> presets() {
        return presets;
    }

    /**
     * Whether some entries were configured with {@code craft-engine} while the
     * CraftEngine API was not reachable yet. The caller should rebuild the presets
     * once {@link #craftEngineAvailable()} becomes {@code true}.
     *
     * @return {@code true} when a rebuild is needed
     */
    public boolean craftEnginePending() {
        return craftEnginePending;
    }

    /**
     * Whether the CraftEngine API can be reached right now.
     * <p>
     * The lookup result is cached briefly so a server without CraftEngine does not pay for
     * two failed class lookups on every menu render.
     *
     * @return {@code true} when CraftEngine is installed and its item API is usable
     */
    public static boolean craftEngineAvailable() {
        long now = System.currentTimeMillis();
        if (now - ceCheckedAt < CE_CHECK_INTERVAL_MS) return ceAvailable;
        ceAvailable = craftEngineById() != null && craftEngineBuild() != null;
        ceCheckedAt = now;
        return ceAvailable;
    }

    /**
     * Reads the preset file.
     *
     * @param file the preset configuration file, or {@code null} when none is available yet
     * @return the loaded presets, empty when the file is missing or invalid
     */
    public static @NotNull IconPresets read(@Nullable File file) {
        if (file == null) return new IconPresets(null, List.of(), 0L);
        long modifiedAt = file.isFile() ? file.lastModified() : 0L;
        if (!file.isFile()) return new IconPresets(file, List.of(), modifiedAt);
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
        } catch (Exception e) {
            XLogger.warn("Unable to parse icon presets {0}: {1}", file.getPath(), e.getMessage());
            return new IconPresets(file, List.of(), modifiedAt);
        }
        List<Preset> presets = new ArrayList<>();
        List<?> entries = yaml.getList("presets");
        if (entries == null) return new IconPresets(file, List.of(), modifiedAt);
        boolean craftEngineReady = craftEngineAvailable();
        boolean craftEnginePending = false;
        for (int index = 0; index < entries.size(); index++) {
            Object raw = entries.get(index);
            ConfigurationSection section = raw instanceof Map<?, ?> map ? asSection(map)
                    : raw instanceof ConfigurationSection value ? value : null;
            if (section == null) continue;
            String id = section.getString("id", "preset-" + (index + 1));
            String craftEngineId = section.getString("craft-engine");
            if (!craftEngineReady && craftEngineId != null && !craftEngineId.isBlank()) {
                craftEnginePending = true;
            }
            ItemStack item = build(section);
            if (item == null) {
                XLogger.warn("Skipped icon preset '{0}': no usable material or craft-engine item.", id);
                continue;
            }
            presets.add(new Preset(id, item));
        }
        if (presets.isEmpty()) {
            XLogger.warn("Icon preset file {0} contains no usable entries.", file.getPath());
        }
        return new IconPresets(file, presets, modifiedAt, craftEnginePending);
    }

    /**
     * Returns the modification timestamp this snapshot was built from.
     *
     * @return the timestamp, or {@code 0} when the file does not exist
     */
    public long modifiedAt() {
        return modifiedAt;
    }

    /**
     * Returns the file this snapshot was built from.
     *
     * @return the preset configuration file, or {@code null} when none is available yet
     */
    public @Nullable File file() {
        return file;
    }

    private static @Nullable ItemStack build(ConfigurationSection section) {
        String craftEngineId = section.getString("craft-engine");
        if (craftEngineId != null && !craftEngineId.isBlank()) {
            ItemStack ceItem = buildCraftEngineItem(craftEngineId.trim());
            if (ceItem != null) return ceItem;
            XLogger.warn("CraftEngine item '{0}' is unavailable; falling back to the configured material.",
                    craftEngineId);
        }
        return buildVanillaItem(section);
    }

    private static ConfigurationSection asSection(Map<?, ?> raw) {
        YamlConfiguration section = new YamlConfiguration();
        copyInto(section, raw);
        return section;
    }

    /** Nested maps inside a YAML list stay raw maps, so they are converted into sections here. */
    private static void copyInto(ConfigurationSection target, Map<?, ?> raw) {
        for (Map.Entry<?, ?> entry : raw.entrySet()) {
            if (entry.getKey() == null) continue;
            String key = String.valueOf(entry.getKey());
            Object value = entry.getValue();
            if (value instanceof Map<?, ?> nested) {
                copyInto(target.createSection(key), nested);
            } else {
                target.set(key, value);
            }
        }
    }

    private static @Nullable ItemStack buildVanillaItem(ConfigurationSection section) {
        Material material = resolveMaterial(section);
        if (material == null) return null;
        int amount = Math.max(1, Math.min(64, section.getInt("amount", 1)));
        ItemStack item = new ItemStack(material, amount);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;

        String displayName = section.getString("display-name");
        if (displayName != null && !displayName.isBlank()) {
            meta.displayName(LegacyToMiniMessage.parse(displayName)
                    .decoration(TextDecoration.ITALIC, false));
        }
        List<String> lore = section.getStringList("lore");
        if (!lore.isEmpty()) {
            meta.lore(lore.stream()
                    .map(line -> LegacyToMiniMessage.parse(line)
                            .decoration(TextDecoration.ITALIC, false))
                    .toList());
        }
        if (section.contains("custom-model-data")) {
            meta.setCustomModelData(section.getInt("custom-model-data"));
        }
        // CraftEngine's `model.path` is the item model resource key, so it maps 1:1 here.
        String model = section.getString("model.path", section.getString("item-model"));
        ItemModelSupport.apply(meta, ItemModelSupport.normalizeConfiguredModel(model));
        if (section.getBoolean("glow", false)) {
            Enchantment glint = glint();
            if (glint != null) meta.addEnchant(glint, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        }
        applyEnchantments(meta, section);
        item.setItemMeta(meta);
        return item;
    }

    private static void applyEnchantments(ItemMeta meta, ConfigurationSection section) {
        ConfigurationSection enchantments = section.getConfigurationSection("enchantments");
        if (enchantments == null) return;
        for (String key : enchantments.getKeys(false)) {
            Enchantment enchantment = resolveEnchantment(key);
            if (enchantment == null) {
                XLogger.warn("Unknown enchantment '{0}' in icon presets.", key);
                continue;
            }
            meta.addEnchant(enchantment, Math.max(1, enchantments.getInt(key, 1)), true);
        }
    }

    private static @Nullable Material resolveMaterial(ConfigurationSection section) {
        String raw = section.getString("material");
        if (raw == null || raw.isBlank()) return null;
        Material material = Material.matchMaterial(raw.trim());
        if (material == null || material.isAir() || !material.isItem()) {
            XLogger.warn("Invalid icon preset material '{0}'.", raw);
            return null;
        }
        return material;
    }

    private static @Nullable ItemStack buildCraftEngineItem(String id) {
        Method byId = craftEngineById();
        Method build = craftEngineBuild();
        if (byId == null || build == null) return null;
        try {
            Object definition = byId.invoke(null, id);
            if (definition == null) return null;
            Object built = build.invoke(definition);
            return built instanceof ItemStack item ? item : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            XLogger.warn("Unable to build CraftEngine item '{0}': {1}", id, e.getMessage());
            return null;
        }
    }

    private static @Nullable Method craftEngineById() {
        Method cached = ceById;
        if (cached != null) return cached;
        Method resolved = craftEngineMethod("net.momirealms.craftengine.bukkit.api.CraftEngineItems",
                "byId", String.class);
        if (resolved != null) ceById = resolved;
        return resolved;
    }

    private static @Nullable Method craftEngineBuild() {
        Method cached = ceBuild;
        if (cached != null) return cached;
        Method resolved = craftEngineMethod("net.momirealms.craftengine.bukkit.item.BukkitItemDefinition",
                "buildBukkitItem");
        if (resolved != null) ceBuild = resolved;
        return resolved;
    }

    /**
     * Looks a CraftEngine API method up through CraftEngine's own plugin class loader,
     * which is the only reliable way to reach another plugin's classes on Paper.
     * The class is loaded without initialization so a not-yet-ready CraftEngine
     * cannot break the icon preset file loading.
     */
    private static @Nullable Method craftEngineMethod(String className, String methodName, Class<?>... parameters) {
        try {
            Class<?> type = Class.forName(className, false, craftEngineClassLoader());
            return type.getMethod(methodName, parameters);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static @Nullable ClassLoader craftEngineClassLoader() {
        try {
            Plugin plugin = Bukkit.getPluginManager().getPlugin("CraftEngine");
            if (plugin != null) return plugin.getClass().getClassLoader();
        } catch (Throwable ignored) {
            // Bukkit is unavailable in unit tests.
        }
        return IconPresets.class.getClassLoader();
    }

    private static @Nullable Enchantment glint() {
        for (String name : new String[]{GLINT_ENCHANTMENT, "DURABILITY"}) {
            try {
                return (Enchantment) Enchantment.class.getField(name).get(null);
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
        }
        return null;
    }

    private static @Nullable Enchantment resolveEnchantment(String name) {
        Enchantment enchantment = Enchantment.getByName(name.toUpperCase(Locale.ROOT));
        if (enchantment != null) return enchantment;
        try {
            return (Enchantment) Enchantment.class.getField(name.toUpperCase(Locale.ROOT)).get(null);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }
}
