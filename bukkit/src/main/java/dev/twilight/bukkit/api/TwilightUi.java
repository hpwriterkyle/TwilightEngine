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
        void close();
    }

    boolean ready(Player player);

    /** Each player can have one screen and one HUD; opening a layer replaces only that layer. */
    Session open(Plugin owner, Player player, Layer layer, String page, JsonObject data, Map<String, Action> actions);
}
