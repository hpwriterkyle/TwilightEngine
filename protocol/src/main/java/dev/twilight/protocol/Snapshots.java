package dev.twilight.protocol;

import com.google.gson.JsonObject;
import java.io.ByteArrayOutputStream;
import java.util.*;
import java.util.function.Consumer;
import static java.nio.charset.StandardCharsets.UTF_8;
import static dev.twilight.protocol.Frame.Type.*;

/** Server-to-client only. Each publish writes one contiguous run on the ordered play stream. */
public final class Snapshots {
    public static final int MAX_BYTES = 4 * 1024 * 1024;
    private static final int CHUNK = 16 * 1024;
    private Snapshots() {}

    public static boolean publish(long session, String name, JsonObject data, long serial, Consumer<byte[]> send) {
        Frame.validateData(data, 1);
        byte[] bytes = data.toString().getBytes(UTF_8);
        if (bytes.length > MAX_BYTES) return false;
        if (bytes.length <= Frame.MAX_BYTES - 256) {
            send.accept(new Frame(STATE, session, name, data).encode());
            return true;
        }
        for (int pos = 0; pos < bytes.length; pos += CHUNK) {
            JsonObject part = new JsonObject();
            part.addProperty("id", serial);
            part.addProperty("size", bytes.length);
            part.addProperty("offset", pos);
            part.addProperty("body", Base64.getEncoder().encodeToString(
                    Arrays.copyOfRange(bytes, pos, Math.min(bytes.length, pos + CHUNK))));
            send.accept(new Frame(PART, session, name, part).encode());
        }
        return true;
    }

    /** At most one partial snapshot per connection. No allocation based on untrusted total size. */
    public static final class Reader {
        private long serial, session, started;
        private String name;
        private int size;
        private ByteArrayOutputStream pending;

        public void reset() { pending = null; }
        public void expire(long now) { if (now - started > 10_000_000_000L) reset(); }

        public JsonObject accept(Frame frame, long now) {
            expire(now);
            if (frame.type() == STATE) { reset(); return frame.data(); }
            if (frame.type() != PART) throw new IllegalArgumentException();
            try {
                JsonObject part = frame.data();
                long id = Long.parseLong(part.get("id").getAsString());
                int total = Integer.parseInt(part.get("size").getAsString());
                int pos = Integer.parseInt(part.get("offset").getAsString());
                if (total < 1 || total > MAX_BYTES || pos < 0 || pos >= total || id < 1) throw new IllegalArgumentException();
                if (pos == 0) {
                    serial = id; size = total; session = frame.session(); name = frame.key(); started = now;
                    pending = new ByteArrayOutputStream(CHUNK);
                }
                if (pending == null || id != serial || size != total || session != frame.session()
                        || !name.equals(frame.key()) || pending.size() != pos) throw new IllegalArgumentException();
                byte[] bytes = Base64.getDecoder().decode(part.get("body").getAsString());
                if (bytes.length != Math.min(size - pos, CHUNK)) throw new IllegalArgumentException();
                pending.writeBytes(bytes);
                if (pending.size() < size) return null;
                byte[] body = pending.toByteArray();
                reset();
                return Frame.parseObject(body, 1);
            } catch (RuntimeException malformed) { reset(); return null; }
        }
    }
}
