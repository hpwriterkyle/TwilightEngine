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
        versions.addProperty("shop", 1); versions.addProperty("quest", 2);
    }
    void offer() { peer.receive(new Frame(MODULES, 0, "", versions).encode()); }
    void input(long id, String name) { peer.receive(new Frame(EVENT, id, name, new JsonObject()).encode()); }
    void consent() { peer.receive(Frame.control(READY, 0).encode()); offer(); }

    @Test void consentVersionAndOwnerAreIndependentOfHtmlSessions() {
        var shop = registry.register(owner, "shop", 1, Map.of("buy", (p,d) -> events.add("buy")),
                p -> events.add("open"), p -> events.add("reset"));
        var old = registry.register(owner, "quest", 1, Map.of(), p -> fail(), p -> fail());
        assertThrows(IllegalStateException.class, () -> registry.register(owner,"shop",1,Map.of(),p->{},p->{}));
        offer(); input(1,"buy"); assertFalse(shop.ready(player)); assertTrue(sent.isEmpty());
        consent(); offer(); assertTrue(shop.ready(player)); assertFalse(old.ready(player));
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
        consent(); long first = sent.getLast().session();
        peer.receive(Frame.control(DISABLE, 0).encode()); consent();
        long next = sent.getLast().session(); assertNotEquals(first, next);
        input(first, "buy"); assertEquals(List.of("reset"), events);
        for (int i = 0; i < 50; i++) input(next, "buy");
        assertTrue(events.size() > 1 && events.size() <= 32);
        peer.receive(Frame.control(DISABLE, 0).encode());
        assertFalse(shop.ready(player)); assertEquals("reset", events.getLast());
    }
}
