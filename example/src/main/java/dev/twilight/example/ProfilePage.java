package dev.twilight.example;

import com.google.gson.JsonObject;
import dev.twilight.bukkit.api.TwilightUi;
import dev.twilight.bukkit.api.TwilightUi.Layer;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import java.util.Map;

public record ProfilePage(Plugin owner, TwilightUi ui) {
    public void open(Player player) {
        ui.open(owner, player, Layer.SCREEN, "twilight:profile", snapshot(player, "已载入当前档案"), Map.of(
            "refresh", (session, args) -> refresh(player, session),
            "pin", (session, args) -> {
                if (!player.hasPermission("twilight.profile.open")) { session.close(); return; }
                if (!player.hasPermission("twilight.profile.pin")) {
                    session.update(snapshot(player, "没有固定档案的权限"));
                    return;
                }
                ui.open(owner, player, Layer.HUD, "twilight:travel", snapshot(player, "已固定"), Map.of(
                    "refresh", (hud, ignored) -> refresh(player, hud),
                    "dismiss", (hud, ignored) -> hud.close()
                ));
                session.close();
            }
        ));
    }

    private void refresh(Player player, TwilightUi.Session session) {
        if (!player.hasPermission("twilight.profile.open")) { session.close(); return; }
        session.update(snapshot(player, "已从服务器刷新"));
    }

    private JsonObject snapshot(Player player, String feedback) {
        var data = new JsonObject();
        data.addProperty("playerName", player.getName());
        data.addProperty("worldName", player.getWorld().getName());
        data.addProperty("level", player.getLevel());
        data.addProperty("meters", player.getStatistic(Statistic.WALK_ONE_CM) / 100);
        data.addProperty("minutes", player.getStatistic(Statistic.PLAY_ONE_MINUTE) / 1200);
        data.addProperty("feedback", feedback);
        data.addProperty("groupName", "普通玩家");
        data.addProperty("provider", "Bukkit");
        if (owner.getServer().getPluginManager().isPluginEnabled("LuckPerms")) {
            LuckPermsBridge.enrich(player, data);
        }
        return data;
    }
}
