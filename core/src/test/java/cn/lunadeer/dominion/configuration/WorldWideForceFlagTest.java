package cn.lunadeer.dominion.configuration;

import cn.lunadeer.dominion.api.dtos.flag.Flags;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldWideForceFlagTest {

    @TempDir
    Path directory;

    @Test
    void onlyRewritesFilesWhoseValueDiffers() throws Exception {
        Path file = directory.resolve("force_env_test.yml");
        Files.writeString(file, String.join("\n",
                "enabled: true",
                "flag-schema-version: 5",
                "environment:",
                "  animal_spawn: false",
                "  monster_spawn: true",
                "privilege:",
                "  move: true",
                ""), StandardCharsets.UTF_8);
        WorldWide.loadWorldFiles(directory.toFile());

        assertEquals(1, WorldWide.forceFlag(directory.toFile(), Flags.ANIMAL_SPAWN, true));
        String text = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(text.contains("animal_spawn: true"));
        assertTrue(text.contains("monster_spawn: true"));
        assertTrue(text.contains("move: true"));

        byte[] afterFirstRun = Files.readAllBytes(file);
        assertEquals(0, WorldWide.forceFlag(directory.toFile(), Flags.ANIMAL_SPAWN, true));
        assertArrayEquals(afterFirstRun, Files.readAllBytes(file));
    }

    @Test
    void externalFileEditsArePickedUp() throws Exception {
        Path file = directory.resolve("force_external_test.yml");
        Files.writeString(file, String.join("\n",
                "enabled: true",
                "flag-schema-version: 5",
                "environment:",
                "  animal_spawn: true",
                ""), StandardCharsets.UTF_8);
        WorldWide.loadWorldFiles(directory.toFile());

        // Simulate an operator editing the file after it was loaded.
        Files.writeString(file, Files.readString(file, StandardCharsets.UTF_8)
                .replace("animal_spawn: true", "animal_spawn: false"), StandardCharsets.UTF_8);

        assertEquals(1, WorldWide.forceFlag(directory.toFile(), Flags.ANIMAL_SPAWN, true),
                "the on-disk value, not the cached one, decides whether a rewrite is needed");
        assertTrue(Files.readString(file, StandardCharsets.UTF_8).contains("animal_spawn: true"));
    }

    @Test
    void privilegeFlagsAreWrittenIntoThePrivilegeSection() throws Exception {
        Path file = directory.resolve("force_pri_test.yml");
        Files.writeString(file, String.join("\n",
                "enabled: true",
                "flag-schema-version: 5",
                "environment:",
                "  animal_spawn: true",
                "privilege:",
                "  move: true",
                "  pvp: false",
                ""), StandardCharsets.UTF_8);
        WorldWide.loadWorldFiles(directory.toFile());

        assertEquals(1, WorldWide.forceFlag(directory.toFile(), Flags.MOVE, false));
        String text = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(text.contains("move: false"));
        assertTrue(text.contains("pvp: false"));
    }
}
