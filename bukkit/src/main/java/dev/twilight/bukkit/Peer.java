package dev.twilight.bukkit;

import com.google.gson.JsonObject;
import dev.twilight.bukkit.api.TwilightUi.*;
import dev.twilight.protocol.Frame;
import dev.twilight.protocol.Frame.Type;
import dev.twilight.protocol.HtmlTransfer;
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
    private boolean offered, ready, htmlCapable;

    private final ModuleRegistry.Link modules;
    Peer(Consumer<byte[]> send) { this(send, null); }
    Peer(Consumer<byte[]> send, ModuleRegistry.Link modules) { this.send = send; this.modules = modules; }
    void setEnabled(boolean enabled) {
        checkThread();
        if (enabled == offered && (!enabled || ready)) return;
        offered = enabled;
        if (!enabled) disconnect();
        else { received = 0; window = System.nanoTime(); }
        send.accept(Frame.control(enabled ? Type.HELLO : Type.DISABLE, 0).encode());
    }

    void hud(String part, String mode) {
        checkThread();
        send.accept(Frame.hudControl(part, mode).encode());
    }

    boolean ready() { return ready; }
    boolean supportsHtml() { return ready && htmlCapable; }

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

    Session openHtml(Plugin owner, Layer layer, String page, String html, JsonObject data, Map<String, Action> actions) {
        checkThread();
        if (!supportsHtml() || !owner.isEnabled()) throw new IllegalStateException("HTML connection or owner is inactive");
        var view = new HtmlView(owner, layer, ++nextId, Map.copyOf(actions), page);
        view.offer(new HtmlTransfer(html), data);
        views.put(layer, view);
        return view;
    }

    void receive(byte[] bytes) {
        checkThread();
        // An unsolicited READY cannot override a server or administrator switch.
        if (!offered) return;
        long now = System.nanoTime();
        if (now - window >= 1_000_000_000L) { window = now; received = 0; }
        // Even when the action budget is exhausted, the client must be able to disconnect.
        if (++received > 32 && !Arrays.equals(bytes, DISABLE)) return;
        Frame frame;
        try { frame = Frame.decode(bytes); }
        catch (IllegalArgumentException malformed) { return; }
        if (frame.type() == Type.READY) { ready = true; return; }
        if (frame.type() == Type.DISABLE) { disconnect(); return; }
        if (ready && frame.type() == Type.HTML_CAPABLE) { htmlCapable = true; if (modules != null) modules.allowHtml(); return; }
        if (ready && modules != null && (frame.type() == Type.MODULES || frame.type() == Type.EVENT)) {
            modules.receive(frame);
            return;
        }
        if (!ready) return;
        if (frame.type() == Type.HTML_GET || frame.type() == Type.HTML_READY || frame.type() == Type.HTML_FAILED) {
            for (View view : views.values()) {
                if (view instanceof HtmlView html && html.transfer == frame.session() && view.owner.isEnabled()) {
                    html.receive(frame);
                    return;
                }
            }
            return;
        }
        if (frame.type() != Type.CLOSE && frame.type() != Type.ACTION) return;
        for (View view : views.values()) {
            if (view.id != frame.session()) continue;
            if (frame.type() == Type.CLOSE) {
                views.remove(view.layer);
            } else if (view.visible()) {
                Action action = view.actions.get(frame.key());
                if (action != null && view.owner.isEnabled()) action.handle(view, frame.data());
            }
            return;
        }
    }

    void closeOwnedBy(Plugin owner) {
        for (View view : List.copyOf(views.values())) if (view.owner == owner) view.close();
    }

    void expireHtml() {
        for (View view : views.values()) {
            if (view instanceof HtmlView html && html.pending != null && System.nanoTime() - html.started > 20_000_000_000L)
                html.failed();
        }
    }

    void disconnect() { ready = htmlCapable = false; views.clear(); if (modules != null) modules.disconnect(); }

    private void checkThread() {
        if (Thread.currentThread() != serverThread) throw new IllegalStateException("Use the Bukkit main thread");
    }

    private class View implements Session {
        final Plugin owner;
        final Layer layer;
        final long id;
        final Map<String, Action> actions;

        View(Plugin owner, Layer layer, long id, Map<String, Action> actions) {
            this.owner = owner;
            this.layer = Objects.requireNonNull(layer);
            this.id = id;
            this.actions = actions;
        }

        boolean visible() { return true; }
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

    /** Never show a partially transferred page. Keep data current across the cache round trip. */
    private final class HtmlView extends View {
        final String page;
        HtmlTransfer pending;
        String shown;
        JsonObject latest;
        boolean sent;
        long transfer, started;

        HtmlView(Plugin owner, Layer layer, long id, Map<String, Action> actions, String page) {
            super(owner, layer, id, actions);
            this.page = page;
        }

        @Override boolean visible() { return shown != null; }

        void offer(HtmlTransfer source, JsonObject data) {
            var type = layer == Layer.HUD ? Type.HTML_HUD : Type.HTML_SCREEN;
            long next = ++nextId;
            byte[] offer = source.offer(type, id, page, next).encode();
            // Validate the final frame before superseding any usable session or transfer.
            new Frame(Type.HTML_SHOW, next, source.hash(), data).encode();
            transfer = next;
            latest = data.deepCopy();
            pending = source;
            sent = false;
            started = System.nanoTime();
            send.accept(offer);
        }

        @Override public boolean updateHtml(String html) {
            if (!active() || !owner.isEnabled()) return false;
            HtmlTransfer source = new HtmlTransfer(html);
            if (!source.hash().equals(pending == null ? shown : pending.hash())) offer(source, latest);
            return true;
        }

        @Override public boolean update(JsonObject data) {
            if (!active() || !owner.isEnabled()) return false;
            new Frame(Type.HTML_SHOW, transfer, pending == null ? shown : pending.hash(), data).encode();
            latest = data.deepCopy();
            return !visible() || super.update(data);
        }

        void receive(Frame frame) {
            if (pending == null || !pending.hash().equals(frame.key())) return;
            switch (frame.type()) {
                case HTML_GET -> {
                    if (sent) return;
                    sent = true;
                    pending.publish(transfer, send);
                }
                case HTML_READY -> {
                    send.accept(new Frame(Type.HTML_SHOW, transfer, pending.hash(), latest).encode());
                    shown = pending.hash();
                    pending = null;
                }
                case HTML_FAILED -> failed();
                default -> { }
            }
        }

        void failed() {
            pending = null;
            if (!visible()) close();
        }
    }
}
