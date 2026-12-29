package dev.twilight.fabric;

import com.google.gson.JsonObject;
import dev.twilight.protocol.Frame;
import dev.twilight.protocol.Frame.Type;
import dev.twilight.protocol.HtmlTransfer;
import java.util.EnumMap;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.Consumer;
import static dev.twilight.protocol.Frame.Type.*;

/** Client-thread handshake. Disk I/O is serial; callbacks from cancelled sessions can never open a page. */
final class HtmlSync {
    record Page(Type layer, long session, String html, JsonObject data) {}
    private final EnumMap<Type, Pending> transfers = new EnumMap<>(Type.class);
    private final HtmlCache cache;
    private final int maxChars;
    private final Executor io, client;
    private final Consumer<Frame> send;
    private final Consumer<Page> show;

    HtmlSync(HtmlCache cache, int maxChars, Executor io, Executor client, Consumer<Frame> send, Consumer<Page> show) {
        this.cache = cache;
        this.maxChars = maxChars;
        this.io = io;
        this.client = client;
        this.send = send;
        this.show = show;
    }

    void offer(Type layer, Frame offer) {
        cancel(layer);
        Pending pending = new Pending(layer, offer);
        transfers.put(layer, pending);
        if (pending.size > 3 * maxChars) pending.fail();
        else pending.load(null);
    }

    void receive(Frame frame) {
        for (Pending p : transfers.values()) {
            if (frame.type() == CLOSE && p.id == frame.session()) { cancel(p.layer); return; }
            if (p.transfer != frame.session() || !p.hash.equals(frame.key())) continue;
            if (frame.type() == HTML_PART && p.reader != null) {
                try {
                    byte[] bytes = p.reader.append(frame, p.size);
                    if (bytes != null) { p.reader = null; p.load(bytes); }
                } catch (IllegalArgumentException malformed) { p.fail(); }
            } else if (frame.type() == HTML_SHOW && p.html != null) {
                cancel(p.layer);
                show.accept(new Page(p.layer, p.id, p.html, frame.data()));
            }
            return;
        }
    }

    void tick(long now) {
        if (transfers.isEmpty()) return;
        for (Pending p : List.copyOf(transfers.values())) if (now - p.started > 10_000_000_000L) p.fail();
    }

    void cancel(Type layer) {
        Pending old = transfers.remove(layer);
        if (old != null) old.cancelled = true;
    }

    private final class Pending {
        final long id, transfer, started = System.nanoTime();
        final Type layer;
        final String page, hash;
        final int size;
        volatile boolean cancelled;
        HtmlTransfer.Reader reader;
        String html;

        Pending(Type layer, Frame offer) {
            this.layer = layer;
            id = offer.session();
            transfer = offer.data().get("transfer").getAsLong();
            page = offer.key();
            hash = offer.data().get("hash").getAsString();
            size = offer.data().get("bytes").getAsInt();
        }

        void load(byte[] bytes) {
            try {
                CompletableFuture.supplyAsync(() -> {
                    if (cancelled) return null;
                    if (bytes == null) return cache.read(page, hash, size, maxChars);
                    String source = HtmlTransfer.verify(bytes, hash, size, maxChars);
                    try { cache.replace(page, bytes, () -> cancelled); }
                    catch (java.io.IOException e) { throw new CompletionException(e); }
                    return source;
                }, io).whenCompleteAsync((source, error) -> {
                    if (cancelled) return;
                    if (error != null) { fail(); return; }
                    html = source;
                    if (source == null) reader = new HtmlTransfer.Reader();
                    reply(source == null ? HTML_GET : HTML_READY);
                }, client);
            } catch (RejectedExecutionException busy) { fail(); }
        }

        void fail() {
            cancel(layer);
            reply(HTML_FAILED);
        }

        void reply(Type type) { send.accept(new Frame(type, transfer, hash, new JsonObject())); }
    }
}
