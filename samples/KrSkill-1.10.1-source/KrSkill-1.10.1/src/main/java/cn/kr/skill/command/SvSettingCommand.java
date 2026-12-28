package cn.kr.skill.command;

import cn.kr.skill.KrSkillPlugin;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class SvSettingCommand implements CommandExecutor {
    private final KrSkillPlugin plugin;

    public SvSettingCommand(KrSkillPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.prefixed("player-only"));
            return true;
        }
        if (!player.hasPermission("krskill.use")) {
            player.sendMessage(plugin.prefixed("no-permission"));
            return true;
        }
        plugin.gui().openDeathSpectatorSettings(player);
        return true;
    }
}
