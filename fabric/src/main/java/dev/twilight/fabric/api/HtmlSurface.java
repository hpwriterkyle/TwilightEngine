package dev.twilight.fabric.api;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.twilight.fabric.ModuleClient;
import dev.twilight.protocol.Frame;
import dev.vellum.engine.dom.Document;
import dev.vellum.engine.style.Visibility;
import dev.vellum.mod.VellumConfig;
import dev.vellum.mod.client.DocumentDriver;
import dev.vellum.mod.client.input.MouseButtonEvent;
import dev.vellum.mod.client.render.McCanvas;
import net.minecraft.client.gui.GuiGraphics;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** A reusable client-thread HTML layer, independent of remote screen/HUD sessions. */
public final class HtmlSurface implements AutoCloseable {
    private final String page, marker;
    private final Map<String, Consumer<JsonObject>> actions;
    private final Supplier<String> remote;
    private String loaded;
    private DocumentDriver driver;
    private JsonObject last;
    private int width, height;
    private boolean ready, disabled, dispatching;
    private Runnable pending;
    private McCanvas.SlotSink sink;
    private final DocumentDriver.Owner owner = new DocumentDriver.Owner() {
        public void closeDocument() { disabled = true; }
        public McCanvas.SlotSink slots() { return sink; }
    };

    public HtmlSurface(String page, String marker) { this(page, marker, Map.of()); }

    /** Only explicitly registered actions from a forwarded primary-button release are delivered. */
    public HtmlSurface(String page, String marker, Map<String, Consumer<JsonObject>> actions) {
        this(page, marker, actions, null);
    }

    /** Server-owned surface bound to the active module and its current validated bundle. */
    public static HtmlSurface server(String module, String key) {
        return new HtmlSurface("", key, Map.of(), () -> ModuleClient.template(module, key));
    }
    public static HtmlSurface inline(String source, String marker) {
        return new HtmlSurface("", marker, Map.of(), () -> source);
    }
    private HtmlSurface(String page, String marker, Map<String, Consumer<JsonObject>> actions, Supplier<String> remote) {
        this.remote = remote;
        this.page = Objects.requireNonNull(page);
        this.marker = Objects.requireNonNull(marker);
        this.actions = Map.copyOf(actions);
        if (!actions.keySet().stream().allMatch(Frame::validName)) throw new IllegalArgumentException("Invalid action");
    }

    public boolean ready() { return ready; }

    public boolean renderHud(GuiGraphics graphics, JsonObject data) {
        return render(graphics, graphics.guiWidth(), graphics.guiHeight(), -1, -1, data, null);
    }

    /** Render at the current pose origin. Dimensions and mouse coordinates are in the same logical units. */
    public boolean render(GuiGraphics graphics, int w, int h, int mx, int my, JsonObject data, SlotLayout slots) {
        ready = false;
        if (remote != null) {
            String source = remote.get();
            if (!ModuleClient.htmlAllowed() || source == null || source.length() > VellumConfig.CLIENT_MAX_INLINE_HTML.get()
                    || VellumConfig.CLIENT_SERVER_PAGES.get() == VellumConfig.ServerPages.BLOCK) {
                close(); return false;
            }
            if (!source.equals(loaded)) { close(); loaded = source; }
        }
        if (slots != null) slots.begin(w, h);
        if (disabled || w <= 0 || h <= 0) return false;
        try {
            if (driver == null) {
                driver = new DocumentDriver(owner, page, null, -1).onMessage("action", this::receive);
                if (remote != null) driver.remoteHtml(loaded);
            }
            if (!data.equals(last)) {
                last = data.deepCopy();
                driver.push(last);
            }
            if (width != w || height != h) {
                width = w; height = h;
                driver.resize(w, h);
            }
            if (driver.document() == null) return false; // F3+T can restore a missing asset
            sink = slots == null ? null : new McCanvas.SlotSink() {
                public boolean localCoordinates() { return true; }
                public void place(int index, int x, int y) { slots.place(index, x, y); }
            };
            driver.extract(graphics, mx, my);
            if (disabled || !page.equals(driver.url())) {
                disable();
                return false;
            }
            return ready = visible(driver.document(), marker) && (slots == null || slots.finish());
        } catch (RuntimeException error) {
            LoggerFactory.getLogger("TwilightEngine").warn("Falling back from {}", page, error);
            disable();
            return false;
        } finally { sink = null; }
    }

    private static boolean visible(Document doc, String id) {
        if (doc == null || doc.error() != null) return false;
        var marker = doc.getElementById(id);
        if (marker == null || marker.visibleRect() == null || marker.computedStyle().visibility != Visibility.VISIBLE) return false;
        float alpha = 1;
        for (var e = marker; e != null; e = e.parentElement()) alpha *= e.computedStyle().opacity;
        return alpha >= 0.5f;
    }

    /** Nearest declarative control at a local point, for host gestures such as right click and drag/drop.
     * Both strings are untrusted resource data. Match actions against the host's own allowlist. */
    public record Hit(String action, String id) {
        public static final Hit NONE = new Hit("", "");
        public int index() {
            try { return Integer.parseInt(id); }
            catch (NumberFormatException ignored) { return -1; }
        }
    }

    public Hit hit(double x, double y) {
        if (!ready || x < 0 || y < 0 || x >= width || y >= height || driver.document() == null) return Hit.NONE;
        var result = driver.document().hitTest((float)x, (float)y);
        if (result == null || result.scrollbar() != null) return Hit.NONE;
        for (var element = result.element(); element != null; element = element.parentElement()) {
            String action = element.getAttribute("data-action");
            if (action != null) return new Hit(action, Objects.toString(element.getAttribute("data-id"), ""));
        }
        return Hit.NONE;
    }

    /** Reset a persistent scroll region when its selection or tab changes. */
    public void scrollTo(String id, float top) {
        if (!ready || driver.document() == null) return;
        var element = driver.document().getElementById(id);
        if (element != null) element.scrollTo(0, top);
    }

    private void receive(JsonElement value) {
        if (!dispatching || pending != null || !page.equals(driver.url())) return;
        Frame action;
        try { action = Frame.action(1, value); }
        catch (IllegalArgumentException invalid) { return; }
        var handler = actions.get(action.key());
        if (handler != null) pending = () -> handler.accept(action.data());
    }

    public boolean mouseClicked(double x, double y, int button) {
        return ready && button == 0 && driver.mouseClicked(MouseButtonEvent.now(x, y, button));
    }

    public boolean mouseReleased(double x, double y, int button) {
        if (!ready || button != 0) return false;
        boolean handled;
        Runnable run;
        dispatching = true;
        try {
            handled = driver.mouseReleased(MouseButtonEvent.now(x, y, button));
            run = pending;
        } finally { dispatching = false; pending = null; }
        // May close the screen. Never dispose the document while its JS input handler is on the stack.
        if (run != null) run.run();
        return handled || run != null;
    }

    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        return ready && driver.mouseScrolled(x, y, horizontal, vertical);
    }

    private void disable() { var source = loaded; close(); loaded = source; disabled = true; }

    /** Dispose on screen removal or module reset. A later render creates a fresh document. */
    @Override public void close() {
        ready = dispatching = disabled = false;
        pending = null;
        width = height = 0;
        last = null; loaded = null;
        var old = driver;
        driver = null;
        if (old != null) old.close();
    }
}
