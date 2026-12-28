package cn.kr.skill.command;

import cn.kr.skill.KrSkillPlugin;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class SvNowCommand implements CommandExecutor {
    private final KrSkillPlugin plugin;

    public SvNowCommand(KrSkillPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.prefixed("player-only"));
            return true;
        }
        if (plugin.deathSpectator() == null || !plugin.deathSpectator().forceSurvival(player)) {
            player.sendMessage(plugin.prefixed("death-spectator-not-active"));
            return true;
        }
        player.sendMessage(plugin.prefixed("death-spectator-manual"));
        return true;
    }
}
