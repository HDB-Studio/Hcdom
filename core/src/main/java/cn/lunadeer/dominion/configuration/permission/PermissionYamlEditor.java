package cn.lunadeer.dominion.configuration.permission;

import cn.lunadeer.dominion.utils.AtomicTextFile;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Edits one option field in {@code permissions.yml} while keeping every other byte intact.
 * <p>
 * The file is never serialized through Bukkit's YAML writer, so comments, ordering, blank
 * lines and line separators survive. The patched document is validated with the normal
 * permission schema before it is written.
 */
public final class PermissionYamlEditor {

    /** Editable option fields. */
    public enum Field {
        DEFAULT("default"),
        ENABLED("enabled");

        private final String key;

        Field(String key) {
            this.key = key;
        }

        public @NotNull String key() {
            return key;
        }

        /**
         * Parses a field name.
         *
         * @param input the user input
         * @return the field, or {@code null} when unknown
         */
        public static @Nullable Field parse(String input) {
            if (input == null) return null;
            for (Field field : values()) {
                if (field.key.equalsIgnoreCase(input.trim())) return field;
            }
            return null;
        }
    }

    /**
     * A validated, not yet written change.
     *
     * @param snapshot the original file
     * @param lines    the patched lines
     * @param schema   the schema parsed from the patched lines
     */
    public record Prepared(@NotNull AtomicTextFile.Snapshot snapshot,
                           @NotNull List<String> lines,
                           @NotNull PermissionSchema schema) {
        public Prepared {
            lines = List.copyOf(lines);
        }
    }

    private PermissionYamlEditor() {
    }

    /**
     * Builds and validates the patched document without touching the file.
     *
     * @param file     the active {@code permissions.yml}
     * @param optionId the stable option id
     * @param field    the field to change
     * @param value    the new value
     * @return the prepared change
     * @throws IOException               when the file cannot be read
     * @throws PermissionConfigException when the patched document is invalid
     */
    public static @NotNull Prepared prepare(@NotNull Path file, @NotNull String optionId,
                                            @NotNull Field field, boolean value)
            throws IOException, PermissionConfigException {
        AtomicTextFile.Snapshot snapshot = AtomicTextFile.read(file);
        List<String> patched = patch(snapshot.lines(), optionId, field, value);
        if (patched.equals(snapshot.lines())) {
            return new Prepared(snapshot, patched, PermissionConfigLoader.parse(load(patched)));
        }
        YamlConfiguration yaml = load(patched);
        PermissionSchema schema = PermissionConfigLoader.parse(yaml);
        PermissionOption option = schema.option(optionId);
        if (option == null) {
            throw error("option '" + optionId + "' is not declared in " + PermissionConfigLoader.FILE_NAME);
        }
        boolean actual = field == Field.DEFAULT ? option.defaultValue() : option.enabled();
        if (actual != value) {
            throw error("patched " + optionId + "." + field.key() + " is still " + actual);
        }
        return new Prepared(snapshot, patched, schema);
    }

    /**
     * Atomically writes a prepared change.
     * <p>
     * The file is re-read first: when another process edited it after {@link #prepare}, the
     * write is refused instead of overwriting the newer content.
     *
     * @param file     the target file
     * @param prepared the prepared change
     * @throws IOException when the file cannot be read or written, or changed externally
     */
    public static void commit(@NotNull Path file, @NotNull Prepared prepared) throws IOException {
        if (isUnchanged(prepared)) return;
        if (!java.util.Arrays.equals(java.nio.file.Files.readAllBytes(file), prepared.snapshot().raw())) {
            throw new IOException(PermissionConfigLoader.FILE_NAME
                    + " changed on disk since it was read; reload and retry");
        }
        AtomicTextFile.write(file, AtomicTextFile.encode(prepared.snapshot(), prepared.lines()));
    }

    /**
     * Restores the bytes captured before the edit.
     *
     * @param file     the target file
     * @param prepared the prepared change
     * @throws IOException when the file cannot be written
     */
    public static void restore(@NotNull Path file, @NotNull Prepared prepared) throws IOException {
        AtomicTextFile.write(file, prepared.snapshot().raw());
    }

