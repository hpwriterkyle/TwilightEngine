package dev.twilight.protocol;

import com.google.gson.JsonObject;
import dev.twilight.protocol.Frame.Type;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import static java.nio.charset.StandardCharsets.UTF_8;

/** One UTF-8 template. Data and actions are separate, never part of a cache entry. */
public final class HtmlTransfer {
    public static final int MAX_CHARS = 200_000; // Vellum's inline page limit
    public static final int MAX_BYTES = 3 * MAX_CHARS;
    private static final int CHUNK = 16 * 1024;
    private static final Pattern HASH = Pattern.compile("[0-9a-f]{64}");
    private final byte[] bytes;
    private final String hash;

    public HtmlTransfer(String html) {
        if (html.length() > MAX_CHARS || html.isBlank() || !UTF_8.newEncoder().canEncode(html))
            throw new IllegalArgumentException("Invalid or oversized HTML");
        bytes = html.getBytes(UTF_8);
        hash = hash(bytes);
    }

    public String hash() { return hash; }

    public static String hash(byte[] bytes) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }

    static boolean validHash(String key) { return HASH.matcher(key).matches(); }
    private static boolean string(JsonObject data, String name) {
        return data.has(name) && data.get(name).isJsonPrimitive() && data.getAsJsonPrimitive(name).isString();
    }
    private static boolean size(JsonObject data, String name) {
        return data.has(name) && data.get(name).isJsonPrimitive() && data.getAsJsonPrimitive(name).isNumber()
                && data.get(name).getAsString().matches("[0-9]{1,6}") && data.get(name).getAsInt() <= MAX_BYTES;
    }
    static boolean validOffer(JsonObject data) {
        return data.size() == 3 && string(data, "hash") && validHash(data.get("hash").getAsString())
                && data.has("transfer") && data.get("transfer").isJsonPrimitive() && data.getAsJsonPrimitive("transfer").isNumber()
                && data.get("transfer").getAsString().matches("[1-9][0-9]{0,18}") && data.get("transfer").getAsLong() > 0
                && size(data, "bytes") && data.get("bytes").getAsInt() > 0;
    }
    static boolean validPart(JsonObject data) {
        return data.size() == 2 && size(data, "offset") && string(data, "body");
    }

    /** Offers identify the view. All transfer messages use a fresh ID, even for a return to a previous digest. */
    public Frame offer(Type type, long session, String page, long transfer) {
        JsonObject data = new JsonObject();
        data.addProperty("transfer", transfer);
        data.addProperty("hash", hash);
        data.addProperty("bytes", bytes.length);
        return new Frame(type, session, page, data);
    }

    public void publish(long transfer, Consumer<byte[]> send) {
        for (int pos = 0; pos < bytes.length; pos += CHUNK) {
            JsonObject part = new JsonObject();
            part.addProperty("offset", pos);
            part.addProperty("body", Base64.getEncoder().encodeToString(
                    Arrays.copyOfRange(bytes, pos, Math.min(bytes.length, pos + CHUNK))));
            send.accept(new Frame(Type.HTML_PART, transfer, hash, part).encode());
        }
    }

    /** Used for both disk hits and reassembled packets. Never decode a partial UTF-8 sequence. */
    public static String verify(byte[] bytes, String hash, int size, int maxChars) {
        if (bytes.length != size || bytes.length > MAX_BYTES || !hash(bytes).equals(hash))
            throw new IllegalArgumentException("HTML length or digest mismatch");
        try {
            String html = UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            if (html.length() > Math.min(MAX_CHARS, maxChars) || html.isBlank()) throw new IllegalArgumentException();
            return html;
        } catch (CharacterCodingException malformed) { throw new IllegalArgumentException(malformed); }
    }

    /** One reader per pending offer. Discard on any error, timeout, cancellation or replacement. */
    public static final class Reader {
        private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        public byte[] append(Frame part, int size) {
            JsonObject data = part.data();
            if (part.type() != Type.HTML_PART || size > MAX_BYTES || buffer.size() >= size
                    || data.get("offset").getAsInt() != buffer.size()) throw new IllegalArgumentException();
            byte[] body = Base64.getDecoder().decode(data.get("body").getAsString());
            if (body.length != Math.min(size - buffer.size(), CHUNK)) throw new IllegalArgumentException();
            buffer.writeBytes(body);
            return buffer.size() == size ? buffer.toByteArray() : null;
        }
    }
}
