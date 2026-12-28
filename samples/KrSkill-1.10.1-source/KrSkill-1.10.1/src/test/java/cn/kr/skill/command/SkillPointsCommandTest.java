package cn.kr.skill.command;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.data.*;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SkillPointsCommandTest {
    @Test void givesSetsAndQueriesPointsWithPermissionAndOverflowChecks() {
        var plugin=mock(KrSkillPlugin.class); var store=mock(PlayerDataStore.class); when(plugin.data()).thenReturn(store);
        var target=mock(Player.class); var id=UUID.randomUUID(); when(target.getUniqueId()).thenReturn(id);
        when(target.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
        var data=new PlayerSkillData(); when(store.get(id)).thenReturn(data);
        var sender=mock(CommandSender.class); when(sender.hasPermission("krskill.admin")).thenReturn(true);
        var command=new KrSkillCommand(plugin);
        try(var bukkit=mockStatic(Bukkit.class)) {
            bukkit.when(()->Bukkit.getPlayerExact("Steve")).thenReturn(target);
            command.onCommand(sender,null,"ks",new String[]{"points","give","Steve","5"}); assertEquals(5,data.skillPoints());
            command.onCommand(sender,null,"ks",new String[]{"points","set","Steve","12"}); assertEquals(12,data.skillPoints());
            command.onCommand(sender,null,"ks",new String[]{"points","get","Steve"}); assertEquals(12,data.skillPoints());
            for(String bad:new String[]{"-1","0","1.2","NaN","2147483648"}) {
                command.onCommand(sender,null,"ks",new String[]{"points","give","Steve",bad}); assertEquals(12,data.skillPoints());
            }
            data.skillPoints(Integer.MAX_VALUE); command.onCommand(sender,null,"ks",new String[]{"points","give","Steve","1"}); assertEquals(Integer.MAX_VALUE,data.skillPoints());
            when(sender.hasPermission("krskill.admin")).thenReturn(false); command.onCommand(sender,null,"ks",new String[]{"points","set","Steve","0"}); assertEquals(Integer.MAX_VALUE,data.skillPoints());
            verify(store,times(2)).save(id);
        }
    }
}
