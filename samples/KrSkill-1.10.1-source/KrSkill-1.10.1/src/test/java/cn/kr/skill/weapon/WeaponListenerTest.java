package cn.kr.skill.weapon;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.listener.SkillTriggerListener;
import io.lumine.mythic.api.skills.damage.DamageMetadata;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.metadata.MetadataValue;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Optional;
import static org.mockito.Mockito.*;

class WeaponListenerTest {
    @Test void cancelsVanillaMeleeButPreservesDelayedMythicDamageAndOtherDamage() {
        var plugin = mock(KrSkillPlugin.class); var service = mock(WeaponService.class);
        when(plugin.weapons()).thenReturn(service);
        var player = mock(Player.class); var victim = mock(Entity.class);
        when(service.match(player)).thenReturn(Optional.of(mock(WeaponDefinition.class)));
        when(service.isCasting(player)).thenReturn(true);
        var listener = new WeaponListener(plugin);
        var vanilla = damage(player, victim, DamageCause.ENTITY_ATTACK);
        listener.onDamage(vanilla); verify(vanilla).setCancelled(true);
        var sweep = damage(player, victim, DamageCause.ENTITY_SWEEP_ATTACK);
        listener.onDamage(sweep); verify(sweep).setCancelled(true);
        var custom = damage(player, victim, DamageCause.CUSTOM);
        listener.onDamage(custom); verify(custom, never()).setCancelled(anyBoolean());
        var marker = mock(MetadataValue.class); when(marker.value()).thenReturn(mock(DamageMetadata.class));
        when(victim.getMetadata("skill-damage")).thenReturn(List.of(marker));
        var delayed = damage(player, victim, DamageCause.ENTITY_ATTACK);
        listener.onDamage(delayed); verify(delayed, never()).setCancelled(anyBoolean());
        // Existing bow handler must preserve the same MythicMobs hit too.
        new SkillTriggerListener(plugin).onAttackEntity(delayed);
        verify(delayed, never()).setCancelled(anyBoolean());
        when(victim.getMetadata("skill-damage")).thenReturn(List.of());
        when(service.match(player)).thenReturn(Optional.empty());
        var unmatched = damage(player, victim, DamageCause.ENTITY_ATTACK);
        listener.onDamage(unmatched); verify(unmatched).setCancelled(true);
    }
    @Test void cancelsVanillaBowForReplacementAndPreservesSkillShots() {
        var plugin = mock(KrSkillPlugin.class); var service = mock(WeaponService.class);
        when(plugin.weapons()).thenReturn(service); var player = mock(Player.class);
        when(service.match(player)).thenReturn(Optional.of(mock(WeaponDefinition.class)));
                when(service.isCasting(player)).thenReturn(false);
        var listener = new WeaponListener(plugin); var event = mock(EntityShootBowEvent.class);
        when(event.getEntity()).thenReturn(player); listener.onShoot(event); verify(event).setCancelled(true);
        var skillShot = mock(EntityShootBowEvent.class); when(skillShot.getEntity()).thenReturn(player);
        when(service.isCasting(player)).thenReturn(true); listener.onShoot(skillShot);
        verify(skillShot, never()).setCancelled(anyBoolean());
    }
    private EntityDamageByEntityEvent damage(Player player, Entity target, DamageCause cause) {
        var event = mock(EntityDamageByEntityEvent.class);
        when(event.getDamager()).thenReturn(player); when(event.getEntity()).thenReturn(target);
        when(event.getCause()).thenReturn(cause); return event;
    }
    @Test void bowReleaseCancelsArrowAndConsumptionBeforeInvokingReplacement() {
        var plugin = mock(KrSkillPlugin.class); var service = mock(WeaponService.class);
        when(plugin.weapons()).thenReturn(service); var player = mock(Player.class);
        var definition = mock(WeaponDefinition.class); when(service.match(player)).thenReturn(Optional.of(definition));
        var inventory = mock(org.bukkit.inventory.PlayerInventory.class); when(player.getInventory()).thenReturn(inventory);
        var bow = mock(org.bukkit.inventory.ItemStack.class); when(bow.getType()).thenReturn(org.bukkit.Material.BOW);
        when(inventory.getItemInMainHand()).thenReturn(bow); when(bow.isSimilar(bow)).thenReturn(true);
        var event = mock(EntityShootBowEvent.class); when(event.getEntity()).thenReturn(player);
        when(event.getHand()).thenReturn(org.bukkit.inventory.EquipmentSlot.HAND); when(event.getBow()).thenReturn(bow);
        new WeaponListener(plugin).onShoot(event);
        var order = inOrder(event, service);
        order.verify(event).setConsumeItem(false); order.verify(event).setCancelled(true);
        order.verify(service).releaseBow(player, definition);
        var offHand = mock(EntityShootBowEvent.class); when(offHand.getEntity()).thenReturn(player);
        when(offHand.getHand()).thenReturn(org.bukkit.inventory.EquipmentSlot.OFF_HAND); when(offHand.getBow()).thenReturn(bow);
        new WeaponListener(plugin).onShoot(offHand);
        verify(service, times(1)).releaseBow(player, definition);
    }
    @Test void jobCastCancelsEvenUnmatchedVanillaBowShot() {
        var plugin = mock(KrSkillPlugin.class); var service = mock(WeaponService.class);
        when(plugin.weapons()).thenReturn(service); var jobs = mock(cn.kr.skill.job.JobService.class);
        when(plugin.jobs()).thenReturn(jobs); var player = mock(Player.class); when(jobs.isCasting(player)).thenReturn(true);
        var event = mock(EntityShootBowEvent.class); when(event.getEntity()).thenReturn(player);
        new WeaponListener(plugin).onShoot(event); verify(event).setCancelled(true); verify(event).setConsumeItem(false);
        verify(service, never()).releaseBow(any(), any());
    }
}