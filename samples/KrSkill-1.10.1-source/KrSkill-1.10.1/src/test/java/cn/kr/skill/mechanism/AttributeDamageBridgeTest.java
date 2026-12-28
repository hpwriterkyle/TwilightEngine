package cn.kr.skill.mechanism;
import cn.kr.skill.KrSkillPlugin;
import org.bukkit.*;
import org.bukkit.event.*;
import org.bukkit.plugin.*;
import org.junit.jupiter.api.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class AttributeDamageBridgeTest {
    @Test void unavailableApRelocatedRuntimeDisablesBridgeWithDiagnostic() throws Exception {
        var plugin=mock(KrSkillPlugin.class);var engine=mock(MechanismService.class);var server=mock(Server.class);var pm=mock(PluginManager.class);
        when(plugin.getServer()).thenReturn(server);when(server.getPluginManager()).thenReturn(pm);
        List<EventExecutor> handlers=new ArrayList<>();doAnswer(a->{handlers.add(a.getArgument(3));return null;}).when(pm).registerEvent(any(),any(),any(),any(),eq(plugin),eq(false));
        new AttributeDamageBridge(engine,plugin).register();assertTrue(handlers.isEmpty());
        verify(engine).warn(startsWith("AP mechanism bridge unavailable:"));
    }
    @Test void zeroBaseCritStillPassesApFilterAndResistanceCannotDefeatThePendingCrit(){
        double[] offsets=CriticalOffsets.force(new Number[]{0D,0D},new Number[]{20D,40D},new Number[]{50D,80D});
        assertArrayEquals(new double[]{100D,-40D,-80D},offsets);
        for(double baseCrit:List.of(0D,10D,30D))for(double resistance:List.of(20D,40D))assertTrue(baseCrit+offsets[0]-(resistance+offsets[1])>=100);
        assertTrue(80+offsets[2]<=0);
    }
    @Test void offsetsCoverNegativeAndUnsortedRangesWithoutRandomSampling(){
        var offsets=CriticalOffsets.force(new Number[]{30D,-20D},new Number[]{80D,30D},new Number[]{100D,0D});
        assertEquals(120,offsets[0]);assertEquals(-80,offsets[1]);assertEquals(-100,offsets[2]);
        assertThrows(IllegalArgumentException.class,()->CriticalOffsets.force(new Number[]{Double.NaN},null,null));
    }
}
