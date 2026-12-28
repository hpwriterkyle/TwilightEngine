package dev.twilight.fabric;

import com.google.gson.JsonObject;
import dev.twilight.fabric.api.ClientModules;
import dev.twilight.protocol.Frame;
import dev.twilight.protocol.Snapshots;
import java.util.*;
import java.util.function.Consumer;
import org.slf4j.LoggerFactory;
import static dev.twilight.protocol.Frame.Type.*;

/** Internal connection state. Extensions retain only their own endpoint across reconnects. */
public final class ModuleClient {
    private static final Map<String, Extension> installed = new LinkedHashMap<>();
    private static final Map<Long, Extension> active = new HashMap<>();
    private static final Snapshots.Reader reader = new Snapshots.Reader();
    private static Consumer<Frame> sender;

    private ModuleClient() {}

    public static ClientModules.Endpoint register(String name, int version, Map<String, Consumer<JsonObject>> topics, Runnable reset) {
        if (sender != null || installed.size() >= 64 || installed.containsKey(name)) throw new IllegalStateException(name);
        if (!Frame.validName(name) || version <= 0 || version > 999999999 || !topics.keySet().stream().allMatch(Frame::validName))
            throw new IllegalArgumentException(name);
        Extension ext = new Extension(version, Map.copyOf(topics), Objects.requireNonNull(reset));
        installed.put(name, ext);
        return ext;
    }

    static void connect(Consumer<Frame> send) {
        sender = send;
        if (installed.isEmpty()) return;
        JsonObject versions = new JsonObject();
        installed.forEach((name, ext) -> versions.addProperty(name, ext.version));
        send.accept(new Frame(MODULES, 0, "", versions));
    }

    static void receive(Frame frame) {
        if (sender == null) return;
        if (frame.type() == ATTACH) {
            Extension ext = installed.get(frame.key());
            if (ext != null && ext.version == frame.data().get("version").getAsInt()
                    && !ext.active() && !active.containsKey(frame.session())) {
                ext.id = frame.session();
                active.put(ext.id, ext);
            }
            return;
        }
        Extension ext = active.get(frame.session());
        if (ext == null) return;
        if (frame.type() == DETACH) {
            active.remove(ext.id);
            ext.clear();
            reader.reset();
        } else if (frame.type() == STATE || frame.type() == PART) {
            var listener = ext.topics.get(frame.key());
            if (listener == null) return;
            JsonObject data = reader.accept(frame, System.nanoTime());
            if (data != null) safe(() -> listener.accept(data));
        }
    }

    static void tick() { reader.expire(System.nanoTime()); }
    static void disconnect() {
        sender = null;
        reader.reset();
        var detached = List.copyOf(active.values());
        active.clear();
        detached.forEach(Extension::clear);
    }
    private static void safe(Runnable run) {
        try { run.run(); }
        catch (RuntimeException ex) { LoggerFactory.getLogger("TwilightEngine").warn("Client extension callback failed", ex); }
    }

    private static final class Extension implements ClientModules.Endpoint {
        final int version;
        final Map<String, Consumer<JsonObject>> topics;
        final Runnable reset;
        long id;
        Extension(int version, Map<String, Consumer<JsonObject>> topics, Runnable reset) {
            this.version = version; this.topics = topics; this.reset = reset;
        }
        void clear() { id = 0; safe(reset); }
        public boolean active() { return id != 0 && sender != null; }
        public boolean action(String name, JsonObject args) {
            if (!active()) return false;
            try { sender.accept(new Frame(EVENT, id, name, args)); return true; }
            catch (IllegalArgumentException badArgs) { return false; }
        }
    }
}
