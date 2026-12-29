package dev.twilight.example;

import com.google.gson.JsonObject;
import dev.twilight.bukkit.api.TwilightUi;
import dev.twilight.bukkit.api.TwilightUi.Layer;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import java.util.Map;

public record ProfilePage(Plugin owner, TwilightUi ui) {
    // Server-only templates. No player input is ever interpolated into cached source.
    private static final String SUMMARY = """
            <main style="margin: 30px auto; width: 200px; padding: 12px; background: #11192a; color: white">
              <div>远行档案 · {{ playerName }} · Lv. {{ level }}</div>
              <button id="details" @click="vellum.send('action',{name:'details'})">查看详情</button>
              <button @click="vellum.close()">关闭</button>
            </main>
            """;
    private static final String DETAILS = """
            <main style="margin: 30px auto; width: 200px; padding: 12px; background: #163834; color: white">
              <div>{{ playerName }} · {{ worldName }} · Lv. {{ level }}</div>
              <div>已步行 {{ meters }} 米，在线 {{ minutes }} 分钟</div>
              <button id="refresh" @click="vellum.send('action',{name:'refresh'})">刷新</button>
              <button id="back" @click="vellum.send('action',{name:'back'})">返回</button>
              <button @click="vellum.close()">关闭</button>
            </main>
            """;

    public void openHtml(Player player) {
        ui.openHtml(owner, player, Layer.SCREEN, "twilight:remote_profile", SUMMARY, snapshot(player, ""), Map.of(
            "refresh", (session, args) -> refresh(player, session),
            "details", (session, args) -> changeTemplate(player, session, DETAILS),
            "back", (session, args) -> changeTemplate(player, session, SUMMARY)
        ));
    }

    private void changeTemplate(Player player, TwilightUi.Session session, String html) {
        if (!player.hasPermission("twilight.profile.open")) { session.close(); return; }
        session.updateHtml(html);
    }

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
