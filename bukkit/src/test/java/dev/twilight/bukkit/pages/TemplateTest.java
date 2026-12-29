package dev.twilight.bukkit.pages;

import com.google.gson.JsonParser;
import dev.vellum.engine.dom.*;
import dev.vellum.engine.event.Modifiers;
import dev.vellum.engine.host.*;
import dev.vellum.engine.paint.Canvas;
import dev.vellum.engine.script.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.Function;
import static org.junit.jupiter.api.Assertions.*;

class TemplateTest implements Host {
    private final List<String> clicks = new ArrayList<>();
    private Document doc;
    @AfterEach void dispose() { if (doc != null) doc.close(); }
    public String loadText(String url) { return null; }
    public FontMetrics fonts() { return (text, font) -> text.length() * 7 * font.scale(); }
    public ScriptRuntime createScriptRuntime(Document doc) { return Scripting.rhino().apply(doc); }
    public void reportError(String message, Throwable error) { throw new AssertionError(message, error); }
    public boolean send(String channel, String json) {
        assertEquals("action", channel);
        clicks.add(JsonParser.parseString(json).getAsJsonObject().get("name").getAsString());
        return true;
    }
    public Map<String, Function<Element, ReplacedContent>> replacedElements() {
        return Map.of("item", element -> new ReplacedContent() {
            public float intrinsicWidth() { return 16; }
            public float intrinsicHeight() { return 16; }
            public void paint(Canvas canvas, float x, float y, float w, float h) {}
        });
    }
    private Template example(String path, boolean bridge) throws Exception {
        try (var stream = getClass().getResourceAsStream(path)) {
            assertNotNull(stream);
            return Template.compile("demo", new String(stream.readAllBytes(), StandardCharsets.UTF_8), bridge);
        }
    }
    private void load(Template page, String data) {
        doc = Document.parse(this, "", page.html(), data, new Viewport(360, 240, 2));
        doc.frame(0);
        assertNull(doc.error());
    }
    @Test void builtInScreenActuallySendsOpaqueActions() throws Exception {
        var page = example("/pages/welcome.html", false);
        assertEquals("welcome", page.id());
        assertEquals(Set.of("twwelcome"), page.aliases());
        assertEquals(20, page.refresh());
        assertFalse(page.html().contains("tw-message"));
        assertFalse(page.html().contains("旅途愉快"));
        assertTrue(page.html().contains("<item"));
        load(page, """
            {"player":{"world":"world","level":7,"name":"Explorer"},"server":{"online":2}}
            """);
        assertTrue(doc.body().textContent().contains("Explorer"));
        for (var id : List.of("hello", "refresh", "close")) {
            float[] pos = doc.pointerTarget(doc.getElementById(id));
            assertNotNull(pos, id);
            doc.input().mouseMove(pos[0], pos[1], Modifiers.NONE);
            doc.input().mouseDown(pos[0], pos[1], 0, Modifiers.NONE);
            doc.input().mouseUp(pos[0], pos[1], 0, Modifiers.NONE);
            assertNull(doc.error());
        }
        assertEquals(List.of("a0", "a1", "a2"), clicks);
        assertEquals(20, page.buttons().get("a0").cooldown());
    }
    @Test void declarationsAndPapiAreNotSentToClients() {
        var page = Template.compile("shop", """
            <tw-data name="coins" provider="papi" value="%vault_eco_balance%"></tw-data>
            <p>{{ coins }} / %player_name%</p>
            <button tw-command="warp spawn" tw-permission="warp.go">Go</button>
            """, false);
        assertEquals("warp spawn", page.buttons().get("a0").value());
        assertEquals("warp.go", page.buttons().get("a0").permission());
        assertFalse(page.html().contains("warp"));
        assertFalse(page.html().contains("%"));
        var data = new com.google.gson.JsonObject();
        page.placeholders().forEach((k,v) -> data.addProperty(k, v.equals("%player_name%") ? "Sam" : "123"));
        data.add("allowed", JsonParser.parseString("{\"a0\":false}"));
        load(page, data.toString());
        assertTrue(doc.body().textContent().contains("123 / Sam"));
    }
    @Test void bridgeCompilesRealControlsAndResolvesOnlyActiveUniqueIcons() throws Exception {
        var skin = example("/menus/trmenu/example.html.disabled", true);
        load(skin, """
            {"trmenu":{"title":"Demo","icons":{"shop":{"item":"minecraft:emerald","name":"Shop"}}}}
            """);
        var button = doc.getElementById("shop");
        assertNotNull(doc.pointerTarget(button));
        assertEquals("trmenu", button.getAttribute("data-action"));
        var icon = skin.targets().get(button.getAttribute("data-id"));
        assertEquals(13, TrMenuAccess.resolve(Map.of(13, "shop"), icon));
        assertEquals(-1, TrMenuAccess.resolve(Map.of(13, "shop", 2, "shop"), icon));
        assertEquals(-1, TrMenuAccess.resolve(Map.of(), new Template.Target("", 13)));
    }
    @Test void rejectUntrustedOrAmbiguousBindings() {
        for (String attrs : List.of("tw-command='/op foo'", "tw-command='pay {{ target }}'", "tw-console='op'",
                "tw-open='../../x'", "tw-close tw-refresh", "tw-close tw-close", "tw-trmenu-slot='13'", "tw-action='missing_namespace'"))
            assertThrows(IllegalArgumentException.class, () -> Template.compile("demo", "<button " + attrs + ">Go</button>", false), attrs);
        for (String attrs : List.of("tw-command='help'", "tw-trmenu-slot='54'", "tw-trmenu-icon=''"))
            assertThrows(IllegalArgumentException.class, () -> Template.compile("demo", "<main id=trmenu " + attrs + "></main>", true));
    }
    @Test void catalogChecksReferencesAndShortcuts(@TempDir Path root) throws Exception {
        Path pages = Files.createDirectories(root.resolve("pages"));
        Path dir = Files.createDirectories(root.resolve("menus/trmenu"));
        Files.writeString(dir.resolve("main.html"), "<main id=trmenu tw-trmenu-slot=0></main>");
        Files.writeString(dir.resolve("bridge.yml"), "overrides: {shop: main.html}\nexclude: [main]\n");
        Files.writeString(pages.resolve("a.html"), "<tw-page command=twstart></tw-page><button tw-open=b>go</button>");
        assertThrows(IllegalArgumentException.class, () -> Catalog.read(root));
        Files.writeString(pages.resolve("b.html"), "<tw-page command=twstart></tw-page>");
        assertThrows(IllegalArgumentException.class, () -> Catalog.read(root));
        Files.writeString(pages.resolve("b.html"), "<button tw-close>exit</button>");
        var catalog = Catalog.read(root);
        assertEquals("a", catalog.aliases().get("twstart"));
        assertNotNull(catalog.skin("shop"));
        assertNull(catalog.skin("main"));
        assertNull(catalog.skin("other"));
    }
}
