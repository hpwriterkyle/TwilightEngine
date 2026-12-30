package dev.twilight.bukkit;

import com.google.gson.*;
import dev.twilight.bukkit.api.TwilightUi;
import dev.twilight.example.ProfilePage;
import dev.twilight.protocol.Frame;
import dev.twilight.protocol.Frame.Type;
import dev.twilight.protocol.HtmlTransfer;
import dev.vellum.engine.dom.*;
import dev.vellum.engine.event.Modifiers;
import dev.vellum.engine.host.*;
import dev.vellum.engine.paint.Canvas;
import dev.vellum.engine.script.*;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.model.user.User;
import net.luckperms.api.model.user.UserManager;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.ServicesManager;
import org.junit.jupiter.api.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Actual forked JS, layout and hit testing + server handlers. No GL or live server required. */
class ProfileFlowTest implements Host {
    private final Deque<Frame> outbound = new ArrayDeque<>();
    private final Peer peer = new Peer(bytes -> outbound.add(Frame.decode(bytes)));
    private final Plugin owner = mock(Plugin.class);
    private final Player player = mock(Player.class);
    private final Server server = mock(Server.class);
    private final PluginManager plugins = mock(PluginManager.class);
    private final TwilightUi api = new TwilightUi() {
        public boolean ready(Player target) { return target == player && peer.ready(); }
        public boolean supportsHtml(Player target) { return target == player && peer.supportsHtml(); }
        public Session openHtml(Plugin p, Player target, Layer type, String page, String html, JsonObject data, Map<String, Action> actions) {
            assertSame(player, target);
            return peer.openHtml(p, type, page, html, data, actions);
        }
        public Session open(Plugin p, Player target, Layer type, String page, JsonObject data, Map<String, Action> actions) {
            assertSame(player, target);
            return peer.open(p, type, page, data, actions);
        }
    };
    private final ProfilePage profile = new ProfilePage(owner, api);
    private long activeId;
    private Document doc;

