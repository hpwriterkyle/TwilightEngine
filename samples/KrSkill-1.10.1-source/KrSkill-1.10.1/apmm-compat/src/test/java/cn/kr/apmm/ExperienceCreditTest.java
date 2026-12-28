package cn.kr.apmm;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.junit.jupiter.api.Test;
import java.util.concurrent.atomic.AtomicReference;

import static org.mockito.Mockito.*;

class ExperienceCreditTest {
    public interface PaperKillerApi { void setKiller(Player player); }

    @Test void playerCasterIsRegisteredBeforeLethalCommit() {
        var player = mock(Player.class);
        var target = mock(LivingEntity.class, withSettings().extraInterfaces(PaperKillerApi.class));
        when(target.isDead()).thenReturn(false);
        var killer = new AtomicReference<Player>();
        doAnswer(call -> { killer.set(call.getArgument(0)); return null; })
                .when((PaperKillerApi) target).setKiller(any());
        ExperienceCredit.beforeCommit(target, player);
        org.junit.jupiter.api.Assertions.assertSame(player, killer.get());
    }

    @Test void tamePetCreditsItsPlayerOwner() {
        var owner = mock(Player.class);
        var pet = mock(Tameable.class);
        var target = mock(LivingEntity.class, withSettings().extraInterfaces(PaperKillerApi.class));
        when(pet.getOwner()).thenReturn(owner);
        when(target.isDead()).thenReturn(false);
        ExperienceCredit.beforeCommit(target, pet);
        verify((PaperKillerApi) target).setKiller(owner);
    }

    @Test void nonPlayerCasterDoesNotInventExperienceCredit() {
        var mob = mock(LivingEntity.class);
        var target = mock(LivingEntity.class, withSettings().extraInterfaces(PaperKillerApi.class));
        when(target.isDead()).thenReturn(false);
        ExperienceCredit.beforeCommit(target, mob);
        verify((PaperKillerApi) target, never()).setKiller(any());
    }

    @Test void deadTargetIsNotRecredited() {
        var player = mock(Player.class);
        var target = mock(LivingEntity.class, withSettings().extraInterfaces(PaperKillerApi.class));
        when(target.isDead()).thenReturn(true);
        ExperienceCredit.beforeCommit(target, player);
        verify((PaperKillerApi) target, never()).setKiller(any());
    }
    @Test void cancelledAndZeroDamageDoNotRegisterKiller() {
        var player = mock(Player.class);
        var target = mock(LivingEntity.class, withSettings().extraInterfaces(PaperKillerApi.class));
        var event = new KrDamageAPEvent(player, target, 8, "spell", null, mock(org.bukkit.damage.DamageSource.class));
        event.setCancelled(true);
        DamageCommit.apply(event, damage -> ExperienceCredit.beforeCommit(target, player));
        event.setCancelled(false); event.setDamage(0);
        DamageCommit.apply(event, damage -> ExperienceCredit.beforeCommit(target, player));
        verify((PaperKillerApi) target, never()).setKiller(any());
    }
    @Test void missingPaperApiDoesNotPreventHealthCommit() {
        var target = mock(LivingEntity.class);
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> ExperienceCredit.beforeCommit(target, mock(Player.class)));
    }

}
