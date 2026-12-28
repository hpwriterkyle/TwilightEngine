package cn.kr.skill.listener;

import cn.kr.skill.KrSkillPlugin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/** Synchronizes configuration-owned skills as soon as a player joins. */
public final class PlayerDataListener implements Listener {
    private final KrSkillPlugin plugin;

    public PlayerDataListener(KrSkillPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        plugin.data().syncDefaults(event.getPlayer().getUniqueId());
    }
}
