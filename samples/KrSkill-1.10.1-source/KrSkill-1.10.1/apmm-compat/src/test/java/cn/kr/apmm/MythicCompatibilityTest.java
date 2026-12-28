package cn.kr.apmm;

import io.lumine.mythic.api.MythicProvider;
import io.lumine.mythic.api.skills.ThreadSafetyLevel;
import io.lumine.mythic.api.skills.placeholders.*;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.bukkit.utils.numbers.*;
import io.lumine.mythic.core.config.MythicLineConfigImpl;
import io.lumine.mythic.core.skills.*;
import io.lumine.mythic.core.skills.placeholders.PlaceholderMeta;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.lang.reflect.Field;
import java.util.Optional;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MythicCompatibilityTest {
    private void withMythic(Consumer<KrDamageAP> test) {
        var mm=mock(MythicBukkit.class,RETURNS_DEEP_STUBS);
        try(MockedStatic<MythicProvider> provider=mockStatic(MythicProvider.class);
            var durations=mockStatic(PlaceholderDuration.class);
            var integers=mockStatic(PlaceholderInt.class)) {
            provider.when(MythicProvider::get).thenReturn(mm);
            durations.when(()->PlaceholderDuration.of(anyString(),any())).thenAnswer(call->{
                var value=Duration.parse(call.getArgument(0),call.getArgument(1));
                return mock(PlaceholderDuration.class, invocation -> invocation.getMethod().getName().equals("get")?value:RETURNS_DEFAULTS.answer(invocation));
            });
            integers.when(()->PlaceholderInt.of(anyString())).thenAnswer(call->{
                int value=Integer.parseInt(call.getArgument(0));
                return mock(PlaceholderInt.class,invocation->invocation.getMethod().getName().equals("get")?value:RETURNS_DEFAULTS.answer(invocation));
            });
            var plugin=mock(KrDamageAP.class);
            when(plugin.getConfig()).thenReturn(new YamlConfiguration());
            test.accept(plugin);
        }
    }
    private KrDamageAP.Damage construct(KrDamageAP plugin,String line) {
        var manager=mock(SkillExecutor.class);
        var mm=(MythicBukkit)MythicProvider.get();
        when(manager.getPlugin()).thenReturn(mm);
        return plugin.new Damage(manager,line,new MythicLineConfigImpl(line));
    }
    private Object shared(AbstractSkill skill,String field) {
        try {Field f=AbstractSkill.class.getDeclaredField(field);f.setAccessible(true);return f.get(skill);}
        catch(ReflectiveOperationException ex){throw new AssertionError(ex);}
    }
    private int ticks(AbstractSkill skill,String field) {
        return ((PlaceholderDuration)shared(skill,field)).get((PlaceholderMeta)null).getTicks();
    }
    @Test void exactFailingConfigurationNowLoadsAndRetainsDelay() {
        withMythic(plugin->{
            var skill=construct(plugin,"KrDamageAp{type=melee;basic=false;baml={物理伤害=0;魔法伤害=0};al={物理伤害=\\<skill.var.temp_0>};pi=true;delay=1}");
            assertEquals(1,ticks(skill,"delay"));
            assertEquals(ThreadSafetyLevel.SYNC_ONLY,skill.getThreadSafetyLevel());
        });
    }
    @Test void nativeSharedParametersAreParsedByRealMythicSuperclass() {
        withMythic(plugin->{
            var skill=construct(plugin,"KrDamageAp{al={物理伤害=20};delay=3;repeat=4;repeatInterval=5;targetInterval=2;cooldown=1.5;chance=0.75;power=2;charges=3;sync=true;allowCancelled=true;targetIsOrigin=true;sourceIsOrigin=true;splitPower=true;targetCreative=true;faulty=false}");
            assertEquals(3,ticks(skill,"delay"));
            assertEquals(4,((PlaceholderInt)shared(skill,"repeat")).get());
            assertEquals(5,ticks(skill,"repeatInterval"));
            assertEquals(2,ticks(skill,"targetInterval"));
            assertEquals(1.5,skill.getCooldown().get().getSeconds());
            assertEquals(3,skill.getCharges());assertEquals(0.75f,shared(skill,"chance"));assertEquals(2f,shared(skill,"power"));
            assertEquals(true,shared(skill,"sourceIsOrigin"));assertEquals(true,shared(skill,"powerSplitBetweenTargets"));
            assertTrue(skill.targetsCreativePlayers());assertEquals(false,shared(skill,"faulty"));
        });
    }
    @Test void aliasesAndFutureMythicParametersAreNotBlocked() {
        withMythic(plugin->{
            var skill=construct(plugin,"KrDamageAp{al={物理伤害=20};repeati=7;targeti=8;cd=2;scd=true;fo=true;arbitraryFutureMythicParameter=enabled}");
            assertEquals(7,ticks(skill,"repeatInterval"));assertEquals(8,ticks(skill,"targetInterval"));
            assertEquals(2,skill.getCooldown().get().getSeconds());
        });
    }
    @Test void repeatsExecuteThroughTheNativeMythicLoop() {
        withMythic(plugin->{
            var skill=spy(construct(plugin,"KrDamageAp{al={物理伤害=20};repeat=3;repeatInterval=0}"));
            var meta=mock(io.lumine.mythic.api.skills.SkillMetadata.class,RETURNS_DEEP_STUBS);
            when(meta.deepClone()).thenReturn(meta);
            doReturn(true).when(skill).executeSkills(meta);
            assertTrue(skill.execute(meta));
            verify(skill,times(3)).executeSkills(meta);
            verify(meta.getVariables()).putInt("itr",1);
            verify(meta.getVariables()).putInt("itr",2);
            verify(meta.getVariables()).putInt("itr",3);
        });
    }
}
