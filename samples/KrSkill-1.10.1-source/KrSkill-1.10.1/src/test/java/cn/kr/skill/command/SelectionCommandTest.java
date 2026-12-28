package cn.kr.skill.command;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.config.SkillRegistry;
import cn.kr.skill.data.*;
import cn.kr.skill.model.*;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SelectionCommandTest {
    @Test void standaloneCareerCommandRequiresPermissionAndFallsBackToSelection() {
        var plugin=mock(KrSkillPlugin.class);var jobs=mock(cn.kr.skill.job.JobService.class);
        var ui=mock(cn.kr.skill.job.JobUiService.class);when(plugin.jobs()).thenReturn(jobs);when(plugin.jobUi()).thenReturn(ui);
        var player=mock(Player.class);var command=new KrSkillCommand(plugin);
        command.onCommand(player,null,"ks",new String[]{"choosejob"});verifyNoInteractions(jobs,ui);
        when(player.hasPermission("krskill.use")).thenReturn(true);when(ui.openJobs(player)).thenReturn(true);
        command.onCommand(player,null,"ks",new String[]{"choosejob"});verify(ui).openJobs(player);verifyNoInteractions(jobs);
        when(ui.openJobs(player)).thenReturn(false);command.onCommand(player,null,"ks",new String[]{"choosejob"});verify(jobs).openSelection(player);
        assertTrue(command.onTabComplete(player,null,"ks",new String[]{"choose"}).contains("choosejob"));
    }
    @Test void mainCommandsRespectOwnershipTypeAndAdminPermission() {
        var plugin=mock(KrSkillPlugin.class);
        var store=mock(PlayerDataStore.class); when(plugin.data()).thenReturn(store);
        var registry=mock(SkillRegistry.class); when(plugin.skills()).thenReturn(registry);
        var target=mock(Player.class); var id=UUID.randomUUID(); when(target.getUniqueId()).thenReturn(id);
        when(target.getPersistentDataContainer()).thenReturn(mock(org.bukkit.persistence.PersistentDataContainer.class));
        var data=new PlayerSkillData(); when(store.get(id)).thenReturn(data);
        var sender=mock(CommandSender.class); when(sender.hasPermission("krskill.admin")).thenReturn(true);
        when(plugin.color(anyString())).thenAnswer(a->a.getArgument(0));
        var skill=mock(SkillDefinition.class);
        when(skill.id()).thenReturn("main"); when(skill.display()).thenReturn("主天赋");
        when(skill.mode()).thenReturn(SkillMode.PASSIVE); when(skill.passiveCategory()).thenReturn(PassiveCategory.MAIN);
        when(registry.get("main")).thenReturn(Optional.of(skill));
        var command=new KrSkillCommand(plugin);
        try(var bukkit=mockStatic(Bukkit.class)) {
            bukkit.when(()->Bukkit.getPlayerExact("Steve")).thenReturn(target);
            command.onCommand(sender,null,"ks",new String[]{"setmain","Steve","main"});
            assertNull(data.mainPassive()); verify(store,never()).save(id);
            when(skill.defaultConfigured()).thenReturn(true); when(skill.defaultOwned()).thenReturn(true);
            command.onCommand(sender,null,"ks",new String[]{"set","Steve","main","main"});
            assertEquals("main",data.mainPassive()); assertTrue(data.learnedSkills().contains("main"));
            verify(store).save(id);
            data.mainPassive("old"); when(skill.defaultOwned()).thenReturn(false);
            command.onCommand(sender,null,"ks",new String[]{"setmain","Steve","main"});
            assertEquals("main",data.mainPassive()); // explicitly learned, even if not a default
            data.mainPassive("old"); when(skill.passiveCategory()).thenReturn(PassiveCategory.ASSOCIATE);
            command.onCommand(sender,null,"ks",new String[]{"setmain","Steve","main"});
            assertEquals("old",data.mainPassive());
            when(sender.hasPermission("krskill.admin")).thenReturn(false);
            when(skill.passiveCategory()).thenReturn(PassiveCategory.MAIN);
            command.onCommand(sender,null,"ks",new String[]{"setmain","Steve","main"});
            assertEquals("old",data.mainPassive());
        }
    }
}
