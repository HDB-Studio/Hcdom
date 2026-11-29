package cn.lunadeer.dominion.utils;

import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads and rewrites small UTF-8 text files without discarding comments or line endings.
 * <p>
 * Writes go through a sibling temporary file and an atomic move so a crash cannot leave a
 * half-written configuration behind.
 */
public final class AtomicTextFile {

    /**
     * One file snapshot: decoded lines plus the formatting needed to rebuild it byte-for-byte.
     *
     * @param lines      lines without terminators
     * @param terminators the separator that followed each line in the original file
     *                    ({@code "\n"}, {@code "\r\n"} or {@code ""} for a final line without one)
     * @param bom        whether the file started with a UTF-8 BOM
     * @param raw        original bytes, used to restore the file after a failed reload
     */
    public record Snapshot(@NotNull List<String> lines, @NotNull List<String> terminators,
                           boolean bom, @NotNull byte[] raw) {

        public Snapshot {
            lines = List.copyOf(lines);
            terminators = List.copyOf(terminators);
            raw = raw.clone();
        }

        @Override
        public byte[] raw() {
            return raw.clone();
        }
    }

    private AtomicTextFile() {
    }

    /**
     * Reads a file as UTF-8, keeping its BOM, line separator and trailing newline metadata.
     *
     * @param path the file to read
     * @return the parsed snapshot
     * @throws IOException when the file cannot be read
     */
    public static @NotNull Snapshot read(@NotNull Path path) throws IOException {
        byte[] raw = Files.readAllBytes(path);
        String text = new String(raw, StandardCharsets.UTF_8);
        boolean bom = text.startsWith("\uFEFF");
        if (bom) text = text.substring(1);
        List<String> lines = new ArrayList<>();
        List<String> terminators = new ArrayList<>();
        // Record every line ending separately so a file with mixed endings is not normalised.
        int start = 0;
        while (start < text.length()) {
            int newline = text.indexOf('\n', start);
            if (newline < 0) {
                String line = text.substring(start);
                boolean crlf = line.endsWith("\r");
                lines.add(crlf ? line.substring(0, line.length() - 1) : line);
                terminators.add("");
                break;
            }
            String line = text.substring(start, newline);
            boolean crlf = line.endsWith("\r");
            if (crlf) line = line.substring(0, line.length() - 1);
            lines.add(line);
            terminators.add(crlf ? "\r\n" : "\n");
            start = newline + 1;
        }
        return new Snapshot(lines, terminators, bom, raw);
    }

    /**
     * Rebuilds the file bytes from a snapshot and replacement lines.
     *
     * @param snapshot the original formatting
     * @param lines    the replacement lines
     * @return the encoded bytes
     */
    public static byte @NotNull [] encode(@NotNull Snapshot snapshot, @NotNull List<String> lines) {
        StringBuilder builder = new StringBuilder();
        if (snapshot.bom()) builder.append('\uFEFF');
        String fallback = dominantNewline(snapshot.terminators());
        List<String> terminators = snapshot.terminators();
        for (int index = 0; index < lines.size(); index++) {
            builder.append(lines.get(index));
            boolean last = index == lines.size() - 1;
            // Lines added by an edit reuse the surrounding file's separator; the original
            // final line keeps its "no trailing newline" state.
            String terminator = index < terminators.size() ? terminators.get(index) : fallback;
            if (terminator.isEmpty() && !last) terminator = fallback;
            builder.append(terminator);
        }
        return builder.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String dominantNewline(List<String> terminators) {
        int crlf = 0;
        int lf = 0;
        for (String terminator : terminators) {
            if ("\r\n".equals(terminator)) crlf++;
            else if ("\n".equals(terminator)) lf++;
        }
        return crlf > lf ? "\r\n" : "\n";
    }

    /**
     * Atomically replaces the file with the given bytes.
     *
     * @param path  the target file
     * @param bytes the new content
     * @throws IOException when the temporary file or the move fails
     */
    public static void write(@NotNull Path path, byte @NotNull [] bytes) throws IOException {
        Path absolute = path.toAbsolutePath();
        Path directory = absolute.getParent();
        Path temporary = Files.createTempFile(directory, absolute.getFileName().toString(), ".tmp");
        try {
            // Force the bytes to disk before the move, otherwise a crash can leave an empty
            // file behind even though the rename itself succeeded.
            try (FileChannel channel = FileChannel.open(temporary,
                    StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
                ByteBuffer buffer = ByteBuffer.wrap(bytes);
                while (buffer.hasRemaining()) {
                    channel.write(buffer);
                }
                channel.force(true);
            }
            try {
                Files.move(temporary, absolute,
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, absolute, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
