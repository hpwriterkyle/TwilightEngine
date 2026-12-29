package dev.twilight.example;

import dev.twilight.bukkit.api.TwilightUi;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.Objects;

/** Example consumer. The engine never depends on this plugin or on LuckPerms. */
public final class ProfilePlugin extends JavaPlugin {
    private TwilightUi ui;

    @Override public void onEnable() {
        ui = Objects.requireNonNull(getServer().getServicesManager().load(TwilightUi.class));
        Objects.requireNonNull(getCommand("tprofile")).setExecutor((sender, command, label, args) -> {
            if (!(sender instanceof Player player)) { sender.sendMessage("请在游戏中执行。"); return true; }
            if (!ui.ready(player)) {
                player.sendMessage("请安装 Twilight 客户端，并输入 /twui on 允许本次连接后重试。");
                return true;
            }
            var profile = new ProfilePage(this, ui);
            if (args.length == 1 && args[0].equalsIgnoreCase("html")) {
                if (ui.supportsHtml(player)) profile.openHtml(player);
                else player.sendMessage("当前客户端未开启服务器 HTML 同步，请检查版本和 Vellum 设置。");
            } else profile.open(player);
            return true;
        });
    }
}