    @BeforeEach void setup() {
        when(owner.isEnabled()).thenReturn(true);
        when(owner.getServer()).thenReturn(server);
        when(player.getServer()).thenReturn(server);
        when(server.getPluginManager()).thenReturn(plugins);
        var world = mock(World.class);
        when(world.getName()).thenReturn("world");
        when(player.getWorld()).thenReturn(world);
        when(player.getName()).thenReturn("Explorer");
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.hasPermission("twilight.profile.open")).thenReturn(true);
        peer.setEnabled(true);
        assertEquals(Frame.Type.HELLO, outbound.removeFirst().type());
        peer.receive(Frame.control(Type.READY, 0).encode());
    }
    @AfterEach void disposePage() { if (doc != null) doc.close(); }
    public String loadText(String url) { return null; }
    public FontMetrics fonts() { return (text, font) -> text.length() * 8 * font.scale(); }
    public ScriptRuntime createScriptRuntime(Document document) { return Scripting.rhino().apply(document); }
    public void reportError(String message, Throwable error) { throw new AssertionError(message, error); }
    public boolean send(String channel, String json) {
        assertEquals("action", channel);
        peer.receive(Frame.action(activeId, JsonParser.parseString(json)).encode());
        return true;
    }
    public Map<String, Function<Element, ReplacedContent>> replacedElements() {
        return Map.of("item", element -> new ReplacedContent() {
            public float intrinsicWidth() { return 16; }
            public float intrinsicHeight() { return 16; }
            public void paint(Canvas canvas, float x, float y, float w, float h) {}
        });
    }
    private Frame next(Type type) {
        Frame frame = outbound.removeFirst();
        assertEquals(type, frame.type());
        return frame;
    }
    private void show(Frame frame) throws IOException {
        if (doc != null) doc.close();
        activeId = frame.session();
        String path = "/assets/" + frame.key().replace(":", "/twilight/") + ".html";
        try (var stream = getClass().getResourceAsStream(path)) {
            assertNotNull(stream, path);
            doc = Document.parse(this, "twilight:" + path, new String(stream.readAllBytes(), StandardCharsets.UTF_8),
                    frame.data().toString(), new Viewport(320, 240, 2));
        }
        doc.frame(0);
        assertNull(doc.error());
    }
    private void click(String id) {
        float[] pos = doc.pointerTarget(doc.getElementById(id));
        assertNotNull(pos, id);
        doc.input().mouseMove(pos[0], pos[1], Modifiers.NONE);
        doc.input().mouseDown(pos[0], pos[1], 0, Modifiers.NONE);
        doc.input().mouseUp(pos[0], pos[1], 0, Modifiers.NONE);
        assertNull(doc.error());
    }
    private void update(int time) {
        Frame frame = next(Type.UPDATE);
        assertEquals(activeId, frame.session());
        doc.receive("data", frame.data().toString());
        doc.frame(time);
    }
    private void receiveHtml() {
        Frame offer = next(Type.HTML_SCREEN);
        String hash = offer.data().get("hash").getAsString();
        int size = offer.data().get("bytes").getAsInt();
        activeId = offer.session();
        long transfer = offer.data().get("transfer").getAsLong();
        peer.receive(new Frame(Type.HTML_GET, transfer, hash, new JsonObject()).encode());
        var reader = new HtmlTransfer.Reader();
        byte[] bytes;
        do { bytes = reader.append(next(Type.HTML_PART), size); } while (bytes == null);
        String html = HtmlTransfer.verify(bytes, hash, size, HtmlTransfer.MAX_CHARS);
        assertTrue(outbound.isEmpty());
        peer.receive(new Frame(Type.HTML_READY, transfer, hash, new JsonObject()).encode());
        Frame show = next(Type.HTML_SHOW);
        assertEquals(transfer, show.session());
        assertEquals(hash, show.key());
        if (doc != null) doc.close();
        doc = Document.parse(this, "", html, show.data().toString(), new Viewport(320, 240, 2));
        doc.frame(0);
        assertNull(doc.error());
    }

    @Test void serverOnlyHtmlReplacesTemplateInPlaceAndKeepsLatestDataAndActions() {
        assertThrows(IllegalStateException.class, () -> profile.openHtml(player));
        peer.receive(Frame.control(Type.HTML_CAPABLE, 0).encode());
        profile.openHtml(player);
        receiveHtml();
        long first = activeId;
        assertTrue(doc.body().textContent().contains("Explorer"));
        click("details");
        receiveHtml();
        assertEquals(first, activeId);
        when(player.getLevel()).thenReturn(12);
        click("refresh");
        update(16);
        click("back");
        receiveHtml();
        assertTrue(doc.body().textContent().contains("Lv. 12"));
        when(player.hasPermission("twilight.profile.open")).thenReturn(false);
        click("details");
        assertEquals(first, next(Type.CLOSE).session());
        assertTrue(outbound.isEmpty());
    }
    @Test void opensRefreshesChecksPermissionAndPins() throws IOException {
        profile.open(player);
        show(next(Type.SCREEN));
        float[] box = doc.getElementById("panel").getBoundingClientRect();
        assertTrue(box[0] >= 0 && box[1] >= 0 && box[0]+box[2] <= 320 && box[1]+box[3] <= 240, Arrays.toString(box));
        assertTrue(doc.body().textContent().contains("Bukkit"));
        assertEquals("minecraft:compass", doc.querySelector("item").getAttribute("id"));
        when(player.getLevel()).thenReturn(31);
        click("refresh");
        update(16);
        assertTrue(doc.body().textContent().contains("Lv. 31"));
        click("pin");
        update(32);
        assertTrue(doc.getElementById("feedback").textContent().contains("没有"));
        when(player.hasPermission("twilight.profile.pin")).thenReturn(true);
        click("pin");
        Frame hud = next(Type.HUD);
        assertEquals(activeId, next(Type.CLOSE).session());
        show(hud);
        click("refresh");
        update(16);
        click("dismiss");
        assertEquals(activeId, next(Type.CLOSE).session());
        assertTrue(outbound.isEmpty());
    }
    @Test void loadsOptionalPluginApi() throws IOException {
        var manager = mock(ServicesManager.class);
        var lp = mock(LuckPerms.class);
        var users = mock(UserManager.class);
        var user = mock(User.class);
        when(plugins.isPluginEnabled("LuckPerms")).thenReturn(true);
        when(server.getServicesManager()).thenReturn(manager);
        when(manager.load(LuckPerms.class)).thenReturn(lp);
        when(lp.getUserManager()).thenReturn(users);
        when(users.getUser(player.getUniqueId())).thenReturn(user);
        when(user.getPrimaryGroup()).thenReturn("builder", "architect");
        profile.open(player);
        show(next(Type.SCREEN));
        assertTrue(doc.body().textContent().contains("builder"));
        click("refresh");
        update(16);
        assertTrue(doc.body().textContent().contains("architect"));
    }
    @Test void staleUnknownAndDisabledActionsAreIgnored() {
        profile.open(player);
        long old = next(Type.SCREEN).session();
        profile.open(player);
        long current = next(Type.SCREEN).session();
        peer.receive(new Frame(Type.ACTION, old, "refresh", new JsonObject()).encode());
        peer.receive(new Frame(Type.ACTION, current, "arbitrary", new JsonObject()).encode());
        assertTrue(outbound.isEmpty());
        peer.closeOwnedBy(owner);
        assertEquals(current, next(Type.CLOSE).session());
        peer.receive(new Frame(Type.ACTION, current, "refresh", new JsonObject()).encode());
        assertTrue(outbound.isEmpty());
        peer.receive(Frame.control(Type.DISABLE, 0).encode());
        assertFalse(peer.ready());
        assertThrows(IllegalStateException.class, () -> profile.open(player));
    }
    @Test void independentLayersCloseAndDisconnect() {
        var first = peer.open(owner, TwilightUi.Layer.SCREEN, "demo:first", new JsonObject(), Map.of());
        var opening = next(Type.SCREEN);
        var hud = peer.open(owner, TwilightUi.Layer.HUD, "demo:other", new JsonObject(), Map.of());
        next(Type.HUD);
        peer.receive(Frame.control(Type.CLOSE, opening.session()).encode());
        assertFalse(first.active());
        assertFalse(first.update(new JsonObject()));
        assertTrue(hud.active());
        peer.disconnect();
        assertFalse(hud.active());
        assertTrue(outbound.isEmpty());
    }
    @Test void spoofedAndFloodedActionsAreIgnored() {
        profile.open(player);
        long id = next(Type.SCREEN).session();
        peer.receive(new Frame(Type.ACTION, id + 1, "refresh", new JsonObject()).encode());
        peer.receive(new byte[]{1,2});
        peer.receive(new Frame(Type.UPDATE, id, "", new JsonObject()).encode());
        assertTrue(outbound.isEmpty());
        byte[] repeat = new Frame(Type.ACTION, id, "refresh", new JsonObject()).encode();
        for (int i = 0; i < 100; i++) peer.receive(repeat);
        assertTrue(outbound.size() > 0 && outbound.size() <= 32);
    }
}
