package cn.lunadeer.dominion.configuration;

import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import cn.lunadeer.dominion.flags.FlagValues;
import cn.lunadeer.dominion.utils.AtomicTextFile;
import cn.lunadeer.dominion.utils.XLogger;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

public class WorldWide {
    private static final int FLAG_SCHEMA_VERSION = 5;
    private static final String WORLD_WIDE_FILE_EXTENSION = ".yml";

    private static class WorldConfig {
        private boolean enabled = false;
        private final FlagValues<PriFlag> guestPrivilegeFlags = new FlagValues<>();
        private final FlagValues<EnvFlag> environmentFlags = new FlagValues<>();
    }

    /** Copy-on-write map: files are loaded on an async thread while gameplay reads it. */
    private static final Map<String, WorldConfig> worlds = new java.util.concurrent.ConcurrentHashMap<>();

    private static WorldConfig worldConfig(World world) {
        return worlds.getOrDefault(world.getName(), worlds.get("default"));
    }

    public static boolean isWorldWideEnabled(World world) {
        return worldConfig(world).enabled;
    }

    public static @Nullable Map<EnvFlag, Boolean> getEnvironmentFlagValue(World world) {
        return worldConfig(world).environmentFlags.asMap();
    }

    public static boolean getEnvFlagValue(World world, @NotNull EnvFlag flag) {
        return worldConfig(world).environmentFlags.get(flag);
    }

    public static @Nullable Map<PriFlag, Boolean> getGuestPrivilegeFlagValue(World world) {
        return worldConfig(world).guestPrivilegeFlags.asMap();
    }

    public static boolean getGuestFlagValue(World world, @NotNull PriFlag flag) {
        return worldConfig(world).guestPrivilegeFlags.get(flag);
    }

    protected static void loadWorld(File file) throws IOException {
        if (!isWorldWideFile(file.toPath())) return;
        loadWorld(file, stripExtension(file.getName()));
    }

    private static void loadWorld(File file, String worldName) throws IOException {

        // Build a fresh config and publish it at the end: readers then see either the old
        // complete snapshot or the new one, never a half-loaded world.
        WorldConfig world = new WorldConfig();

        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        world.enabled = config.getBoolean("enabled", false);
        int schemaVersion = config.getInt("flag-schema-version", 1);
        boolean changed = false;

        for (Flag flag : Flags.getActiveFlags()) {
            if (flag.getFlagName().equals(Flags.ADMIN.getFlagName())) continue; // not handle admin flag for world-wide config

            if (!config.contains(flag.getConfigurationNameKey())) {
                boolean value = migratedValue(config, flag, schemaVersion < FLAG_SCHEMA_VERSION);
                if (schemaVersion < FLAG_SCHEMA_VERSION && Flags.preserveAllowedSpawnEggValue(flag)) value = true;
                config.set(flag.getConfigurationNameKey(), value);
                changed = true;
            }
            if (flag instanceof PriFlag priFlag) {
                world.guestPrivilegeFlags.set(priFlag, config.getBoolean(flag.getConfigurationNameKey(), flag.getDefaultValue()));
            } else if (flag instanceof EnvFlag envFlag) {
                world.environmentFlags.set(envFlag, config.getBoolean(flag.getConfigurationNameKey(), flag.getDefaultValue()));
            }
        }

        if (schemaVersion < FLAG_SCHEMA_VERSION) {
            config.set("flag-schema-version", FLAG_SCHEMA_VERSION);
            changed = true;
        }
        if (changed) config.save(file);
        worlds.put(worldName, world);
    }

    private static boolean migratedValue(YamlConfiguration config, Flag flag, boolean migrateSplitFlags) {
        if (!migrateSplitFlags) return flag.getDefaultValue();
        List<Flag> sources = migrationSources(config, flag);
        if (sources.isEmpty()) return flag.getDefaultValue();
        boolean value = true;
        for (Flag source : sources) {
            value &= config.getBoolean(source.getConfigurationNameKey(), source.getMigrationDefaultValue());
        }
        return value;
    }

