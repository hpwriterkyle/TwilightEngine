package cn.kr.apmm;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.bukkit.entity.LivingEntity;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
class DamageCommitTest {
 private KrDamageAPEvent event(){return new KrDamageAPEvent(mock(LivingEntity.class),mock(LivingEntity.class),18d,"spell",null,mock(org.bukkit.damage.DamageSource.class));}
 @Test void cancellationPreventsCommit(){var e=event();e.setCancelled(true);assertFalse(DamageCommit.apply(e,d->fail("Cancelled hit committed")));}
 @Test void modifiedDamageIsCommittedOnce(){var e=event();e.setDamage(9);var calls=new AtomicInteger();var damage=new AtomicReference<Double>();assertTrue(DamageCommit.apply(e,d->{calls.incrementAndGet();damage.set(d);}));assertEquals(1,calls.get());assertEquals(9d,damage.get());assertEquals("spell",e.getSkillType());}
 @Test void zeroDamageDoesNotTouchHealth(){var e=event();e.setDamage(0);assertTrue(DamageCommit.apply(e,d->fail("Zero hit committed")));}
 @Test void invalidDamageCannotCommit(){var e=event();e.setDamage(Double.NaN);assertThrows(IllegalArgumentException.class,()->DamageCommit.apply(e,d->fail("Invalid hit committed")));}
}
