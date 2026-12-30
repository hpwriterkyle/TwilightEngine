package dev.twilight.bukkit;

import com.google.gson.JsonObject;
import dev.twilight.bukkit.api.TwilightUi.Layer;
import dev.twilight.protocol.Frame;
import java.util.*;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.*;
import static dev.twilight.protocol.Frame.Type.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HtmlSessionTest {
    private final List<Frame> sent = new ArrayList<>();
    private final Peer peer = new Peer(bytes -> sent.add(Frame.decode(bytes)));
    private final Plugin owner = mock(Plugin.class);

    @BeforeEach void connect() {
        when(owner.isEnabled()).thenReturn(true);
        peer.setEnabled(true);
        assertEquals(Frame.Type.HELLO, sent.removeFirst().type());
        peer.receive(Frame.control(HTML_CAPABLE, 0).encode());
        peer.receive(Frame.control(READY, 0).encode());
        assertFalse(peer.supportsHtml());
        peer.receive(Frame.control(HTML_CAPABLE, 0).encode());
    }

    private void reply(Frame offer, Frame.Type type) {
        peer.receive(new Frame(type, offer.data().get("transfer").getAsLong(), offer.data().get("hash").getAsString(), new JsonObject()).encode());
    }

    @Test void hitSkipsBytesAndDeliversLatestSnapshotOnlyAfterReady() {
        var data = new JsonObject();
        var hud = peer.openHtml(owner, Layer.HUD, "a:notice", "<div>old</div>", data, Map.of("close", (s, args) -> s.close()));
        Frame offer = sent.removeFirst();
        assertEquals(HTML_HUD, offer.type());
        data.addProperty("name", "latest");
        hud.update(data);
        data.addProperty("name", "changed after update");
        byte[] click = new Frame(ACTION, offer.session(), "close", new JsonObject()).encode();
        peer.receive(click);
        assertTrue(sent.isEmpty());
        reply(offer, HTML_READY);
        Frame show = sent.removeFirst();
        assertEquals(HTML_SHOW, show.type());
        assertEquals("latest", show.data().get("name").getAsString());
        assertTrue(hud.updateHtml("<div>old</div>"));
        assertTrue(sent.isEmpty());
        assertTrue(hud.updateHtml("<div>new</div>"));
        Frame update = sent.removeFirst();
        reply(offer, HTML_READY); // stale digest
        reply(update, HTML_FAILED);
        assertTrue(sent.isEmpty());
        assertTrue(hud.active());
        peer.receive(click);
        assertEquals(CLOSE, sent.removeFirst().type());
        assertFalse(hud.updateHtml("ignored"));
    }

    @Test void oneDownloadPerVersionAndNoTransferAfterSupersessionOrRevocation() {
        var view = peer.openHtml(owner, Layer.SCREEN, "a:notice", "界".repeat(12000), new JsonObject(), Map.of());
        Frame offer = sent.removeFirst();
        reply(offer, HTML_GET);
        assertTrue(sent.size() > 1 && sent.stream().allMatch(f -> f.type() == HTML_PART));
        sent.clear();
        reply(offer, HTML_GET);
        assertTrue(sent.isEmpty());
        assertThrows(IllegalArgumentException.class, () -> peer.openHtml(owner, Layer.SCREEN, "../bad", "x", new JsonObject(), Map.of()));
        assertTrue(view.active());
        var replacement = peer.open(owner, Layer.SCREEN, "a:other", new JsonObject(), Map.of());
        assertFalse(view.active());
        assertFalse(replacement.updateHtml("test"));
        sent.clear();
        reply(offer, HTML_READY);
        assertTrue(sent.isEmpty());
        peer.receive(Frame.control(DISABLE, 0).encode());
        peer.receive(Frame.control(READY, 0).encode());
        assertFalse(peer.supportsHtml());
    }

    @Test void returningToSameDigestDoesNotAcceptEarlierReady() {
        var view = peer.openHtml(owner, Layer.SCREEN, "a:shop", "first", new JsonObject(), Map.of());
        Frame first = sent.removeFirst();
        view.updateHtml("second");
        Frame second = sent.removeFirst();
        view.updateHtml("first");
        Frame last = sent.removeFirst();
        assertEquals(first.session(), last.session());
        assertNotEquals(first.data().get("transfer"), last.data().get("transfer"));
        reply(first, HTML_READY);
        reply(second, HTML_FAILED);
        assertTrue(sent.isEmpty());
        reply(last, HTML_READY);
        assertEquals(last.data().get("transfer").getAsLong(), sent.removeFirst().session());
    }
}
