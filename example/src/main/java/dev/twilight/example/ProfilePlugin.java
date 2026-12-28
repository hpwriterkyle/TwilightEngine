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
            new ProfilePage(this, ui).open(player);
            return true;
        });
    }
}
