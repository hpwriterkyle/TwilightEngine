package dev.twilight.protocol;

import com.google.gson.JsonObject;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static dev.twilight.protocol.Frame.Type.*;

class SnapshotsTest {
    private final Snapshots.Reader reader = new Snapshots.Reader();
    private final List<Frame> frames = new ArrayList<>();

    private boolean publish(JsonObject data) {
        return Snapshots.publish(3, "snapshot", data, 12, bytes -> {
            assertTrue(bytes.length <= Frame.MAX_BYTES);
            frames.add(Frame.decode(bytes));
        });
    }
    @Test void shortAndFullSizeMultibyteSnapshotsAreAtomic() {
        JsonObject data = new JsonObject();
        data.addProperty("x", "职业与技能");
        assertTrue(publish(data));
        assertEquals(1, frames.size());
        assertEquals(STATE, frames.getFirst().type());
        assertEquals(data, reader.accept(frames.removeFirst(), 0));
        // Eight ASCII bytes of JSON syntax, an exact 4 MiB body, split inside UTF-8 characters.
        int length = Snapshots.MAX_BYTES - 8;
        data.addProperty("x", "界".repeat(length / 3) + "a".repeat(length % 3));
        assertTrue(publish(data));
        assertEquals(256, frames.size());
        Frame last = frames.removeLast();
        for (Frame part : frames) assertNull(reader.accept(part, 0));
        assertEquals(data, reader.accept(last, 1));
        frames.clear();
        data.addProperty("x", "a".repeat(length + 1));
        assertFalse(publish(data));
        assertTrue(frames.isEmpty());
    }
    @Test void partialSnapshotsNeverLeakAcrossTimeTopicsTransfersOrSessions() {
        var data = new JsonObject(); data.addProperty("x", "a".repeat(30000));
        assertTrue(publish(data));
        Frame first = frames.getFirst(), last = frames.getLast();
        assertNull(reader.accept(last, 0));
        assertNull(reader.accept(first, 0));
        assertNull(reader.accept(last, 10_000_000_001L));
        assertNull(reader.accept(first, 0)); reader.reset(); assertNull(reader.accept(last, 1));
        for (Frame invalid : List.of(new Frame(PART, 4, last.key(), last.data()),
                new Frame(PART, 3, "other", last.data()), changed(last, "id", 13),
                changed(last, "size", Snapshots.MAX_BYTES + 1), changed(last, "offset", 7))) {
            assertNull(reader.accept(first, 0)); assertNull(reader.accept(invalid, 1));
            assertNull(reader.accept(last, 2));
        }
        assertNull(reader.accept(first, 0));
        assertEquals(data, reader.accept(last, 1));
    }
    private Frame changed(Frame part, String field, int value) {
        var data = part.data().deepCopy(); data.addProperty(field, value);
        return new Frame(PART, part.session(), part.key(), data);
    }
    @Test void clientCannotOfferInvalidCapabilitiesOrOversizeArguments() {
        JsonObject data = new JsonObject();
        data.addProperty("a", 0);
        assertThrows(IllegalArgumentException.class, () -> new Frame(MODULES, 0, "", data));
        for (int i = 0; i < 65; i++) data.addProperty("a" + i, 1);
        data.remove("a");
        assertThrows(IllegalArgumentException.class, () -> new Frame(MODULES, 0, "", data));
        data.addProperty("message", "界".repeat(700));
        assertThrows(IllegalArgumentException.class, () -> new Frame(EVENT, 1, "click", data));
    }
}
