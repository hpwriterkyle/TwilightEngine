package dev.twilight.bukkit.api;

import com.google.gson.JsonObject;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import java.util.Map;

/** Load through Bukkit ServicesManager. All calls and callbacks run on the server main thread. */
public interface TwilightUi {
    enum Layer { SCREEN, HUD }

    @FunctionalInterface
    interface Action {
        /** Arguments are supplied by an untrusted client. Check permissions and business rules here. */
        void handle(Session session, JsonObject arguments);
    }

    interface Session {
        boolean active();
        /** Replace the entire page data. Returns false for a closed or superseded session. */
        boolean update(JsonObject data);
        /** Stage a replacement template without closing the current document. Only for openHtml sessions.
         * A true result means accepted for synchronization, not that the client has rendered it yet. */
        default boolean updateHtml(String html) { return false; }
        void close();
    }

    boolean ready(Player player);

    /** The player has opted in and their client supports cached server templates. */
    default boolean supportsHtml(Player player) { return false; }

    /** Each player can have one screen and one HUD; opening a layer replaces only that layer. */
    Session open(Plugin owner, Player player, Layer layer, String page, JsonObject data, Map<String, Action> actions);

    /** Send a standalone Vellum HTML template, cached under the namespaced page ID (not a file path).
     * Use trusted source only. Keep per-player or sensitive values in data, not in the cached template. */
    Session openHtml(Plugin owner, Player player, Layer layer, String page, String html, JsonObject data, Map<String, Action> actions);
}
