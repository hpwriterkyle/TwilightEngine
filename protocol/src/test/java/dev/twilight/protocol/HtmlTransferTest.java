package dev.twilight.protocol;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import static dev.twilight.protocol.Frame.Type.*;
import static org.junit.jupiter.api.Assertions.*;

class HtmlTransferTest {
    @Test void maximumMultibyteTemplateSplitsOnlyOnTheWire() {
        String html = "界".repeat(HtmlTransfer.MAX_CHARS);
        var source = new HtmlTransfer(html);
        var parts = new ArrayList<Frame>();
        source.publish(1, bytes -> {
            assertTrue(bytes.length <= Frame.MAX_BYTES);
            parts.add(Frame.decode(bytes));
        });
        var reader = new HtmlTransfer.Reader();
        var last = parts.removeLast();
        assertThrows(IllegalArgumentException.class, () -> reader.append(last, HtmlTransfer.MAX_BYTES));
        for (Frame part : parts) assertNull(reader.append(part, HtmlTransfer.MAX_BYTES));
        byte[] bytes = reader.append(last, HtmlTransfer.MAX_BYTES);
        assertEquals(html, HtmlTransfer.verify(bytes, source.hash(), bytes.length, HtmlTransfer.MAX_CHARS));
        assertThrows(IllegalArgumentException.class, () -> HtmlTransfer.verify(bytes, source.hash(), bytes.length, 100));
        bytes[1] ^= 1;
        assertThrows(IllegalArgumentException.class, () -> HtmlTransfer.verify(bytes, source.hash(), bytes.length, HtmlTransfer.MAX_CHARS));
    }

    @Test void rejectsBadMetadataPathsAndText() {
        for (String text : new String[]{" ", "\ud800", "a".repeat(HtmlTransfer.MAX_CHARS + 1)})
            assertThrows(IllegalArgumentException.class, () -> new HtmlTransfer(text));
        byte[] invalid = {(byte) 0xc0, (byte) 0x80};
        assertThrows(IllegalArgumentException.class, () -> HtmlTransfer.verify(invalid, HtmlTransfer.hash(invalid), 2, 100));
        var source = new HtmlTransfer("<div>test</div>");
        assertThrows(IllegalArgumentException.class, () -> source.offer(HTML_HUD, 1, "a:../bad", 2));
        assertThrows(IllegalArgumentException.class, () -> new Frame(HTML_GET, 1, "xyz", new JsonObject()));
        var data = source.offer(HTML_HUD, 1, "demo:valid", 2).data();
        data.addProperty("bytes", HtmlTransfer.MAX_BYTES + 1);
        assertThrows(IllegalArgumentException.class, () -> new Frame(HTML_HUD, 1, "demo:valid", data));
    }
}
