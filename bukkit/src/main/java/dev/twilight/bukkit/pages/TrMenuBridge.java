package dev.twilight.bukkit.pages;

import com.google.gson.JsonObject;
import dev.twilight.bukkit.api.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import java.util.*;

/** Watch only the player's live TrMenu chest. Resolve a press again before permitting a native click. */
final class TrMenuBridge {
    private final Plugin owner;
    private final TwilightUi ui;
    private final TwilightModules modules;
    private final Map<UUID, Watch> watches = new HashMap<>();
    private Catalog catalog;
    private TrMenuAccess access;
    private TwilightModules.Endpoint endpoint;
    private long revision;

    TrMenuBridge(Plugin owner, TwilightUi ui, TwilightModules modules) {
        this.owner = owner; this.ui = ui; this.modules = modules;
    }
    void reload(Catalog catalog) {
        disable();
        this.catalog = catalog;
        if (catalog.skins().isEmpty()) return;
        Plugin trMenu = owner.getServer().getPluginManager().getPlugin("TrMenu");
        if (trMenu == null || !trMenu.isEnabled()) return;
        try {
            access = new TrMenuAccess(trMenu.getClass().getClassLoader());
            endpoint = modules.register(owner, "twilight.trmenu", 1, Map.of("watch", this::watch, "press", this::press,
                    "leave", (player, ignored) -> remove(player)), p -> {}, this::remove);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) { failed(ex); }
    }
    private void remove(Player player) { watches.remove(player.getUniqueId()); }
    void disable() {
        if (endpoint != null) endpoint.close();
        endpoint = null; access = null; watches.clear();
    }
    private void failed(Throwable ex) {
        owner.getLogger().warning("TrMenu bridge unavailable; leaving the original menus intact: " + ex);
        disable();
    }
    private void watch(Player player, JsonObject args) {
        remove(player);
        if (!ui.supportsHtml(player) || !positive(args, "window") || !positive(args, "rows")) return;
        int rows = args.get("rows").getAsInt();
        if (rows > 6) return;
        var view = new Watch(player, args.get("window").getAsLong(), rows);
        if (view.refresh()) watches.put(player.getUniqueId(), view);
    }
    private static boolean positive(JsonObject obj, String key) {
        var n = obj.get(key);
        return n != null && n.isJsonPrimitive() && n.getAsJsonPrimitive().isNumber() && n.getAsString().matches("[1-9][0-9]{0,8}");
    }
    private void press(Player player, JsonObject args) {
        Watch view = watches.get(player.getUniqueId());
        if (view == null || !positive(args, "window") || args.get("window").getAsLong() != view.window
                || !positive(args, "nonce") || !positive(args, "revision") || args.get("revision").getAsLong() != view.version
                || !args.has("key") || !args.get("key").isJsonPrimitive()) return;
        String key = args.get("key").getAsString();
        long expected = view.version;
        if (!view.refresh()) { remove(player); return; }
        if (view.version != expected || !view.last.skin().targets().containsKey(key)) return;
        var reply = view.envelope();
        reply.addProperty("key", key);
        reply.addProperty("nonce", args.get("nonce").getAsInt());
        endpoint.publish(player, "allow", reply);
    }
    void tick() {
        if (watches.isEmpty()) return;
        for (var watch : List.copyOf(watches.values())) {
            if (endpoint == null) break;
            if (!watch.refresh()) remove(watch.player);
        }
    }
    private final class Watch {
        final Player player;
        final long window;
        final int rows;
        long version;
        final long deadline = System.nanoTime() + 2_000_000_000L;
        TrMenuAccess.Snapshot last;
        Watch(Player player, long window, int rows) { this.player = player; this.window = window; this.rows = rows; }
        JsonObject envelope() {
            var out = new JsonObject();
            out.addProperty("window", window); out.addProperty("revision", version);
            return out;
        }
        boolean refresh() {
            if (!player.isOnline() || !endpoint.ready(player)) return false;
            try {
                var next = ui.supportsHtml(player) ? access.read(player, rows, catalog) : null;
                // TrMenu may populate icons a few ticks after opening the chest. Do not take input while waiting.
                if (last == null && next == null) return System.nanoTime() < deadline;
                if (next == null || last != null && last.window() != next.window()) {
                    endpoint.publish(player, "hide", envelope());
                    return false;
                }
                if (last != null && last.data().equals(next.data()) && last.skin() == next.skin()) return true;
                revision = revision % 999999999 + 1;
                version = revision;
                var out = envelope();
                if (last == null || last.skin() != next.skin()) out.addProperty("html", next.skin().html());
                out.add("trmenu", next.data());
                if (!endpoint.publish(player, "show", out)) { endpoint.publish(player, "hide", envelope()); return false; }
                last = next;
                return true;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) { failed(ex); return false; }
        }
    }
}
