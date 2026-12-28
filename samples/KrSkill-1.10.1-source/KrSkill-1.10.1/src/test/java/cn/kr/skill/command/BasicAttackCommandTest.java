package cn.kr.skill.command;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.weapon.BasicAttackService;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class BasicAttackCommandTest {
    @Test void nonAdminsCannotGrantOrRevokeAttacks() {
        var plugin=mock(KrSkillPlugin.class);var service=mock(BasicAttackService.class);when(plugin.basicAttacks()).thenReturn(service);when(plugin.prefixed("no-permission")).thenReturn("denied");var sender=mock(CommandSender.class);var command=new KrSkillCommand(plugin);
        for(String action:List.of("give","remove"))command.onCommand(sender,null,"ks",new String[]{"attack",action,"target","slash"});
        verifyNoInteractions(service);verify(sender,times(2)).sendMessage("denied");
    }
    @Test void adminGrantAndRevokeUseExplicitOnlineTargetAndInvalidRequestsDoNothing() {
        var plugin=mock(KrSkillPlugin.class);var service=mock(BasicAttackService.class);when(plugin.basicAttacks()).thenReturn(service);var sender=mock(CommandSender.class);when(sender.hasPermission("krskill.admin")).thenReturn(true);var target=mock(Player.class);when(target.getName()).thenReturn("target");when(service.grant(target,"slash")).thenReturn("granted");when(service.revoke(target,"slash")).thenReturn("revoked");var command=new KrSkillCommand(plugin);
        try(var bukkit=mockStatic(Bukkit.class)) {
            bukkit.when(()->Bukkit.getPlayerExact("target")).thenReturn(target);
            command.onCommand(sender,null,"ks",new String[]{"attack","give","target","slash"});verify(service).grant(target,"slash");verify(target).sendMessage("§egranted");
            command.onCommand(sender,null,"ks",new String[]{"attack","remove","target","slash"});verify(service).revoke(target,"slash");
            command.onCommand(sender,null,"ks",new String[]{"attack","give","offline","slash"});command.onCommand(sender,null,"ks",new String[]{"attack","give","target"});verifyNoMoreInteractions(service);
        }
    }
    @Test void playerCanOpenTheirOwnScreenAndGrantCompletionRequiresAdmin() {
        var plugin=mock(KrSkillPlugin.class);var service=mock(BasicAttackService.class);when(plugin.basicAttacks()).thenReturn(service);var player=mock(Player.class);when(player.hasPermission("krskill.use")).thenReturn(true);var command=new KrSkillCommand(plugin);
        command.onCommand(player,null,"ks",new String[]{"attack"});verify(service).open(player);
        assertEquals(List.of("open"),command.onTabComplete(player,null,"ks",new String[]{"attack",""}));
        assertTrue(command.onTabComplete(player,null,"ks",new String[]{"attack","give","target",""}).isEmpty());
    }
}
