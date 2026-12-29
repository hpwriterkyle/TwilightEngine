package dev.twilight.bukkit.api;

import java.util.function.BiConsumer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/** Main-thread service. The HTML attribute is tw-action="lowercasepluginname:key". */
public interface TwilightPages {
    boolean open(Player player, String id);
    /** The handler receives no client-supplied command or price. Validate game rules before mutations. */
    void register(Plugin owner, String key, BiConsumer<Player, TwilightUi.Session> handler);
}
