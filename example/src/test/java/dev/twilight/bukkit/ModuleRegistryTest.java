package dev.twilight.bukkit;

import com.google.gson.JsonObject;
import dev.twilight.bukkit.api.TwilightUi;
import dev.twilight.protocol.Frame;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.*;
import java.util.*;
import java.util.function.Consumer;
import static dev.twilight.protocol.Frame.Type.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ModuleRegistryTest {
    final Player player = mock(Player.class);
    final Plugin owner = mock(Plugin.class);
    final ModuleRegistry registry = new ModuleRegistry();
    final List<Frame> sent = new ArrayList<>();
    final Consumer<byte[]> wire = bytes -> sent.add(Frame.decode(bytes));
    final Peer peer = new Peer(wire, registry.new Link(player, wire));
    final List<String> events = new ArrayList<>();
    final JsonObject versions = new JsonObject();
    @BeforeEach void setup() {
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(owner.isEnabled()).thenReturn(true);
        peer.setEnabled(true);
        assertEquals(Frame.Type.HELLO, sent.removeFirst().type());
        versions.addProperty("shop", 1); versions.addProperty("quest", 2);
    }
    void offer() { peer.receive(new Frame(MODULES, 0, "", versions).encode()); }
    void input(long id, String name) { peer.receive(new Frame(EVENT, id, name, new JsonObject()).encode()); }
    void handshake() { peer.receive(Frame.control(READY, 0).encode()); offer(); }

    @Test void handshakeVersionAndOwnerAreIndependentOfHtmlSessions() {
        var shop = registry.register(owner, "shop", 1, Map.of("buy", (p,d) -> events.add("buy")),
                p -> events.add("open"), p -> events.add("reset"));
        var old = registry.register(owner, "quest", 1, Map.of(), p -> fail(), p -> fail());
        assertThrows(IllegalStateException.class, () -> registry.register(owner,"shop",1,Map.of(),p->{},p->{}));
        offer(); input(1,"buy"); assertFalse(shop.ready(player)); assertTrue(sent.isEmpty());
        handshake(); offer(); assertTrue(shop.ready(player)); assertFalse(old.ready(player));
        assertEquals(1, sent.size()); long id = sent.getFirst().session();
        old.close();
        Plugin other = mock(Plugin.class); when(other.isEnabled()).thenReturn(true);
        var quest = registry.register(other, "quest", 2, Map.of("accept", (p,d) -> events.add("accept")),
                p -> events.add("quest"), p -> events.add("close"));
        assertTrue(quest.ready(player)); long second = sent.getLast().session();
        var hud = peer.open(other, TwilightUi.Layer.HUD, "hud:demo", new JsonObject(), Map.of());
        input(id, "accept"); input(second, "buy"); input(id, "buy"); input(second, "accept");
        assertEquals(List.of("open", "quest", "buy", "accept"), events);
        assertTrue(quest.publish(player, "stats", new JsonObject()));
        assertEquals(STATE, sent.getLast().type()); assertEquals(second, sent.getLast().session());
        registry.closeOwnedBy(owner);
        assertEquals(DETACH, sent.getLast().type());
        input(id, "buy"); assertEquals("reset", events.getLast());
        assertFalse(shop.publish(player, "stats", new JsonObject()));
        assertTrue(quest.ready(player)); assertTrue(hud.active());
        peer.disconnect(); assertFalse(hud.active()); assertFalse(quest.ready(player));
        assertEquals("close", events.getLast());
    }

    @Test void disabledEvenUnderFloodAndOldIdsCannotBeReused() {
        var shop = registry.register(owner, "shop", 1, Map.of("buy", (p,d) -> events.add("buy")), p->{}, p->events.add("reset"));
        handshake(); long first = sent.getLast().session();
        peer.receive(Frame.control(DISABLE, 0).encode()); handshake();
        long next = sent.getLast().session(); assertNotEquals(first, next);
        input(first, "buy"); assertEquals(List.of("reset"), events);
        for (int i = 0; i < 50; i++) input(next, "buy");
        assertTrue(events.size() > 1 && events.size() <= 32);
        peer.receive(Frame.control(DISABLE, 0).encode());
        assertFalse(shop.ready(player)); assertEquals("reset", events.getLast());
    }

    @Test void serverHtmlWaitsForConsentAndAckAndReloadsAtomically(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        when(owner.getDataFolder()).thenReturn(dir.toFile());
        var file = java.nio.file.Files.createDirectories(dir.resolve("ui")).resolve("store.html");
        java.nio.file.Files.writeString(file, "<main id=store>v1</main>");
        var module = registry.registerHtml(owner, "shop", 1, Map.of("buy", (p,d) -> events.add("buy")),
                p -> events.add("ready"), p -> events.add("reset"), Set.of("store"));
        handshake(); assertTrue(sent.isEmpty());
        peer.receive(Frame.control(HTML_CAPABLE, 0).encode());
        assertEquals(ATTACH, sent.getFirst().type());
        long id = sent.getFirst().session();
        assertEquals("twilight.html", sent.getLast().key());
        assertFalse(module.ready(player));
        input(id, "buy"); assertTrue(events.isEmpty());
        input(id, "twilight.ready"); input(id, "buy");
        assertTrue(module.ready(player)); assertEquals(List.of("ready", "buy"), events);
        sent.clear(); registry.reloadHtml(); assertTrue(sent.isEmpty());
        java.nio.file.Files.writeString(file, "<main id=oops></main>");
        assertThrows(IllegalArgumentException.class, registry::reloadHtml);
        assertTrue(sent.isEmpty()); assertTrue(module.ready(player));
        java.nio.file.Files.writeString(file, "<main id=store>v2</main>");
        registry.reloadHtml(); assertEquals(1, sent.size());
        assertEquals("<main id=store>v2</main>", sent.getFirst().data().get("store").getAsString());
        peer.disconnect(); assertFalse(module.ready(player)); assertEquals("reset", events.getLast());
    }

    @Test void serverSwitchRequiresFreshHtmlNegotiationAndRejectsOldActions(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        when(owner.getDataFolder()).thenReturn(dir.toFile());
        var file = java.nio.file.Files.createDirectories(dir.resolve("ui")).resolve("store.html");
        java.nio.file.Files.writeString(file, "<main id=store></main>");
        var shop = registry.registerHtml(owner, "shop", 1, Map.of("buy", (p,d) -> events.add("buy")),
                p -> events.add("ready"), p -> events.add("reset"), Set.of("store"));
        peer.receive(Frame.control(READY, 0).encode());
        peer.receive(Frame.control(HTML_CAPABLE, 0).encode());
        offer();
        long old = sent.getFirst().session();
        input(old, "twilight.ready");
        assertTrue(shop.ready(player));
        peer.setEnabled(false);
        assertFalse(shop.ready(player));
        assertEquals(DISABLE, sent.getLast().type());
        sent.clear();
        handshake();
        peer.receive(Frame.control(HTML_CAPABLE, 0).encode());
        input(old, "buy");
        assertFalse(peer.ready());
        assertTrue(sent.isEmpty());

        peer.setEnabled(true);
        assertEquals(HELLO, sent.removeFirst().type());
        handshake();
        assertTrue(sent.isEmpty()); // the old HTML capability must not survive
        peer.receive(Frame.control(HTML_CAPABLE, 0).encode());
        long fresh = sent.getFirst().session();
        assertNotEquals(old, fresh);
        input(old, "twilight.ready");
        assertFalse(shop.ready(player));
        input(fresh, "twilight.ready");
        input(old, "buy");
        input(fresh, "buy");
        assertEquals(List.of("ready", "reset", "ready", "buy"), events);
    }

    @Test void brokenInitialTemplateCanRecoverWithoutRestart(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        when(owner.getDataFolder()).thenReturn(dir.toFile());
        when(owner.getLogger()).thenReturn(java.util.logging.Logger.getAnonymousLogger());
        var file = java.nio.file.Files.createDirectories(dir.resolve("ui")).resolve("store.html");
        java.nio.file.Files.writeString(file, "<div id=store></div><div id=store></div>");
        var module = registry.registerHtml(owner, "shop", 1, Map.of(), p -> {}, p -> {}, Set.of("store"));
        handshake(); peer.receive(Frame.control(HTML_CAPABLE, 0).encode());
        assertTrue(sent.isEmpty()); assertFalse(module.ready(player));
        java.nio.file.Files.writeString(file, "<main id=store>fixed</main>");
        registry.reloadHtml();
        assertEquals(ATTACH, sent.getFirst().type());
        input(sent.getFirst().session(), "twilight.ready");
        assertTrue(module.ready(player));
    }
}
