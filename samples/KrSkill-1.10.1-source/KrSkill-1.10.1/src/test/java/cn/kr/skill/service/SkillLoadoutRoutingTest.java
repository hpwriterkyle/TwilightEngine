package cn.kr.skill.service;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.data.*;
import cn.kr.skill.job.JobService;
import cn.kr.skill.model.*;
import cn.kr.skill.weapon.WeaponService;
import cn.kr.skill.listener.SkillTriggerListener;
import org.bukkit.entity.Player;
import org.bukkit.event.player.*;
import org.bukkit.persistence.PersistentDataContainer;
import org.junit.jupiter.api.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SkillLoadoutRoutingTest {
    KrSkillPlugin plugin; Player player; PlayerSkillData data; SkillCastService caster; JobService jobs; WeaponService weapons;
    @BeforeEach void setup() {
        plugin=mock(KrSkillPlugin.class); player=mock(Player.class); when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
        var store=mock(PlayerDataStore.class); when(plugin.data()).thenReturn(store); data=new PlayerSkillData(); when(store.get(player.getUniqueId())).thenReturn(data);
        jobs=mock(JobService.class); when(plugin.jobs()).thenReturn(jobs); weapons=mock(WeaponService.class); when(plugin.weapons()).thenReturn(weapons);
        caster=spy(new SkillCastService(plugin)); when(plugin.caster()).thenReturn(caster);
    }
    @Test void assignedKeyboardSlotReservesInputEvenWhenSkillFails() {
        data.bind(SkillSource.LEARNED,SkillTrigger.Q,"learned");
        doReturn(false).when(caster).trySource(player,SkillSource.LEARNED,SkillTrigger.Q);
        assertTrue(caster.trigger(player,SkillTrigger.Q)); verify(caster).trySource(player,SkillSource.LEARNED,SkillTrigger.Q); verifyNoInteractions(weapons);
        data.bind(SkillSource.EQUIPMENT,SkillTrigger.Q,"weapon"); doReturn(false).when(caster).trySource(player,SkillSource.EQUIPMENT,SkillTrigger.Q);
        assertTrue(caster.trigger(player,SkillTrigger.Q)); verify(caster).trySource(player,SkillSource.EQUIPMENT,SkillTrigger.Q); verifyNoInteractions(weapons);
    }
    @Test void unassignedMouseCanUseBasicWeaponAttackAndRetiredTriggersNeverRun() {
        when(weapons.trigger(player,SkillTrigger.LEFT)).thenReturn(true); assertTrue(caster.trigger(player,SkillTrigger.LEFT));
        for(var trigger:List.of(SkillTrigger.SHIFT_LEFT,SkillTrigger.SHIFT_RIGHT,SkillTrigger.SWITCH_F)) assertFalse(caster.trigger(player,trigger));
        verify(weapons,times(1)).trigger(any(),any());
    }
    @Test void oneSlotReplacesAllSourcesAndSurvivesCodecRoundTrip() {
        data.jobBind(SkillTrigger.F,"job"); data.bind(SkillSource.LEARNED,SkillTrigger.F,"learned"); assertTrue(data.jobBinding(SkillTrigger.F).isEmpty());
        data.bind(SkillSource.EQUIPMENT,SkillTrigger.F,"weapon"); assertTrue(data.binding(SkillSource.LEARNED,SkillTrigger.F).isEmpty());
        data.jobBind(SkillTrigger.F,"new_job"); assertTrue(data.binding(SkillSource.EQUIPMENT,SkillTrigger.F).isEmpty());
        var yaml=new org.bukkit.configuration.file.YamlConfiguration(); PlayerSkillCodec.write(yaml,data); var copy=PlayerSkillCodec.read(yaml);
        assertEquals("new_job",copy.jobBinding(SkillTrigger.F).orElseThrow()); assertTrue(copy.binding(SkillSource.LEARNED,SkillTrigger.F).isEmpty());
        assertTrue(SkillTrigger.vanillaTriggers().isEmpty());
    }
    @Test void sneakUsesBasicAttackAndPlainHandSwapCastsF() {
        when(player.isSneaking()).thenReturn(true); doReturn(true).when(caster).trigger(player,SkillTrigger.LEFT);
        var listener=new SkillTriggerListener(plugin); var swing=new PlayerAnimationEvent(player,PlayerAnimationType.ARM_SWING); listener.onSwing(swing);
        verify(caster).trigger(player,SkillTrigger.LEFT); verify(caster,never()).trigger(player,SkillTrigger.SHIFT_LEFT);
        when(player.isSneaking()).thenReturn(false);
        var swap=mock(PlayerSwapHandItemsEvent.class); when(swap.getPlayer()).thenReturn(player); listener.onSwapHand(swap); verify(swap).setCancelled(true); verify(caster).trigger(player,SkillTrigger.F);
    }
}
