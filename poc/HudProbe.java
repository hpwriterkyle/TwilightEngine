import dev.vellum.engine.dom.Document;
import dev.vellum.engine.dom.Element;
import dev.vellum.engine.dom.Viewport;
import dev.vellum.engine.event.Modifiers;
import dev.vellum.engine.host.FontMetrics;
import dev.vellum.engine.host.Host;
import dev.vellum.engine.host.ReplacedContent;
import dev.vellum.engine.paint.Canvas;
import dev.vellum.engine.script.ScriptRuntime;
import dev.vellum.engine.script.Scripting;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Headless Vellum probe. Fonts and item geometry are stand-ins, not Minecraft rendering. */
class HudProbe implements Host {
    private final List<String> messages = new ArrayList<>();

    public FontMetrics fonts() { return (text, font) -> text.length() * 8 * font.scale(); }
    public String loadText(String url) { return null; }
    public ScriptRuntime createScriptRuntime(Document doc) { return Scripting.rhino().apply(doc); }
    public void reportError(String message, Throwable error) { throw new AssertionError(message, error); }
    public boolean send(String channel, String json) { return messages.add(channel + ":" + json); }
    public Map<String, Function<Element, ReplacedContent>> replacedElements() {
        return Map.of("item", element -> new ReplacedContent() {
            public float intrinsicWidth() { return 16; }
            public float intrinsicHeight() { return 16; }
            public void paint(Canvas c, float x, float y, float width, float height) {}
        });
    }

    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }

    private static void click(Document doc, Element button) {
        float[] xy = doc.pointerTarget(button);
        check(xy != null, "button is not reachable");
        doc.input().mouseMove(xy[0], xy[1], Modifiers.NONE);
        doc.input().mouseDown(xy[0], xy[1], 0, Modifiers.NONE);
        doc.input().mouseUp(xy[0], xy[1], 0, Modifiers.NONE);
    }

    private void run(String html, int width, int height) {
        var doc = Document.parse(this, "vellum:vellum/demo/toast.html", html, null, new Viewport(width, height, 2));
        try {
            doc.frame(0);
            check(doc.error() == null, "page load: " + doc.error());
            var box = doc.getElementById("quest").getBoundingClientRect();
            check(box[0] >= 0 && box[1] >= 0 && Math.abs(box[0] + box[2] - width + 10) < 1
                    && box[1] + box[3] <= height, "HUD is not anchored inside the viewport");
            var item = doc.querySelector("item");
            check("minecraft:amethyst_shard".equals(item.getAttribute("id")) && item.hasAttribute("tooltip"), "item");
            check("3".equals(item.getAttribute("count")), "initial count");
            float initial = doc.getElementById("fill").getBoundingClientRect()[2];
            var button = doc.getElementById("collect");
            click(doc, button);
            doc.frame(8);
            check("4".equals(item.getAttribute("count")), "local preview click");
            doc.patch("collected", "6");
            doc.frame(16);
            check("6".equals(item.getAttribute("count")), "item count patch");
            check("6 / 8".equals(doc.getElementById("progress").textContent()), "text patch");
            float updated = doc.getElementById("fill").getBoundingClientRect()[2];
            check(initial > 0 && Math.abs(updated - 2 * initial) < 1, "progress bar patch");
            click(doc, button);
            doc.frame(32);
            check("7".equals(item.getAttribute("count")), "first click feedback");
            click(doc, button);
            doc.frame(48);
            check("已集齐 · 重新演示".equals(button.textContent()), "completion feedback");
            click(doc, button);
            doc.frame(64);
            check("3".equals(item.getAttribute("count")), "reset");
            check(messages.equals(List.of("answer:\"preview:4\"", "answer:\"preview:7\"", "answer:\"preview:8\"", "answer:\"preview:3\"")), "messages: " + messages);
            check(doc.error() == null, "runtime: " + doc.error());
            System.out.printf("PASS %dx%d | item 3 -> 4 -> 6 | bar %.1f -> %.1f | %s%n", width, height, initial, updated, messages);
        } finally {
            doc.close();
        }
    }

    public static void main(String[] args) throws Exception {
        String html = Files.readString(Path.of(args[0]));
        new HudProbe().run(html, 320, 240);
        new HudProbe().run(html, 640, 360);
        new HudProbe().run(html, 854, 480);
    }
}
