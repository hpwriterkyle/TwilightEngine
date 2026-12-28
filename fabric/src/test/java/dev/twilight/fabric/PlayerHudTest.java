package dev.twilight.fabric;

import dev.twilight.fabric.HudLayout.Part;
import dev.vellum.engine.dom.Document;
import dev.vellum.engine.dom.Element;
import dev.vellum.engine.dom.Viewport;
import dev.vellum.engine.host.*;
import dev.vellum.engine.paint.Canvas;
import dev.vellum.engine.script.*;
import org.junit.jupiter.api.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.Map;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

class PlayerHudTest implements Host {
    private static final String DATA = """
        {"show":{"health":true,"food":true,"armor":true,"xp":true,"hotbar":true},
        "health":12,"maxHealth":20,"absorption":4,"poisoned":false,"withered":false,"frozen":false,
        "hurt":false,"hungry":false,"armor":15,"food":16,"progress":50,"selected":3,"extraHeartHeight":10}
        """;
    private final HudLayout layout = new HudLayout();
    private Document doc;
    public String loadText(String url) { return null; }
    public FontMetrics fonts() { return (text, font) -> text.length() * 8 * font.scale(); }
    public ScriptRuntime createScriptRuntime(Document document) { return Scripting.rhino().apply(document); }
    public void reportError(String message, Throwable error) { throw new AssertionError(message, error); }
    public Map<String, Function<Element, ReplacedContent>> replacedElements() {
        return Map.of("slot", el -> new ReplacedContent() {
            public float intrinsicWidth() { return 18; }
            public float intrinsicHeight() { return 18; }
            public void paint(Canvas canvas, float x, float y, float w, float h) {}
        });
    }
    @BeforeEach void load() throws IOException {
        try (var stream = getClass().getResourceAsStream("/assets/twilight/twilight/player.html")) {
            assertNotNull(stream);
            doc = Document.parse(this, "twilight:twilight/player.html", new String(stream.readAllBytes(), StandardCharsets.UTF_8),
                    DATA, new Viewport(320, 240, 2));
        }
        doc.frame(0);
        assertNull(doc.error());
    }
    @AfterEach void disposePage() { if (doc != null) doc.close(); }

    @Test void metersTrackChangesAndIndependentVisibility() {
        assertArrayEquals(new float[]{69,211,182,5}, doc.getElementById("xp-track").getBoundingClientRect(), 0.1f);
        assertEquals(90, doc.getElementById("xp-fill").getBoundingClientRect()[2], 0.1f);
        assertEquals(46.8, doc.querySelector("#health-track .fill").getBoundingClientRect()[2], 0.2f);
        assertTrue(doc.getElementById("health-track").textContent().contains("+4"));
        doc.patch("progress", "75");
        doc.patch("show", "{\"xp\":true,\"health\":false,\"food\":true,\"armor\":true,\"hotbar\":false}");
        doc.frame(20);
        doc.frame(220);
        assertNull(doc.error());
        assertEquals(135, doc.getElementById("xp-fill").getBoundingClientRect()[2], 0.1f);
        assertNull(doc.getElementById("health-track"));
        assertNull(doc.getElementById("hotbar-track"));
        assertNotNull(doc.getElementById("food-track"));
        assertEquals(185, doc.getElementById("armor-track").getBoundingClientRect()[1], 0.1f);
    }

    @Test void nineSlotsAndSelectionFollowResize() {
        for (int width : new int[]{320, 481, 960}) {
            doc.setViewport(width, 270, 2);
            doc.patch("selected", Integer.toString(width % 9));
            doc.frame(width);
            assertNull(doc.error());
            var slots = doc.querySelectorAll("slot");
            assertEquals(9, slots.size());
            assertEquals(slots.get(width % 9), doc.querySelector("slot.active"));
            layout.begin(width, 270);
            for (int i = 0; i < 9; i++) {
                var pos = slots.get(i).getBoundingClientRect();
                assertEquals(Integer.toString(i), slots.get(i).getAttribute("index"));
                assertArrayEquals(new float[]{width / 2f - 90 + i*20,249,20,20}, pos, 0.1f);
                layout.place(i, Math.round(pos[0] + 2), Math.round(pos[1] + 2));
            }
            layout.finish(doc, EnumSet.allOf(Part.class));
            for (var part : Part.values()) assertTrue(layout.replaces(part), part.name());
        }
    }

    @Test void invalidSlotsRejectEntireHotbarButKeepOtherParts() {
        for (int last : new int[]{-1, 0, 8, 9, 10}) {
            layout.begin(320, 240);
            for (int i = 0; i < 8; i++) layout.place(i, 20 * i, 210);
            if (last == 8) layout.place(8, 140, 210); // overlap
            else if (last == 10) layout.place(8, 310, 210); // clipped
            else if (last != -1) layout.place(last, 160, 210); // duplicate, invalid or missing
            layout.finish(doc, EnumSet.allOf(Part.class));
            assertFalse(layout.replaces(Part.HOTBAR));
            assertTrue(layout.replaces(Part.XP));
        }
    }

    @Test void hiddenMissingAndFailedPagesNeverSuppressVanilla() {
        for (String css : new String[]{"visibility:hidden", "display:none", "opacity:0", "left:-500px"}) {
            doc.getElementById("food-track").setAttribute("style", css);
            doc.frame(50);
            layout.begin(320, 240);
            layout.finish(doc, EnumSet.of(Part.FOOD, Part.HEALTH));
            assertFalse(layout.replaces(Part.FOOD), css);
            assertTrue(layout.replaces(Part.HEALTH));
            assertFalse(layout.replaces(Part.XP));
        }
        layout.begin(320, 240);
        layout.finish(null, EnumSet.allOf(Part.class));
        for (var part : Part.values()) assertFalse(layout.replaces(part));
    }
}