    private static List<Flag> migrationSources(YamlConfiguration config, Flag flag) {
        if (flag != Flags.BURN_ENTITY_FIRE && flag != Flags.BURN_ENTITY_LAVA) {
            return Flags.getLegacySources(flag);
        }
        if (config.contains(Flags.BURN_ENTITY.getConfigurationNameKey())) {
            return List.of(Flags.BURN_ENTITY);
        }
        if (config.contains(Flags.BURN.getConfigurationNameKey())) {
            return List.of(Flags.BURN);
        }
        return List.of(Flags.BURN_ENTITY);
    }

    static void loadWorldFiles(File rootPath) throws IOException {
        Path root = rootPath.toPath().toAbsolutePath().normalize();
        try (Stream<Path> files = Files.walk(root)) {
            files.filter(WorldWide::isWorldWideFile)
                    .forEach(file -> {
                        try {
                            loadWorld(file.toFile(), getWorldName(root, file));
                        } catch (IOException e) {
                            XLogger.error(e);
                        }
                    });
        }
    }

    private static boolean isWorldWideFile(Path path) {
        if (!Files.isRegularFile(path)) return false;
        Path fileName = path.getFileName();
        if (fileName == null) return false;
        String name = fileName.toString();
        return name.length() > WORLD_WIDE_FILE_EXTENSION.length()
                && name.endsWith(WORLD_WIDE_FILE_EXTENSION);
    }

    private static String getWorldName(Path rootPath, Path file) {
        String relativePath = rootPath.relativize(file.toAbsolutePath().normalize()).toString();
        return stripExtension(relativePath).replace(File.separatorChar, '/');
    }

    private static String stripExtension(String fileName) {
        return fileName.substring(0, fileName.length() - WORLD_WIDE_FILE_EXTENSION.length());
    }

    protected static void saveWorld(File worldWideRootPath, String worldName) throws IOException {
        WorldConfig world = new WorldConfig();
        if (worlds.containsKey(worldName)) world = worlds.get(worldName);

        File worldWideFile = new File(worldWideRootPath, worldName + ".yml");
        YamlConfiguration config = YamlConfiguration.loadConfiguration(worldWideFile);

        if (config.get("enabled") == null) {
            config.setInlineComments("enabled", List.of("Enable or disable world-wide dominion for this world"));
        }
        config.set("enabled", world.enabled);
        config.set("flag-schema-version", FLAG_SCHEMA_VERSION);

        for (Flag flag : Flags.getActiveFlags()) {
            if (flag.getFlagName().equals(Flags.ADMIN.getFlagName())) continue;

            if (config.get(flag.getConfigurationNameKey()) == null) {
                config.setInlineComments(flag.getConfigurationNameKey(), List.of(flag.getDisplayName() + " - " + flag.getDescription()));
            }
            config.set(flag.getConfigurationNameKey(), flag.getDefaultValue());
        }

        config.save(worldWideFile);
    }

    public static void load(CommandSender sender, JavaPlugin plugin) throws IOException {
        File rootPath = new File(plugin.getDataFolder(), "world-wide");
        if (!rootPath.exists()) {
            // create the root directory if it does not exist
            if (!rootPath.mkdirs()) {
                throw new RuntimeException("Failed to create world-wide dominion directory: " + rootPath.getAbsolutePath());
            }
        }
        loadWorldFiles(rootPath);
        
        // ensure to have a default world-wide setting to fallback
        if (worlds.size() <= 0 || !worlds.containsKey("default")) {
            worlds.put("default", new WorldConfig());
            saveWorld(rootPath, "default");
        }
    }

    private record PreparedWorld(String name, WorldConfig config, Path path,
                                 AtomicTextFile.Snapshot snapshot, byte[] bytes) {
    }

