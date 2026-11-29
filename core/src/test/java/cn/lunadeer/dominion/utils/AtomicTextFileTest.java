package cn.lunadeer.dominion.utils;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class AtomicTextFileTest {

    @TempDir
    Path directory;

    @Test
    void mixedLineEndingsArePreserved() throws Exception {
        Path file = directory.resolve("mixed.yml");
        byte[] original = "a\r\nb\nc\r\n".getBytes(StandardCharsets.UTF_8);
        Files.write(file, original);

        AtomicTextFile.Snapshot snapshot = AtomicTextFile.read(file);

        assertEquals(List.of("a", "b", "c"), snapshot.lines());
        assertArrayEquals(original, AtomicTextFile.encode(snapshot, snapshot.lines()));
    }

    @Test
    void missingTrailingNewlineIsPreserved() throws Exception {
        Path file = directory.resolve("no-trailing.yml");
        byte[] original = "a\nb".getBytes(StandardCharsets.UTF_8);
        Files.write(file, original);

        AtomicTextFile.Snapshot snapshot = AtomicTextFile.read(file);

        assertArrayEquals(original, AtomicTextFile.encode(snapshot, snapshot.lines()));
    }

    @Test
    void insertedLinesUseTheSurroundingLineEnding() throws Exception {
        Path file = directory.resolve("crlf.yml");
        Files.write(file, "a\r\nb\r\n".getBytes(StandardCharsets.UTF_8));

        AtomicTextFile.Snapshot snapshot = AtomicTextFile.read(file);
        byte[] encoded = AtomicTextFile.encode(snapshot, List.of("a", "x", "b"));

        assertArrayEquals("a\r\nx\r\nb\r\n".getBytes(StandardCharsets.UTF_8), encoded);
    }

    @Test
    void writeReplacesTheFileContent() throws Exception {
        Path file = directory.resolve("target.yml");
        Files.writeString(file, "old", StandardCharsets.UTF_8);

        AtomicTextFile.write(file, "new".getBytes(StandardCharsets.UTF_8));

        assertEquals("new", Files.readString(file, StandardCharsets.UTF_8));
    }
}
