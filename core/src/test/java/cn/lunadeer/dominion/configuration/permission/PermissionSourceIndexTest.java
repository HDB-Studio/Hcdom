package cn.lunadeer.dominion.configuration.permission;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PermissionSourceIndexTest {

    @Test
    void indexesOptionAndGroupRangesFromTheRealFile() throws Exception {
        File file = bundledTemplate();
        PermissionSourceIndex.update(file);
        List<String> lines = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);

        PermissionSourceIndex.Range option = PermissionSourceIndex.option("animal_spawn").orElseThrow();
        String optionBlock = String.join("\n", lines.subList(option.start() - 1, option.end()));
        assertTrue(optionBlock.contains("animal_spawn:"));
        assertTrue(optionBlock.contains("display-name: Animal Spawn"));
        assertFalse(optionBlock.contains("animal_breed:"));
        assertTrue(lines.get(option.start() - 1).contains("动物生成"));

        PermissionSourceIndex.Range group = PermissionSourceIndex.group("environment", "spawning").orElseThrow();
        String groupBlock = String.join("\n", lines.subList(group.start() - 1, group.end()));
        assertTrue(groupBlock.contains("spawning:"));
        assertTrue(groupBlock.contains("animal_spawn:"));

        assertTrue(PermissionSourceIndex.group("environment", "ungrouped").isEmpty());
    }

    @Test
    void lineRangesFollowTheRealFileInsteadOfHardCodedNumbers() throws Exception {
        File original = bundledTemplate();
        PermissionSourceIndex.update(original);
        PermissionSourceIndex.Range before = PermissionSourceIndex.option("animal_spawn").orElseThrow();

        Path shifted = Files.createTempFile("permissions-shifted", ".yml");
        try {
            String content = "# shifted line 1\n# shifted line 2\n"
                    + Files.readString(original.toPath(), StandardCharsets.UTF_8);
            Files.writeString(shifted, content, StandardCharsets.UTF_8);

            PermissionSourceIndex.update(shifted.toFile());
            PermissionSourceIndex.Range after = PermissionSourceIndex.option("animal_spawn").orElseThrow();

            assertEquals(before.start() + 2, after.start());
            assertEquals(before.end() + 2, after.end());
        } finally {
            Files.deleteIfExists(shifted);
        }
    }

    private static File bundledTemplate() throws Exception {
        URL url = PermissionSourceIndexTest.class.getResource("/permissions.yml");
        assertNotNull(url, "bundled permissions.yml resource");
        return Paths.get(url.toURI()).toFile();
    }
}
