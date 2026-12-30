package dev.twilight.protocol;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;

class FrameTest {
    private static Frame parse(String json) { return Frame.decode(json.getBytes(StandardCharsets.UTF_8)); }

    @Test void roundTrip() {
        for (Frame.Type type : Frame.Type.values()) {
            Frame message = switch (type) {
                case HUD_CONTROL -> Frame.hudControl("all", "on");
                case HELLO, READY, DISABLE, HTML_CAPABLE -> Frame.control(type, 0);
                case HTML_SCREEN, HTML_HUD -> new HtmlTransfer("<main>同步</main>").offer(type, 1, "demo:news", 2);
                case HTML_GET, HTML_READY, HTML_FAILED, HTML_SHOW -> new Frame(type, 1, "a".repeat(64), new JsonObject());
                case HTML_PART -> new Frame(type, 1, "a".repeat(64), JsonParser.parseString("{\"offset\":0,\"body\":\"YQ==\"}").getAsJsonObject());
                case MODULES -> new Frame(type, 0, "", JsonParser.parseString("{\"menu\":2}").getAsJsonObject());
                case ATTACH -> new Frame(type, 1, "menu", JsonParser.parseString("{\"version\":2}").getAsJsonObject());
                case STATE, EVENT, PART -> new Frame(type, 1, "menu", new JsonObject());
                case CLOSE, DETACH -> Frame.control(type, Long.MAX_VALUE);
                case ACTION -> Frame.action(5, JsonParser.parseString("{\"name\":\"select\",\"args\":{\"index\":42}}"));
                default -> new Frame(type, 87, type == Frame.Type.UPDATE ? "" : "quests:pages/shop",
                        JsonParser.parseString("{\"title\":\"物品 🌙\",\"rows\":[true,null,10]}").getAsJsonObject());
            };
            assertEquals(message, Frame.decode(message.encode()));
        }
    }
    @Test void hudControlsHaveNoFreeFormCommandsOrViewIds() {
        for (String part : Frame.HUD_TARGETS) for (String mode : new String[]{"on", "off", "toggle"}) {
            Frame control = Frame.hudControl(part, mode);
            assertEquals(control, Frame.decode(control.encode()));
        }
        assertThrows(IllegalArgumentException.class, () -> Frame.hudControl("chat", "on"));
        assertThrows(IllegalArgumentException.class, () -> Frame.hudControl("xp", "on; other"));
        assertThrows(IllegalArgumentException.class, () -> new Frame(Frame.Type.HUD_CONTROL, 1, "xp", Frame.hudControl("xp", "on").data()));
    }
    @Test void rejectsInvalidMessages() {
        String ok = new String(Frame.control(Frame.Type.READY,0).encode(), StandardCharsets.UTF_8);
        for (String input : new String[]{ok + "{}", "null", "{}", ok.replace("\"v\":1", "\"v\":2"),
                ok.replace("\"v\":1", "\"v\":1,\"v\":1"), ok.replace("READY", "FOO"),
                ok.replace("{}", "{\"x\":1e999}"), "[".repeat(50) + "]".repeat(50)}) {
            assertThrows(IllegalArgumentException.class, () -> parse(input));
        }
        assertThrows(IllegalArgumentException.class, () -> Frame.decode(new byte[] {(byte)0xc0,(byte)0x80}));
        assertThrows(IllegalArgumentException.class, () -> Frame.decode(new byte[Frame.MAX_BYTES + 1]));
        for (String name : new String[]{"../other", "foo:../secret", "a:b.html", "a:/other", "https://example.org"})
            assertThrows(IllegalArgumentException.class, () -> new Frame(Frame.Type.HUD, 3, name, new JsonObject()));
        var deep = new JsonObject();
        var current = deep;
        for (int i = 0; i < 13; i++) {
            var child = new JsonObject();
            current.add("nested", child);
            current = child;
        }
        assertThrows(IllegalArgumentException.class, () -> new Frame(Frame.Type.UPDATE, 1, "", deep).encode());
        var huge = new JsonObject();
        huge.addProperty("value", "中".repeat(10000));
        assertThrows(IllegalArgumentException.class, () -> new Frame(Frame.Type.UPDATE, 1, "", huge).encode());
        assertThrows(IllegalArgumentException.class, () -> Frame.action(1, JsonParser.parseString("{\"name\":\"x\",\"args\":[]}")));
    }
}
