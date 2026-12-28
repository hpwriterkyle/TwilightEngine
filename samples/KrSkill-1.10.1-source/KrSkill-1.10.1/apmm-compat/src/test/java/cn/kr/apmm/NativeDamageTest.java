package cn.kr.apmm;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.mockito.Answers;
import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.PluginManager;
import org.serverct.ersha.api.AttributeAPI;
import org.serverct.ersha.attribute.AttributeHandle;
import org.serverct.ersha.attribute.data.AttributeData;
import java.util.*;
@org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="ap.runtime.available",matches="true",disabledReason="Requires a complete AttributePlus TabooLib runtime; plain provided JAR is insufficient")
class NativeDamageTest {
 @Test void snapshotKeepsLiveAttributesIsolated(){
  var caster=mock(LivingEntity.class);var live=mock(AttributeData.class);
  var snapshot=NativeDamage.snapshot(caster,live,Map.of("magic",new Number[]{12d,30d}));
  assertSame(caster,snapshot.getSourceEntity());assertArrayEquals(new Number[]{12d,30d},snapshot.getAttributeValue("magic"));verify(live,never()).setCentral(any());
 }
 @Test void cancelledBukkitEventCannotCommitDamage(){run(true);}
 @Test void acceptedDamageUsesNativeApOnceAndCorrectAttacker(){run(false);}
 private void run(boolean cancel){
  var caster=mock(LivingEntity.class);var target=mock(LivingEntity.class);var live=mock(AttributeData.class);var defense=mock(AttributeData.class);var pm=mock(PluginManager.class);
  when(target.getMaximumNoDamageTicks()).thenReturn(20);
  doAnswer(call->{var event=(KrDamageAPEvent)call.getArgument(0);assertEquals("spell",event.getSkillType());assertSame(caster,event.getDamager());event.setCancelled(cancel);return null;}).when(pm).callEvent(any());
  try(var bk=mockStatic(Bukkit.class);var ap=mockStatic(AttributeAPI.class);var handles=mockConstruction(AttributeHandle.class,withSettings().defaultAnswer(Answers.RETURNS_SELF),(handle,ctx)->{when(handle.getDamage(caster)).thenReturn(18d);when(handle.getDamage(target)).thenReturn(0d);})){
   bk.when(Bukkit::getPluginManager).thenReturn(pm);ap.when(()->AttributeAPI.getAttrData(target)).thenReturn(defense);
   assertEquals(!cancel,NativeDamage.apply(caster,target,live,Map.of("magic",new Number[]{18d,18d}),"spell",true));
   ap.verify(()->AttributeAPI.attackTo(target,caster,18d),times(cancel?0:1));verify(target,never()).damage(anyDouble(),eq(caster));
  }
 }
}
