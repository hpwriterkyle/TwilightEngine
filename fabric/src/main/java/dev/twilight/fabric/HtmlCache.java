package dev.twilight.fabric;

import dev.twilight.protocol.HtmlTransfer;
import java.io.IOException;
import java.nio.file.*;
import java.util.Comparator;
import java.util.function.BooleanSupplier;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Only opaque names below our own directory. Never expose this directory as a Vellum resource root. */
final class HtmlCache {
    private static final int MAX_FILES = 64;
    private final Path directory;
    private final String server;

    HtmlCache(Path directory, String server) {
        this.directory = directory;
        this.server = server;
    }

    private Path file(String page) {
        return directory.resolve(HtmlTransfer.hash((server + "\0" + page).getBytes(UTF_8)) + ".cache");
    }

    String read(String page, String hash, int size, int maxChars) {
        Path file = file(page);
        if (!Files.isDirectory(directory, NOFOLLOW_LINKS) || !Files.isRegularFile(file, NOFOLLOW_LINKS)) return null;
        try (var in = Files.newInputStream(file, NOFOLLOW_LINKS)) {
            return HtmlTransfer.verify(in.readNBytes(size + 1), hash, size, maxChars);
        } catch (IOException | IllegalArgumentException miss) { return null; }
    }

    /** Run on the single cache worker, only after verifying the entire payload. No non-atomic fallback. */
    void replace(String page, byte[] bytes, BooleanSupplier cancelled) throws IOException {
        Files.createDirectories(directory);
        if (!Files.isDirectory(directory, NOFOLLOW_LINKS)) throw new IOException("Unsafe HTML cache directory");
        Path target = file(page);
        Path tmp = Files.createTempFile(directory, "update-", ".tmp");
        try {
            Files.write(tmp, bytes, StandardOpenOption.TRUNCATE_EXISTING, NOFOLLOW_LINKS);
            if (cancelled.getAsBoolean()) return;
            if (!Files.exists(target, NOFOLLOW_LINKS)) {
                try (var files = Files.list(directory)) {
                    var oldest = files.filter(p -> p.getFileName().toString().matches("[0-9a-f]{64}\\.cache"))
                            .filter(p -> Files.isRegularFile(p, NOFOLLOW_LINKS))
                            .sorted(Comparator.comparingLong(p -> p.toFile().lastModified())).toList();
                    for (int i = 0; i <= oldest.size() - MAX_FILES; i++) Files.deleteIfExists(oldest.get(i));
                }
            }
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }
}