    /**
     * Returns whether the prepared change would not alter the file.
     *
     * @param prepared the prepared change
     * @return {@code true} when the target field already holds the requested value
     */
    public static boolean isUnchanged(@NotNull Prepared prepared) {
        return prepared.lines().equals(prepared.snapshot().lines());
    }

    private static YamlConfiguration load(List<String> lines) throws PermissionConfigException {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(String.join("\n", lines));
        } catch (InvalidConfigurationException exception) {
            throw error("patched file is not valid YAML: " + exception.getMessage());
        }
        return yaml;
    }

    private static List<String> patch(List<String> original, String optionId, Field field, boolean value)
            throws PermissionConfigException {
        List<String> lines = new ArrayList<>(original);
        int keyIndex = -1;
        int optionIndent = -1;
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index);
            // The option indent is read from the file instead of assuming a fixed layout.
            if (line.trim().equals(optionId + ":")) {
                if (keyIndex >= 0) {
                    throw error("option '" + optionId + "' is declared more than once");
                }
                keyIndex = index;
                optionIndent = indentOf(line);
            }
        }
        if (keyIndex < 0) {
            throw error("option '" + optionId + "' is not declared in " + PermissionConfigLoader.FILE_NAME);
        }

        int end = keyIndex;
        for (int index = keyIndex + 1; index < lines.size(); index++) {
            String line = lines.get(index);
            if (line.isBlank()) continue;
            if (indentOf(line) <= optionIndent) break;
            end = index;
        }

        // Direct children are the shallowest lines inside the option block; nested mappings
        // such as 'messages:' are deeper and must not be mistaken for 'default'/'enabled'.
        int childIndent = -1;
        for (int index = keyIndex + 1; index <= end; index++) {
            String line = lines.get(index);
            if (line.isBlank()) continue;
            int indent = indentOf(line);
            if (indent <= optionIndent) continue;
            if (childIndent < 0 || indent < childIndent) childIndent = indent;
        }

        int defaultIndex = -1;
        int enabledIndex = -1;
        for (int index = keyIndex + 1; index <= end; index++) {
            String line = lines.get(index);
            if (indentOf(line) != childIndent) continue;
            String trimmed = line.trim();
            if (trimmed.startsWith("default:")) {
                if (defaultIndex >= 0) throw error(optionId + " declares 'default' more than once");
                defaultIndex = index;
            } else if (trimmed.startsWith("enabled:")) {
                if (enabledIndex >= 0) throw error(optionId + " declares 'enabled' more than once");
                enabledIndex = index;
            }
        }
        if (defaultIndex < 0) {
            throw error(optionId + " has no 'default' field");
        }

        int target = field == Field.DEFAULT ? defaultIndex : enabledIndex;
        if (target < 0) {
            lines.add(defaultIndex + 1, " ".repeat(childIndent) + "enabled: " + value);
            return lines;
        }
        String replaced = replaceBoolean(lines.get(target), value);
        if (replaced == null) {
            throw error(optionId + "." + field.key() + " is not a plain true/false value");
        }
        lines.set(target, replaced);
        return lines;
    }

    private static @Nullable String replaceBoolean(String line, boolean value) {
        int colon = line.indexOf(':');
        if (colon < 0) return null;
        String rest = line.substring(colon + 1);
        if (!rest.trim().matches("(true|false)(\\s*#.*)?")) return null;
        int comment = rest.indexOf('#');
        String suffix = comment >= 0 ? " " + rest.substring(comment).trim() : "";
        return line.substring(0, colon + 1) + " " + value + suffix;
    }

    private static int indentOf(String line) {
        int indent = 0;
        while (indent < line.length() && line.charAt(indent) == ' ') indent++;
        return indent;
    }

    private static PermissionConfigException error(String message) {
        return new PermissionConfigException(List.of(message));
    }
}
