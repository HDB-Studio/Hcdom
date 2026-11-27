package cn.lunadeer.dominion.configuration.permission;

import cn.lunadeer.dominion.utils.XLogger;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Dynamically indexes the line ranges of entries in {@code permissions.yml}.
 * <p>
 * The index is rebuilt from the real file on every successful load/reload, so
 * menu lore always points at the current line numbers instead of hard-coded
 * values.
 */
public final class PermissionSourceIndex {

    /** One 1-based, inclusive line range. */
    public record Range(int start, int end) {
        /**
         * Returns the range in {@code start-end} form.
         *
         * @return a display-friendly range
         */
        public @NotNull String display() {
            return start + "-" + end;
        }
    }

    private static volatile Map<String, Range> optionRanges = Map.of();
    private static volatile Map<String, Range> groupRanges = Map.of();

    private PermissionSourceIndex() {
    }

    /**
     * Rebuilds the index from the real configuration file.
     *
     * @param file the active {@code permissions.yml}
     */
    public static void update(@NotNull File file) {
        try {
            List<String> lines = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
            Map<String, Range> options = new LinkedHashMap<>();
            Map<String, Range> groups = new LinkedHashMap<>();
            String category = null;
            for (int index = 0; index < lines.size(); index++) {
                String line = lines.get(index);
                int indent = indentOf(line);
                String trimmed = line.trim();
                if (indent == 2 && (trimmed.equals("environment:") || trimmed.equals("privilege:"))) {
                    category = trimmed.substring(0, trimmed.length() - 1);
                    continue;
                }
                if (indent == 6 && isKey(trimmed) && category != null) {
                    String id = keyOf(trimmed);
                    groups.put(category + ":" + id, rangeOf(lines, index, indent));
                } else if (indent == 10 && isKey(trimmed) && category != null) {
                    String id = keyOf(trimmed);
                    options.put(id, rangeOf(lines, index, indent));
                }
            }
            optionRanges = Map.copyOf(options);
            groupRanges = Map.copyOf(groups);
        } catch (IOException exception) {
            XLogger.warn("Failed to index {0}: {1}",
                    PermissionConfigLoader.FILE_NAME, exception.getMessage());
        }
    }

    /**
     * Looks up an option entry by its stable flag id.
     *
     * @param optionId the flag id
     * @return the entry line range, or empty when it is not declared
     */
    public static @NotNull Optional<Range> option(@NotNull String optionId) {
        return Optional.ofNullable(optionRanges.get(optionId));
    }

    /**
     * Looks up a group entry by its category and group id.
     *
     * @param category {@code environment} or {@code privilege}
     * @param groupId  the group id
     * @return the entry line range, or empty for dynamic groups such as {@code ungrouped}
     */
    public static @NotNull Optional<Range> group(@NotNull String category, @NotNull String groupId) {
        return Optional.ofNullable(groupRanges.get(category + ":" + groupId));
    }

    private static Range rangeOf(List<String> lines, int keyIndex, int keyIndent) {
        int start = keyIndex;
        // Include the Chinese comment block directly above the key.
        while (start > 0) {
            String previous = lines.get(start - 1);
            if (indentOf(previous) == keyIndent && previous.trim().startsWith("#")) {
                start--;
            } else {
                break;
            }
        }
        int end = keyIndex;
        for (int index = keyIndex + 1; index < lines.size(); index++) {
            String line = lines.get(index);
            if (line.isBlank()) {
                continue;
            }
            if (indentOf(line) <= keyIndent) {
                break;
            }
            end = index;
        }
        return new Range(start + 1, end + 1);
    }

    private static int indentOf(String line) {
        int indent = 0;
        while (indent < line.length() && line.charAt(indent) == ' ') {
            indent++;
        }
        return indent;
    }

    private static boolean isKey(String trimmed) {
        return trimmed.length() > 1 && trimmed.endsWith(":")
                && trimmed.indexOf(':') == trimmed.length() - 1;
    }

    private static String keyOf(String trimmed) {
        return trimmed.substring(0, trimmed.length() - 1);
    }
}
