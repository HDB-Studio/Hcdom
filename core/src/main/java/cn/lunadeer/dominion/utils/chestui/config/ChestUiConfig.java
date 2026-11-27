package cn.lunadeer.dominion.utils.chestui.config;

import cn.lunadeer.dominion.configuration.Language.LanguageCode;
import cn.lunadeer.dominion.utils.chestui.ItemModelSupport;
import cn.lunadeer.dominion.utils.XLogger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class ChestUiConfig {
    private static final String LAYOUT_RESOURCE = "languages/chest-ui/layout.yml";
    private static final String PRESET_RESOURCE = "languages/chest-ui/icon-presets.yml";
    private static final String DEFAULT_TEXT_RESOURCE = "languages/chest-ui/texts/zh_cn.yml";
    private final JavaPlugin plugin;
    private record Snapshot(Map<String, MenuDefinition> menus, YamlConfiguration text, IconMaterials iconMaterials,
                            IconPresets iconPresets) {}
    private record LoadResult(YamlConfiguration yaml, boolean parsed) {}
    private volatile Snapshot snapshot = new Snapshot(Map.of(), new YamlConfiguration(), IconMaterials.read(null),
            IconPresets.read(null));

    public ChestUiConfig(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public synchronized void load(String language) throws IOException {
        backupLegacyDirectory();
        File root = new File(plugin.getDataFolder(), "languages/chest-ui");
        File layoutFile = new File(root, "layout.yml");
        
        saveResourceIfMissing(LAYOUT_RESOURCE, layoutFile);
        File presetFile = new File(root, "icon-presets.yml");
        saveResourceIfMissing(PRESET_RESOURCE, presetFile);
        for (LanguageCode code : LanguageCode.values()) {
            File textFile = new File(root, "texts/" + code.name() + ".yml");
            saveResourceIfMissing("languages/chest-ui/texts/" + code.name() + ".yml", textFile);
        }

        YamlConfiguration defaultLayout = loadResource(LAYOUT_RESOURCE);
        LoadResult layoutResult = loadUserOrDefault(layoutFile, defaultLayout);
        YamlConfiguration userLayout = layoutResult.yaml();
        mergeMissing(userLayout, defaultLayout);

        File selectedFile = selectTextFile(root, language);
        YamlConfiguration defaultText = loadTextDefaults(selectedFile);
        LoadResult textResult = loadUserOrDefault(selectedFile, defaultText);
        YamlConfiguration userText = textResult.yaml();
        mergeMissing(userText, defaultText);

        Map<String, MenuDefinition> loaded = new HashMap<>();
        ConfigurationSection defaults = defaultLayout.getConfigurationSection("menus");
        ConfigurationSection users = userLayout.getConfigurationSection("menus");
        if (defaults == null) throw new IOException("Default chest UI layout has no menus section");
        for (String id : defaults.getKeys(false)) {
            try {
                loaded.put(id, MenuDefinition.read(users == null ? null : users.getConfigurationSection(id)));
            } catch (Exception e) {
                XLogger.warn("Invalid chest UI menu {0}, using built-in defaults: {1}", id, e.getMessage());
                loaded.put(id, MenuDefinition.read(defaults.getConfigurationSection(id)));
            }
        }
        if (loaded.values().stream().anyMatch(MenuDefinition::hasItemModel)) {
            ItemModelSupport.warnIfUnsupported();
        }
        snapshot = new Snapshot(Map.copyOf(loaded), userText,
                IconMaterials.read(userLayout.getConfigurationSection("icon-materials")),
                IconPresets.read(presetFile));
    }

    /**
     * Preset icon list shown before the player picks a custom icon.
     * <p>
     * The file is re-read as soon as its modification time changes, so edits to
     * {@code icon-presets.yml} take effect on the next menu render without a restart.
     *
     * @return the current preset snapshot, possibly empty
     */
    public IconPresets iconPresets() {
        IconPresets current = snapshot.iconPresets();
        File file = current.file();
        if (file == null) return current;
        if (!isStale(current, file)) return current;
        synchronized (this) {
            current = snapshot.iconPresets();
            File target = current.file();
            if (target == null || !isStale(current, target)) return current;
            IconPresets reloaded = IconPresets.read(target);
            snapshot = new Snapshot(snapshot.menus(), snapshot.text(), snapshot.iconMaterials(), reloaded);
            return reloaded;
        }
    }

    private static boolean isStale(IconPresets presets, File file) {
        long modifiedAt = file.isFile() ? file.lastModified() : 0L;
        if (modifiedAt != presets.modifiedAt()) return true;
        // A preset file read before CraftEngine finished loading must be built again.
        return presets.craftEnginePending() && IconPresets.craftEngineAvailable();
    }

    /**
     * Resolved default icon materials for each dimension.
     *
     * @return the validated icon materials
     */
    public IconMaterials iconMaterials() {
        return snapshot.iconMaterials();
    }

    public MenuDefinition menu(String id) {
        MenuDefinition definition = snapshot.menus().get(id);
        if (definition == null) throw new IllegalArgumentException("Unknown chest UI menu: " + id);
        return definition;
    }

    public String text(String path) {
        return snapshot.text().getString(path, path);
    }

    public boolean hasText(String path) {
        return snapshot.text().contains(path);
    }

    public List<String> textList(String path) {
        YamlConfiguration text = snapshot.text();
        Object value = text.get(path);
        if (value instanceof List<?>) return text.getStringList(path);
        String single = text.getString(path);
        return single == null ? List.of() : List.of(single);
    }

    private void backupLegacyDirectory() {
        File legacy = new File(plugin.getDataFolder(), "languages/cui");
        if (!legacy.isDirectory()) return;
        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        File backup = new File(legacy.getParentFile(), "cui-backup-" + timestamp);
        int suffix = 1;
        while (backup.exists()) backup = new File(legacy.getParentFile(), "cui-backup-" + timestamp + "-" + suffix++);
        try {
            Files.move(legacy.toPath(), backup.toPath(), StandardCopyOption.ATOMIC_MOVE);
            XLogger.warn("Dominion chest UI has been rebuilt. Legacy CUI configuration was moved to {0}; layout and text must be configured again.", backup.getPath());
        } catch (Exception atomicFailed) {
            try {
                Files.move(legacy.toPath(), backup.toPath());
                XLogger.warn("Dominion chest UI has been rebuilt. Legacy CUI configuration was moved to {0}; layout and text must be configured again.", backup.getPath());
            } catch (Exception e) {
                XLogger.warn("Unable to back up legacy CUI directory: {0}", e.getMessage());
            }
        }
    }

    private void saveResourceIfMissing(String resource, File target) throws IOException {
        if (target.exists()) return;
        try {
            // Keep extraction consistent with the regular language files: the resource path is
            // also its path below plugins/Dominion.
            plugin.saveResource(resource, false);
        } catch (IllegalArgumentException e) {
            throw new IOException("Unable to extract bundled resource " + resource, e);
        }
    }

    private YamlConfiguration loadResource(String resource) throws IOException {
        InputStream input = plugin.getResource(resource);
        if (input == null) throw new FileNotFoundException(resource);
        try (Reader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(reader);
        }
    }

    /**
     * Loads the bundled text file matching the selected language file, so keys
     * missing from the user's file are filled with the bundled translation of
     * that language. Falls back to the bundled Simplified Chinese file for
     * languages not shipped in the jar.
     */
    private YamlConfiguration loadTextDefaults(File selectedFile) throws IOException {
        InputStream input = plugin.getResource("languages/chest-ui/texts/" + selectedFile.getName());
        if (input == null) return loadResource(DEFAULT_TEXT_RESOURCE);
        try (Reader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(reader);
        }
    }

    private LoadResult loadUserOrDefault(File file, YamlConfiguration defaults) {
        try {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(file);
            return new LoadResult(yaml, true);
        } catch (Exception e) {
            XLogger.warn("Unable to parse chest UI file {0}; using built-in defaults without overwriting it: {1}", file.getPath(), e.getMessage());
            return new LoadResult(defaults, false);
        }
    }

    static void mergeMissing(ConfigurationSection target, ConfigurationSection defaults) {
        for (String key : defaults.getKeys(false)) {
            Object defaultValue = defaults.get(key);
            if (!target.contains(key)) {
                target.set(key, defaultValue);
            } else if (defaultValue instanceof ConfigurationSection defaultSection) {
                ConfigurationSection targetSection = target.getConfigurationSection(key);
                if (targetSection != null) mergeMissing(targetSection, defaultSection);
            }
        }
    }

    static File selectTextFile(File root, String language) {
        File selected = new File(root, "texts/" + language.toLowerCase(Locale.ROOT) + ".yml");
        return selected.isFile() ? selected : new File(root, "texts/zh_cn.yml");
    }
}
