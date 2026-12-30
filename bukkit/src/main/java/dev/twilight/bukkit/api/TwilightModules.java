package dev.twilight.bukkit.api;

import com.google.gson.JsonObject;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/** Main-thread service for installed client extensions, independent of HTML view slots. */
public interface TwilightModules {
    Endpoint register(Plugin owner, String name, int version, Map<String, BiConsumer<Player, JsonObject>> actions,
                      Consumer<Player> onReady, Consumer<Player> onReset);

    /** Extract ui/<name>.html from the owning server JAR once; activate after the client accepts the bundle. */
    Endpoint registerHtml(Plugin owner, String name, int version, Map<String, BiConsumer<Player, JsonObject>> actions,
                          Consumer<Player> onReady, Consumer<Player> onReset, Set<String> templates);

    interface Endpoint extends AutoCloseable {
        /** Active connection and matching version, not a permission check. */
        boolean ready(Player player);
        /** Returns false for unavailable peers or snapshots exceeding 4 MiB. */
        boolean publish(Player player, String topic, JsonObject snapshot);
        @Override void close();
    }
}
