package dev.twilight.fabric;

import com.google.gson.JsonObject;
import dev.twilight.protocol.Frame;
import dev.twilight.protocol.HtmlTransfer;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.Executor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static dev.twilight.protocol.Frame.Type.*;
import static org.junit.jupiter.api.Assertions.*;

class HtmlSyncTest {
    @TempDir Path directory;
    private final List<Frame> replies = new ArrayList<>();
    private final List<HtmlSync.Page> shown = new ArrayList<>();
    private static final String PAGE = "demo:shop/daily";
    private static final String ORIGINAL = "<main>旧版</main>";
    private static final String NEW = "<main>" + "新🌙".repeat(6000) + "</main>";

    private HtmlSync sync(String server, Executor io) {
        return new HtmlSync(new HtmlCache(directory, server), HtmlTransfer.MAX_CHARS, io, Runnable::run,
                replies::add, shown::add);
    }
    private List<Frame> offer(HtmlSync sync, String html) {
        var transfer = new HtmlTransfer(html);
        sync.offer(SCREEN, transfer.offer(HTML_SCREEN, 1, PAGE, 2));
        List<Frame> parts = new ArrayList<>();
        transfer.publish(2, bytes -> parts.add(Frame.decode(bytes)));
        return parts;
    }
    private void commit(HtmlSync sync, String html) {
        sync.receive(new Frame(HTML_SHOW, 2, new HtmlTransfer(html).hash(), new JsonObject()));
    }
    private Path onlyFile() throws IOException {
        try (var paths = Files.list(directory)) {
            var files = paths.toList();
            assertEquals(1, files.size());
            return files.getFirst();
        }
    }

    @Test void reusesOnlyVerifiedServerCacheAndCommitsAfterLastPartAndData() throws IOException {
        var first = sync("server-a", Runnable::run);
        var parts = offer(first, ORIGINAL);
        assertEquals(HTML_GET, replies.removeFirst().type());
        parts.forEach(first::receive);
        assertEquals(HTML_READY, replies.removeFirst().type());
        assertTrue(shown.isEmpty());
        commit(first, ORIGINAL);
        assertEquals(ORIGINAL, shown.removeFirst().html());
        Path file = onlyFile();
        var next = sync("server-a", Runnable::run);
        offer(next, ORIGINAL);
        assertEquals(HTML_READY, replies.removeFirst().type()); // even on a new connection
        commit(next, ORIGINAL);
        offer(sync("server-b", Runnable::run), ORIGINAL);
        assertEquals(HTML_GET, replies.removeFirst().type());
        parts = offer(next, NEW);
        assertEquals(HTML_GET, replies.removeFirst().type());
        Frame last = parts.removeLast();
        assertFalse(parts.isEmpty());
        parts.forEach(next::receive);
        commit(next, NEW); // premature
        assertTrue(replies.isEmpty());
        assertEquals(ORIGINAL, Files.readString(file));
        next.receive(last);
        assertEquals(NEW, Files.readString(onlyFile()));
        assertEquals(HTML_READY, replies.removeFirst().type());
        commit(next, ORIGINAL); // stale
        assertEquals(1, shown.size());
        commit(next, NEW);
        assertEquals(NEW, shown.getLast().html());
        Files.writeString(file, NEW.replace("新", "坏"));
        offer(next, NEW);
        assertEquals(HTML_GET, replies.removeFirst().type());
    }

    @Test void incompleteBadAndCancelledUpdatesPreserveOldCache() throws IOException {
        var sync = sync("a", Runnable::run);
        offer(sync, ORIGINAL).forEach(sync::receive);
        commit(sync, ORIGINAL);
        var parts = offer(sync, NEW);
        sync.receive(parts.getLast()); // out of order
        assertEquals(HTML_FAILED, replies.getLast().type());
        parts = offer(sync, NEW);
        Frame first = parts.getFirst();
        String body = first.data().get("body").getAsString();
        first.data().addProperty("body", "AAAA" + body.substring(4));
        parts.forEach(sync::receive);
        assertEquals(HTML_FAILED, replies.getLast().type());
        parts = offer(sync, NEW);
        sync.receive(parts.removeFirst());
        sync.tick(System.nanoTime() + 11_000_000_000L);
        parts.forEach(sync::receive);
        assertEquals(HTML_FAILED, replies.getLast().type());
        parts = offer(sync, NEW);
        sync.receive(Frame.control(CLOSE, 1));
        parts.forEach(sync::receive);
        commit(sync, NEW);
        assertEquals(1, shown.size());
        assertEquals(ORIGINAL, Files.readString(onlyFile()));
    }

    @Test void delayedIoCannotResurrectSupersededOrDisabledPages() throws IOException {
        var work = new ArrayDeque<Runnable>();
        var sync = sync("a", work::add);
        offer(sync, ORIGINAL);
        var parts = offer(sync, NEW);
        work.removeFirst().run();
        assertTrue(replies.isEmpty());
        work.removeFirst().run();
        assertEquals(HTML_GET, replies.removeFirst().type());
        parts.forEach(sync::receive);
        sync.cancel(SCREEN);
        work.removeFirst().run();
        commit(sync, NEW);
        assertTrue(replies.isEmpty());
        assertTrue(shown.isEmpty());
        try (var paths = Files.list(directory)) { assertEquals(0, paths.count()); }
    }

    @Test void screenAndHudUseIndependentTransfersAndStableViewIds() {
        var sync = sync("a", Runnable::run);
        var parts = offer(sync, NEW);
        sync.receive(parts.removeFirst());
        var hud = new HtmlTransfer(ORIGINAL);
        sync.offer(HUD, hud.offer(HTML_HUD, 3, "demo:badge", 4));
        hud.publish(4, bytes -> sync.receive(Frame.decode(bytes)));
        sync.receive(new Frame(HTML_SHOW, 4, hud.hash(), new JsonObject()));
        parts.forEach(sync::receive);
        commit(sync, NEW);
        assertEquals(List.of(HUD, SCREEN), shown.stream().map(HtmlSync.Page::layer).toList());
        assertEquals(List.of(3L, 1L), shown.stream().map(HtmlSync.Page::session).toList());
    }
}
