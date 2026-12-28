package cn.kr.skill.service;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.data.*;
import cn.kr.skill.model.*;
import cn.kr.skill.config.SkillRegistry;
import io.lumine.mythic.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class WeaponsPassiveTest {
    @Test void swordWaveUsesHalfSecondCooldownAndRequiresEquippedSlot() {
        assertEquals(PassiveTrigger.WEAPONS, PassiveTrigger.parse("Weapons").orElseThrow());
        var plugin=mock(KrSkillPlugin.class); var player=mock(Player.class); when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
        var store=mock(PlayerDataStore.class); when(plugin.data()).thenReturn(store); var data=new PlayerSkillData(); when(store.get(player.getUniqueId())).thenReturn(data);
        data.learnedSkills().add("wave"); data.inscription(0,"wave");
        var registry=mock(SkillRegistry.class); when(plugin.skills()).thenReturn(registry); var skill=mock(SkillDefinition.class);
        when(registry.get("wave")).thenReturn(Optional.of(skill)); when(skill.mode()).thenReturn(SkillMode.PASSIVE);
        when(skill.id()).thenReturn("wave"); when(skill.passiveTrigger()).thenReturn(PassiveTrigger.WEAPONS); when(skill.passiveChance()).thenReturn(1.0);
        when(skill.passiveIntervalSeconds()).thenReturn(0.5); when(skill.mythicSkill()).thenReturn("SwordWave");
        var now=new AtomicLong(10000); var service=new PassiveSkillService(plugin,now::get);
        var mythic=mock(MythicBukkit.class); var helper=mock(BukkitAPIHelper.class); when(mythic.getAPIHelper()).thenReturn(helper);
        try (var scan=mockStatic(EquipmentSkillScanner.class); var mm=mockStatic(MythicBukkit.class)) {
            scan.when(()->EquipmentSkillScanner.scanMatches(plugin,player)).thenReturn(List.of()); mm.when(MythicBukkit::inst).thenReturn(mythic);
            service.onWeaponAttack(player);
            // Equipping another source of the same passive must not bypass its cooldown.
            scan.when(()->EquipmentSkillScanner.scanMatches(plugin,player)).thenReturn(List.of(new SkillMatch("wave",SkillMode.PASSIVE,"HAND")));
            now.addAndGet(499); service.onWeaponAttack(player);
            verify(helper,times(1)).castSkill(player,"SwordWave",null,1.0F);
            now.incrementAndGet(); service.onWeaponAttack(player); verify(helper,times(2)).castSkill(player,"SwordWave",null,1.0F);
            data.inscription(0,null); now.addAndGet(500); service.onWeaponAttack(player); verifyNoMoreInteractions(helper);
        }
    }
}
