package dev.twilight.example;

import com.google.gson.JsonObject;
import net.luckperms.api.LuckPerms;
import org.bukkit.entity.Player;

/** Kept separate so the example also loads on servers without the optional dependency. */
final class LuckPermsBridge {
    static void enrich(Player player, JsonObject data) {
        var api = player.getServer().getServicesManager().load(LuckPerms.class);
        if (api == null) return;
        var user = api.getUserManager().getUser(player.getUniqueId());
        if (user == null) return;
        data.addProperty("provider", "LuckPerms");
        data.addProperty("groupName", user.getPrimaryGroup());
    }
}
