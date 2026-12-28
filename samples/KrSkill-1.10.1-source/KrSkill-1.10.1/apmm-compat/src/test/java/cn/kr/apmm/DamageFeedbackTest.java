package cn.kr.apmm;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.Test;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DamageFeedbackTest {
    private LivingEntity entity(double health, double x, double z) {
        var entity = mock(LivingEntity.class);
        when(entity.getHealth()).thenReturn(health);
        when(entity.getLocation()).thenReturn(new Location(null, x, 0, z));
        return entity;
    }
    @Test void committedHealthLossFlashesOnceAfterCommit() {
        var target = entity(20, 0, 0);
        var attacker = entity(20, 0, 1);
        var health = new AtomicReference<>(20d);
        when(target.getHealth()).thenAnswer(call -> health.get());
        doAnswer(call -> { assertEquals(13d, health.get()); return null; }).when(target).playHurtAnimation(anyFloat());
        DamageFeedback.apply(target, attacker, () -> health.set(13d));
        verify(target).playHurtAnimation(0f);
        verify(target, never()).damage(anyDouble());
    }
    @Test void noHealthLossDoesNotFlash() {
        var target = entity(20, 0, 0);
        DamageFeedback.apply(target, entity(20, 0, 1), () -> {});
        verify(target, never()).playHurtAnimation(anyFloat());
    }
    @Test void lethalHitUsesDeathAnimation() {
        var target = entity(20, 0, 0);
        DamageFeedback.apply(target, entity(20, 0, 1), () -> when(target.isDead()).thenReturn(true));
        verify(target, never()).playHurtAnimation(anyFloat());
    }
    @Test void cancelledDamageNeverReachesFeedback() {
        var target = entity(20, 0, 0);
        var attacker = entity(20, 0, 1);
        var event = new KrDamageAPEvent(attacker,target,7,"spell",null,mock(org.bukkit.damage.DamageSource.class));
        event.setCancelled(true);
        assertFalse(DamageCommit.apply(event,damage -> DamageFeedback.apply(target,attacker,()->fail("Cancelled hit committed"))));
        verify(target, never()).playHurtAnimation(anyFloat());
    }
    @Test void failedCommitDoesNotFlash() {
        var target = entity(20, 0, 0);
        assertThrows(IllegalStateException.class,()->DamageFeedback.apply(target,entity(20,0,1),()->{throw new IllegalStateException();}));
        verify(target, never()).playHurtAnimation(anyFloat());
    }
    @Test void attackDirectionIsRelativeToTargetFacing() {
        var target=entity(20,0,0);
        when(target.getHealth()).thenReturn(20d,13d);
        DamageFeedback.apply(target,entity(20,-1,0),()->{});
        verify(target).playHurtAnimation(90f);
    }
}
