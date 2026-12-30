package dev.twilight.bukkit;

import com.google.gson.JsonObject;
import dev.twilight.bukkit.api.TwilightUi;
import dev.twilight.protocol.Frame;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.*;
import java.util.*;
import static dev.twilight.protocol.Frame.Type.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UiCommandTest {
    private final Player player = mock(Player.class);
    private final Player other = mock(Player.class);
    private final List<Frame> sent = new ArrayList<>();
    private final List<Frame> otherSent = new ArrayList<>();
    private final List<Boolean> config = new ArrayList<>();
    private final Peer peer = new Peer(bytes -> sent.add(Frame.decode(bytes)));
    private final Peer second = new Peer(bytes -> otherSent.add(Frame.decode(bytes)));
    private final Map<UUID, Peer> connections = new HashMap<>();
    private final UiCommand ui = new UiCommand(connections, true, config::add);

    @BeforeEach void setup() {
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(other.getUniqueId()).thenReturn(UUID.randomUUID());
        connections.put(player.getUniqueId(), peer);
        connections.put(other.getUniqueId(), second);
    }

    private void connect() {
        for (Peer p : connections.values()) {
            p.setEnabled(ui.enabled());
            assertFalse(p.ready());
            p.receive(Frame.control(READY, 0).encode());
            p.receive(Frame.control(HTML_CAPABLE, 0).encode());
            assertTrue(p.supportsHtml());
        }
        assertEquals(Frame.control(HELLO, 0), sent.removeFirst());
        assertEquals(Frame.control(HELLO, 0), otherSent.removeFirst());
    }

    private boolean run(CommandSender sender, String args) {
        return ui.onCommand(sender, null, "twui", args.split(" "));
    }

    @Test void playerCanUseUiButHasNoManagementOrCompletion() {
        connect();
        for (var cmd : List.of("on", "off", "server off", "server on", "xp", "hud all on"))
            assertTrue(run(player, cmd));
        assertTrue(ui.onTabComplete(player, null, "twui", new String[]{""}).isEmpty());
        assertTrue(sent.isEmpty() && otherSent.isEmpty() && config.isEmpty());
        assertTrue(peer.ready() && second.ready() && ui.enabled());
    }

    @Test void personalSwitchClearsSessionAndRejectsStaleReady() {
        connect();
        when(player.hasPermission("twilight.admin")).thenReturn(true);
        var owner = mock(Plugin.class);
        when(owner.isEnabled()).thenReturn(true);
        var view = peer.open(owner, TwilightUi.Layer.SCREEN, "demo:test", new JsonObject(), Map.of());
        assertTrue(run(player, "off"));
        assertEquals(DISABLE, sent.getLast().type());
        assertFalse(view.active());
        peer.receive(Frame.control(READY, 0).encode());
        peer.receive(Frame.control(HTML_CAPABLE, 0).encode());
        assertFalse(peer.ready() || peer.supportsHtml());
        assertTrue(otherSent.isEmpty() && second.ready());
        assertTrue(run(player, "on"));
        assertEquals(HELLO, sent.getLast().type());
        assertFalse(peer.ready());
        peer.receive(Frame.control(READY, 0).encode());
        assertTrue(peer.ready());
        assertFalse(peer.supportsHtml());
        assertTrue(config.isEmpty());
    }

    @Test void serverSwitchCoversOnlinePlayersAndFutureJoins() {
        connect();
        CommandSender console = mock(CommandSender.class);
        when(console.hasPermission("twilight.admin")).thenReturn(true);
        when(player.hasPermission("twilight.admin")).thenReturn(true);
        assertTrue(run(console, "server off"));
        assertFalse(peer.ready() || second.ready() || ui.enabled());
        assertEquals(DISABLE, otherSent.getLast().type());
        run(player, "on");
        assertEquals(DISABLE, sent.getLast().type());
        var late = new Peer(bytes -> otherSent.add(Frame.decode(bytes)));
        connections.put(UUID.randomUUID(), late);
        late.setEnabled(ui.enabled());
        late.receive(Frame.control(READY, 0).encode());
        assertFalse(late.ready());
        assertTrue(run(console, "server on"));
        assertEquals(HELLO, sent.getLast().type());
        assertEquals(List.of(DISABLE, HELLO, HELLO), otherSent.stream().map(Frame::type).toList());
        late.receive(Frame.control(READY, 0).encode());
        assertTrue(late.ready());
        assertEquals(List.of(false, true), config);
    }

    @Test void hudControlsAreTypedAndPermissionIsCheckedOnEveryCall() {
        connect();
        when(player.hasPermission("twilight.admin")).thenReturn(true);
        assertTrue(run(player, "hud food off"));
        assertTrue(run(player, "xp"));
        assertFalse(run(player, "hud bogus on"));
        assertFalse(run(player, "hud all bad"));
        assertFalse(run(player, "server something"));
        when(player.hasPermission("twilight.admin")).thenReturn(false);
        run(player, "hud all on");
        peer.receive(Frame.hudControl("all", "on").encode());
        assertEquals(List.of(Frame.hudControl("food", "off"), Frame.hudControl("xp", "toggle")), sent);
        assertTrue(otherSent.isEmpty());
    }
}
