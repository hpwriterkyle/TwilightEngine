package dev.twilight.bukkit;

import com.google.gson.JsonObject;
import dev.twilight.bukkit.api.TwilightUi.*;
import dev.twilight.protocol.Frame;
import dev.twilight.protocol.Frame.Type;
import org.bukkit.plugin.Plugin;
import java.util.*;
import java.util.function.Consumer;

/** One play connection, never shared between players or reused after disconnect. */
final class Peer {
    private static final byte[] DISABLE = Frame.control(Type.DISABLE, 0).encode();
    private final EnumMap<Layer, View> views = new EnumMap<>(Layer.class);
    private final Consumer<byte[]> send;
    private final Thread serverThread = Thread.currentThread();
    private long nextId;
    private long window = System.nanoTime();
    private int received;
    private boolean ready;

    private final ModuleRegistry.Link modules;
    Peer(Consumer<byte[]> send) { this(send, null); }
    Peer(Consumer<byte[]> send, ModuleRegistry.Link modules) { this.send = send; this.modules = modules; }
    boolean ready() { return ready; }

    Session open(Plugin owner, Layer layer, String page, JsonObject data, Map<String, Action> actions) {
        checkThread();
        if (!ready || !owner.isEnabled()) throw new IllegalStateException("UI connection or owner is inactive");
        var view = new View(owner, layer, ++nextId, Map.copyOf(actions));
        var type = layer == Layer.HUD ? Type.HUD : Type.SCREEN;
        byte[] opening = new Frame(type, view.id, page, data).encode();
        // The client replaces the previous view atomically, with no intermediate close packet.
        send.accept(opening);
        views.put(layer, view);
        return view;
    }

    void receive(byte[] bytes) {
        checkThread();
        long now = System.nanoTime();
        if (now - window >= 1_000_000_000L) { window = now; received = 0; }
        // Even when the action budget is exhausted, the player must be able to revoke consent.
        if (++received > 32 && !Arrays.equals(bytes, DISABLE)) return;
        Frame frame;
        try { frame = Frame.decode(bytes); }
        catch (IllegalArgumentException malformed) { return; }
        if (frame.type() == Type.READY) { ready = true; return; }
        if (frame.type() == Type.DISABLE) { disconnect(); return; }
        if (ready && modules != null && (frame.type() == Type.MODULES || frame.type() == Type.EVENT)) {
            modules.receive(frame);
            return;
        }
        if (!ready || (frame.type() != Type.CLOSE && frame.type() != Type.ACTION)) return;
        for (View view : views.values()) {
            if (view.id != frame.session()) continue;
            if (frame.type() == Type.CLOSE) {
                views.remove(view.layer);
            } else {
                Action action = view.actions.get(frame.key());
                if (action != null && view.owner.isEnabled()) action.handle(view, frame.data());
            }
            return;
        }
    }

    void closeOwnedBy(Plugin owner) {
        for (View view : List.copyOf(views.values())) if (view.owner == owner) view.close();
    }

    void disconnect() { ready = false; views.clear(); if (modules != null) modules.disconnect(); }

    private void checkThread() {
        if (Thread.currentThread() != serverThread) throw new IllegalStateException("Use the Bukkit main thread");
    }

    private final class View implements Session {
        final Plugin owner;
        final Layer layer;
        final long id;
        final Map<String, Action> actions;

        View(Plugin owner, Layer layer, long id, Map<String, Action> actions) {
            this.owner = owner;
            this.layer = layer;
            this.id = id;
            this.actions = actions;
        }

        public boolean active() { checkThread(); return views.get(layer) == this; }
        public boolean update(JsonObject data) {
            if (!active() || !owner.isEnabled()) return false;
            send.accept(new Frame(Type.UPDATE, id, "", data).encode());
            return true;
        }
        public void close() {
            checkThread();
            if (views.remove(layer, this)) send.accept(Frame.control(Type.CLOSE, id).encode());
        }
    }
}
