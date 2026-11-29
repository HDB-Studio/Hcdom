package cn.lunadeer.dominion.configuration.permission;

import cn.lunadeer.dominion.utils.XLogger;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.Objects;

/**
 * Loads {@code permissions.yml} from disk and validates it.
 * <p>
 * When the file does not exist yet the bundled template is copied into the
 * plugin data folder, so operators always receive a complete, documented
 * starting point.
 */
public final class PermissionConfigLoader {

    /** File name inside the plugin data folder and the plugin jar. */
    public static final String FILE_NAME = "permissions.yml";

    private PermissionConfigLoader() {
    }

    /**
     * Loads and validates the permission schema.
     *
     * @param file            target file in the plugin data folder
     * @param bundledTemplate template stream, or {@code null} when none is bundled
     * @return the validated schema
     * @throws IOException              when the template cannot be copied or the file cannot be read
     * @throws PermissionConfigException when the file content is invalid
     */
    public static @NotNull PermissionSchema load(@NotNull File file,
                                                 @Nullable InputStream bundledTemplate) throws IOException {
        Objects.requireNonNull(file, "file");
        if (!file.isFile()) {
            File parent = file.getParentFile();
            if (parent != null) {
                Files.createDirectories(parent.toPath());
            }
            if (bundledTemplate == null) {
                throw new IOException(FILE_NAME + " is missing and no bundled template is available");
            }
            try (InputStream template = bundledTemplate) {
                Files.copy(template, file.toPath());
            }
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        PermissionSchema schema = parse(yaml);
        for (String path : PermissionConfigValidator.collectUnknownOptionFields(yaml)) {
            XLogger.warn("{0}: {1} is not a recognized permission option field and is ignored",
                    FILE_NAME, path);
        }
        PermissionSourceIndex.update(file);
        return schema;
    }

    /**
     * Parses and validates an in-memory YAML document. Useful for tests and
     * for reload commands that already hold the document.
     *
     * @param yaml the parsed YAML document
     * @return the validated schema
     * @throws PermissionConfigException when the document is invalid
     */
    public static @NotNull PermissionSchema parse(@NotNull YamlConfiguration yaml) {
        return PermissionConfigValidator.validate(Objects.requireNonNull(yaml, "yaml"));
    }
}
