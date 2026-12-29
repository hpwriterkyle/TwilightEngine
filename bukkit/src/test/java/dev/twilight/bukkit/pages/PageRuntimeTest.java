package dev.twilight.bukkit.pages;

import com.google.gson.JsonObject;
import dev.twilight.bukkit.api.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.*;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import java.util.function.BiConsumer;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PageRuntimeTest {
    final JavaPlugin engine = mock(JavaPlugin.class);
    final Plugin plugin = mock(Plugin.class);
    final TwilightUi ui = mock(TwilightUi.class);
    final TwilightModules modules = mock(TwilightModules.class);
    final Server server = mock(Server.class);
    final PluginManager manager = mock(PluginManager.class);
    final Player player = mock(Player.class);

    @BeforeEach void setup() {
        when(engine.getServer()).thenReturn(server);
        when(server.getPluginManager()).thenReturn(manager);
        when(plugin.isEnabled()).thenReturn(true);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.isOnline()).thenReturn(true);
        when(player.getWorld()).thenReturn(mock(World.class));
    }

    @Test void permissionsCooldownAndLastGoodConfiguration(@TempDir Path root) throws Exception {
        var path = Files.createDirectories(root.resolve("pages")).resolve("shop.html");
        Files.writeString(path, """
                <tw-page permission="shop.open"></tw-page>
                <button tw-action="market:buy" tw-permission="shop.buy" tw-cooldown="20">buy</button>
                <button tw-command="warp home">home</button>
                """);
        when(engine.getDataFolder()).thenReturn(root.toFile());
        when(plugin.getName()).thenReturn("Market");
        when(player.hasPermission("twilight.pages.reload")).thenReturn(true);
        var view = mock(TwilightUi.Session.class);
        when(view.active()).thenReturn(true);
        Map<String,TwilightUi.Action> buttons = new HashMap<>();
        when(ui.openHtml(eq(engine), eq(player), eq(TwilightUi.Layer.SCREEN), eq("pages:shop"), anyString(), any(), anyMap()))
                .thenAnswer(call -> { buttons.putAll(call.getArgument(6)); return view; });
        var pages = new PageRuntime(engine, ui, modules, () -> {});
        pages.onCommand(player, null, "twpage", new String[]{"reload"});
        var calls = new ArrayList<Player>();
        pages.register(plugin, "buy", (p,s) -> calls.add(p));
        assertFalse(pages.open(player, "shop"));
        when(player.hasPermission("shop.open")).thenReturn(true);
        assertFalse(pages.open(player, "shop"));
        when(ui.supportsHtml(player)).thenReturn(true);
        assertTrue(pages.open(player, "shop"));
        var args = new JsonObject(); args.addProperty("command", "not-the-configured-command");
        buttons.get("a0").handle(view, args); assertTrue(calls.isEmpty());
        when(player.hasPermission("shop.buy")).thenReturn(true);
        buttons.get("a0").handle(view, args); buttons.get("a0").handle(view, args);
        assertEquals(List.of(player), calls);
        Files.writeString(path, "<button tw-console='no'>bad</button>");
        pages.onCommand(player, null, "twpage", new String[]{"reload"});
        verify(view, never()).close();
        buttons.get("a1").handle(view, args);
        verify(player).performCommand("warp home");
        verify(player, never()).performCommand("not-the-configured-command");
        verify(view).close();
    }

    @Test void bridgeRejectsStaleWindowAndChangedSlotBeforeNativeClick() throws Exception {
        when(manager.getPlugin("TrMenu")).thenReturn(plugin);
        when(ui.supportsHtml(player)).thenReturn(true);
        var endpoint = mock(TwilightModules.Endpoint.class);
        when(endpoint.ready(player)).thenReturn(true);
        Map<String,BiConsumer<Player, JsonObject>> callbacks = new HashMap<>();
        when(modules.register(eq(engine), eq("twilight.trmenu"), eq(1), anyMap(), any(), any()))
                .thenAnswer(call -> { callbacks.putAll(call.getArgument(3)); return endpoint; });
        var messages = new ArrayList<String>();
        when(endpoint.publish(eq(player), anyString(), any())).thenAnswer(call -> { messages.add(call.getArgument(1)); return true; });
        var skin = Template.compile("store", "<main id=trmenu tw-trmenu-icon=buy></main>", true);
        var catalog = new Catalog(Map.of(), Map.of(), Map.of("store.html", skin), Map.of(), Set.of(), 5);
        var window = new Object();
        var first = new TrMenuAccess.Snapshot(window, skin, new JsonObject());
        var changed = new JsonObject(); changed.addProperty("page", 2);
        try (var factory = mockConstruction(TrMenuAccess.class)) {
            var bridge = new TrMenuBridge(engine, ui, modules);
            bridge.reload(catalog);
            when(factory.constructed().getFirst().read(player, 3, catalog)).thenReturn(null, first, first,
                    new TrMenuAccess.Snapshot(window, skin, changed), null);
            var args = new JsonObject(); args.addProperty("rows", 3); args.addProperty("window", 5);
            callbacks.get("watch").accept(player, args); assertTrue(messages.isEmpty());
            bridge.tick(); assertEquals(List.of("show"), messages);
            args.addProperty("key", "b0"); args.addProperty("revision", 1); args.addProperty("nonce", 7);
            args.addProperty("window", 4); callbacks.get("press").accept(player, args);
            assertEquals(List.of("show"), messages);
            args.addProperty("window", 5); callbacks.get("press").accept(player, args);
            callbacks.get("press").accept(player, args); // slot/page changed; no second allow
            bridge.tick();
            assertEquals(List.of("show", "allow", "show", "hide"), messages);
            bridge.disable(); verify(endpoint).close();
        }
    }
}
