package dev.twilight.protocol;

import com.google.gson.*;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;

/** Plugin messages carry exactly one UTF-8 JSON object, without an extra length prefix. */
public record Frame(Type type, long session, String key, JsonObject data) {
    public static final String CHANNEL = "twilight:ui";
    public static final int VERSION = 1;
    public static final int MAX_BYTES = 24 * 1024;
    private static final Pattern PAGE = Pattern.compile("[a-z][a-z0-9_-]{0,31}:[a-z0-9_-]{1,48}(/[a-z0-9_-]{1,48}){0,3}");
    private static final Pattern ACTION = Pattern.compile("[a-z][a-z0-9_.-]{0,47}");

    public static final List<String> HUD_TARGETS = List.of("all", "health", "food", "armor", "hotbar", "xp");

    public enum Type { HELLO, READY, DISABLE, HUD_CONTROL, SCREEN, HUD, UPDATE, ACTION, CLOSE, MODULES, ATTACH, DETACH, EVENT, STATE, PART,
        HTML_CAPABLE, HTML_SCREEN, HTML_HUD, HTML_GET, HTML_PART, HTML_READY, HTML_FAILED, HTML_SHOW }

    public Frame {
        if (type == null || key == null || data == null || session < 0) throw invalid();
        boolean handshake = type == Type.HELLO || type == Type.READY || type == Type.DISABLE || type == Type.MODULES
                || type == Type.HTML_CAPABLE || type == Type.HUD_CONTROL;
        if (handshake != (session == 0)) throw invalid();
        boolean valid = switch (type) {
            case HUD_CONTROL -> HUD_TARGETS.contains(key) && data.size() == 1
                    && data.has("mode") && data.get("mode").isJsonPrimitive()
                    && List.of("on", "off", "toggle").contains(data.get("mode").getAsString());
            case SCREEN, HUD -> PAGE.matcher(key).matches();
            case HTML_SCREEN, HTML_HUD -> PAGE.matcher(key).matches() && HtmlTransfer.validOffer(data);
            case HTML_GET, HTML_READY, HTML_FAILED -> HtmlTransfer.validHash(key) && data.size() == 0;
            case HTML_SHOW -> HtmlTransfer.validHash(key);
            case HTML_PART -> HtmlTransfer.validHash(key) && HtmlTransfer.validPart(data);
            case ACTION, STATE, PART -> validName(key);
            case EVENT -> validName(key) && data.toString().getBytes(StandardCharsets.UTF_8).length <= 2048;
            case MODULES -> key.isEmpty() && data.size() <= 64 && data.entrySet().stream()
                    .allMatch(e -> validName(e.getKey()) && validVersion(e.getValue()));
            case ATTACH -> validName(key) && data.size() == 1 && validVersion(data.get("version"));
            case UPDATE -> key.isEmpty();
            default -> key.isEmpty() && data.size() == 0;
        };
        if (!valid) throw invalid();
    }

    public static boolean validName(String name) { return name != null && ACTION.matcher(name).matches(); }
    private static boolean validVersion(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()
                && value.getAsString().matches("[1-9][0-9]{0,8}");
    }

    /** A closed set of switches, never a command string to execute on the client. */
    public static Frame hudControl(String part, String mode) {
        JsonObject data = new JsonObject();
        data.addProperty("mode", mode);
        return new Frame(Type.HUD_CONTROL, 0, part, data);
    }

    public static Frame control(Type type, long id) { return new Frame(type, id, "", new JsonObject()); }

    public static Frame action(long session, JsonElement message) {
        if (message == null || !message.isJsonObject()) throw invalid();
        JsonObject obj = message.getAsJsonObject();
        JsonElement name = obj.get("name");
        if (name == null || !name.isJsonPrimitive() || !name.getAsJsonPrimitive().isString()) throw invalid();
        if (obj.has("args") && !obj.get("args").isJsonObject()) throw invalid();
        return new Frame(Type.ACTION, session, name.getAsString(),
                obj.has("args") ? obj.getAsJsonObject("args") : new JsonObject());
    }

    static void validateData(JsonElement value, int depth) {
        if (depth > 12) throw invalid();
        if (value.isJsonArray()) {
            for (var child : value.getAsJsonArray()) validateData(child, depth + 1);
        } else if (value.isJsonObject()) {
            for (var entry : value.getAsJsonObject().entrySet()) validateData(entry.getValue(), depth + 1);
        } else if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
            if (value.getAsString().length() > 64 || !Double.isFinite(value.getAsDouble())) throw invalid();
        }
    }

    public byte[] encode() {
        validateData(data, 1);
        JsonObject root = new JsonObject();
        root.addProperty("v", VERSION);
        root.addProperty("type", type.name());
        root.addProperty("session", session);
        root.addProperty("key", key);
        root.add("data", data);
        byte[] bytes = root.toString().getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_BYTES) throw invalid();
        return bytes;
    }

    static JsonObject parseObject(byte[] bytes, int depth) {
        try {
            String json = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            JsonReader in = new JsonReader(new StringReader(json));
            JsonObject obj = read(in, depth).getAsJsonObject();
            if (in.peek() != JsonToken.END_DOCUMENT) throw invalid();
            return obj;
        } catch (IOException | RuntimeException e) { throw invalid(); }
    }

    public static Frame decode(byte[] bytes) {
        if (bytes.length == 0 || bytes.length > MAX_BYTES) throw invalid();
        try {
            JsonObject obj = parseObject(bytes, 0);
            if (obj.size() != 5 || !new JsonPrimitive(VERSION).equals(obj.get("v"))) throw invalid();
            var id = obj.getAsJsonPrimitive("session");
            if (id == null || !id.isNumber() || !obj.has("key") || !obj.has("type") || !obj.has("data")) throw invalid();
            if (!obj.getAsJsonPrimitive("key").isString() || !obj.getAsJsonPrimitive("type").isString()) throw invalid();
            return new Frame(Type.valueOf(obj.get("type").getAsString()), Long.parseLong(id.getAsString()),
                    obj.get("key").getAsString(), obj.getAsJsonObject("data"));
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Invalid Twilight frame", e);
        }
    }

    // Check depth and duplicates before constructing a tree. Gson's default parser is lenient.
    private static JsonElement read(JsonReader in, int depth) throws IOException {
        if (depth > 12) throw invalid();
        return switch (in.peek()) {
            case BEGIN_OBJECT -> {
                in.beginObject();
                JsonObject obj = new JsonObject();
                while (in.hasNext()) {
                    String name = in.nextName();
                    if (obj.has(name)) throw invalid();
                    obj.add(name, read(in, depth + 1));
                }
                in.endObject();
                yield obj;
            }
            case BEGIN_ARRAY -> {
                in.beginArray();
                JsonArray array = new JsonArray();
                while (in.hasNext()) array.add(read(in, depth + 1));
                in.endArray();
                yield array;
            }
            case NUMBER -> {
                String text = in.nextString();
                if (text.length() > 64 || !Double.isFinite(Double.parseDouble(text))) throw invalid();
                yield new JsonPrimitive(new java.math.BigDecimal(text));
            }
            case BOOLEAN -> new JsonPrimitive(in.nextBoolean());
            case STRING -> new JsonPrimitive(in.nextString());
            case NULL -> { in.nextNull(); yield JsonNull.INSTANCE; }
            default -> throw invalid();
        };
    }

    private static IllegalArgumentException invalid() { return new IllegalArgumentException("Invalid Twilight frame"); }
}