    /**
     * Forces one flag to a value in every loaded world-wide file.
     * <p>
     * Files that already store the target value are left untouched, so repeated runs do not
     * rewrite or re-timestamp anything. Every file is prepared before the first write; a write
     * failure restores the files already replaced and leaves the in-memory values unchanged.
     *
     * @param rootPath the {@code world-wide} directory
     * @param flag     the flag to override
     * @param value    the value to enforce
     * @return the number of files actually rewritten
     * @throws IOException when a file cannot be read or written
     */
    public static int forceFlag(File rootPath, Flag flag, boolean value) throws IOException {
        List<PreparedWorld> changed = new ArrayList<>();
        for (Map.Entry<String, WorldConfig> entry : worlds.entrySet()) {
            WorldConfig world = entry.getValue();
            Path path = new File(rootPath, entry.getKey() + ".yml").toPath();
            if (!Files.isRegularFile(path)) continue;
            // Compare against the file on disk: the file may have been edited outside the
            // plugin since it was loaded, so the in-memory value alone is not trustworthy.
            if (readDiskValue(path, flag) == value) continue;
            AtomicTextFile.Snapshot snapshot = AtomicTextFile.read(path);
            byte[] updated = patchFlagValue(path, snapshot, flag.getConfigurationNameKey(), value);
            changed.add(new PreparedWorld(entry.getKey(), world, path, snapshot, updated));
        }
        if (changed.isEmpty()) {
            syncMemory(flag, value);
            return 0;
        }

        List<PreparedWorld> written = new ArrayList<>();
        try {
            for (PreparedWorld prepared : changed) {
                AtomicTextFile.write(prepared.path(), prepared.bytes());
                written.add(prepared);
            }
        } catch (IOException exception) {
            for (PreparedWorld prepared : written) {
                try {
                    AtomicTextFile.write(prepared.path(), prepared.snapshot().raw());
                } catch (IOException restoreFailure) {
                    XLogger.warn("Failed to restore {0}: {1}",
                            prepared.path(), restoreFailure.getMessage());
                }
            }
            throw exception;
        }
        syncMemory(flag, value);
        return changed.size();
    }

    private static void syncMemory(Flag flag, boolean value) {
        for (WorldConfig world : worlds.values()) {
            setValue(world, flag, value);
        }
    }

    /** Reads the flag value actually stored in a world-wide file. */
    private static boolean readDiskValue(Path path, Flag flag) {
        YamlConfiguration config = YamlConfiguration.loadConfiguration(path.toFile());
        return config.getBoolean(flag.getConfigurationNameKey(), flag.getDefaultValue());
    }

    private static void setValue(WorldConfig world, Flag flag, boolean value) {
        if (flag instanceof PriFlag priFlag) {
            world.guestPrivilegeFlags.set(priFlag, value);
        } else {
            world.environmentFlags.set((EnvFlag) flag, value);
        }
    }

    private static byte[] patchFlagValue(Path file, AtomicTextFile.Snapshot snapshot,
                                         String path, boolean value) throws IOException {
        List<String> lines = new ArrayList<>(snapshot.lines());
        String[] parts = path.split("\\.");
        int from = 0;
        // The file may use any indentation width, so each level only requires "deeper than
        // the parent" instead of a fixed two-space step.
        int parentIndent = -1;
        for (int depth = 0; depth < parts.length; depth++) {
            int index = findKey(lines, from, parentIndent, parts[depth]);
            if (index < 0) {
                return patchWithYaml(file, path, value);
            }
            if (depth == parts.length - 1) {
                String updated = replaceBoolean(lines.get(index), value);
                if (updated == null) {
                    return patchWithYaml(file, path, value);
                }
                lines.set(index, updated);
                return AtomicTextFile.encode(snapshot, lines);
            }
            from = index + 1;
            parentIndent = indentOf(lines.get(index));
        }
        return patchWithYaml(file, path, value);
    }

    private static int findKey(List<String> lines, int from, int parentIndent, String key) {
        String expected = key + ":";
        for (int index = from; index < lines.size(); index++) {
            String line = lines.get(index);
            if (line.isBlank()) continue;
            int lineIndent = indentOf(line);
            if (lineIndent <= parentIndent) return -1;
            if (line.trim().startsWith(expected)) return index;
        }
        return -1;
    }

    private static int indentOf(String line) {
        int indent = 0;
        while (indent < line.length() && line.charAt(indent) == ' ') indent++;
        return indent;
    }

    private static @Nullable String replaceBoolean(String line, boolean value) {
        int colon = line.indexOf(':');
        if (colon < 0) return null;
        String rest = line.substring(colon + 1);
        int comment = rest.indexOf('#');
        String suffix = comment >= 0 ? " " + rest.substring(comment).trim() : "";
        return line.substring(0, colon + 1) + " " + value + suffix;
    }

    private static byte[] patchWithYaml(Path file, String path, boolean value) throws IOException {
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file.toFile());
        config.set(path, value);
        Path temporary = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
        try {
            config.save(temporary.toFile());
            return Files.readAllBytes(temporary);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

}
