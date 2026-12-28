package cn.kr.apmm;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.skills.placeholders.*;
import io.lumine.mythic.api.skills.*;
import io.lumine.mythic.api.adapters.*;
import io.lumine.mythic.core.skills.variables.VariableRegistry;
import io.lumine.mythic.core.config.MythicLineConfigImpl;
@org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="apmm.original",matches="true")
public class OriginalParserTest {
@Test void originalMathPath() throws Exception {
 var mm=mock(MythicBukkit.class, RETURNS_DEEP_STUBS);
 try(var provider=mockStatic(org.bukkit.plugin.java.JavaPlugin.class); var bk=mockStatic(org.bukkit.Bukkit.class)) {
 bk.when(org.bukkit.Bukkit::getPluginManager).thenReturn(mock(org.bukkit.plugin.PluginManager.class));
 bk.when(org.bukkit.Bukkit::getLogger).thenReturn(java.util.logging.Logger.getAnonymousLogger());
 provider.when(()->org.bukkit.plugin.java.JavaPlugin.getProvidingPlugin(any())).thenReturn(mm);
 var manager=mock(PlaceholderExecutor.class);
 when(mm.getPlaceholderManager()).thenReturn(manager);
 when(mm.getCompatibility().getPlaceholderAPI()).thenReturn(java.util.Optional.empty());
 var vars=mock(VariableRegistry.class); when(vars.getDouble("temp_0")).thenReturn(10d);
 var data=mock(SkillMetadata.class,RETURNS_DEEP_STUBS); when(data.getVariables()).thenReturn(vars);
 var target=mock(AbstractEntity.class);
 when(manager.getPlaceholder(anyString())).thenAnswer(call -> new PlaceholderExecutor.PlaceholderEntry(Placeholder.meta((meta,arg)->Double.toString(((SkillMetadata)meta).getVariables().getDouble("temp_0"))),"temp_0"));
 try(var st=mockStatic(MythicBukkit.class)) {
 st.when(MythicBukkit::inst).thenReturn(mm);
 Class.forName("FatherOfApmm.-!作者QQ1748064976!-.这里是包名.不限形式破解死妈0不限形式剽窃死爸o不限形式抄袭死全家OOoo00OOO0OOooO00o0ooOo0oo0O0oOOoOOOOOOOooOo0oo00OoO0000ooO0oOOO00OOO0oO0OO00oooOOoOoOooo0O0OOoO0OOoOoOOooO00OO0OO000000OoOoo00OOOoOoO00oooOOoo00ooooO0Oooo0o0Ooo0000o00ooO0OOooOooO0O0OOO000o0O0oOooO0o000OoOoO0oOO00oO0oOOo0O00OOoOOo00O0oOOO0O0Oo0ooOo0OOOoOO00OOOooOo00O0O0OOo000OO000oo0oO0OOoOOO00Ooo0o0o0o0OoO000O0oOo0o0Oo00oO0O000Oo00O0O00000o00oO0000ooOo0O0o0OOooO0oOO0O0o0O0o00000O00o0oO0oOOoOO00OO0oOO00O000000OO0O00o00OO00ooOOOoo0o0OOo000OoOO000ooOoo0oooOO000OOoOOo00oOooOoO00O0O00o00O00OoooO0o0oO0O0OO0oooo0O0OOOO0o0o0oOOOO00OO0Oo0o0Oo0O0o00O0OO000o0o0oOOOOOOo0o000Oo0ooooO0oOo0ooooo00oo0ooO00o0o0Oooo0ooOo00Oo0OoOo0000000o00oooo0Oo0O000O0oo0OoOooo00O0o0o00Oo0oo0Oooo000oO00o0O0Ooo0o0oOOo00Oooo00oOOoOOOoOOOO0OooO0000oOo000ooO0O0OOo0o0OoO00OOooo00OO0oO00o00O0ooooOO0o0O0O0ooOo0o0O0ooooOO000o0ooo0oO0Ooo0oO0OO00Oo00O0o00OO00OO0oOOoOoOo00o0oo0Oo000000000O0o00OOooo0O00OOOoOo00OO0o0oOOOOoOo0O0o0o00o0OOOOo00OO0oooO0oo000Oo0OO0OO0oO0O0Oo0OO0o000oo0OoOoOOO0oOO0OO000Oo00Oo").getField("boolean").setBoolean(null,true);
 var config=new MythicLineConfigImpl("DamageAp{type=spell;basic=true;baml={物理伤害=0;魔法伤害=1.8*<skill.var.temp_0>};al={魔法普攻伤害=1;火焰伤害=1;额外火焰附加=500};pi=true}");
 System.out.println("BAML RAW: "+config.getString("baml"));
 var type=Class.forName("FatherOfApmm.-!作者QQ1748064976!-.这里是包名.不限形式破解死妈0不限形式剽窃死爸o不限形式抄袭死全家O0OOOOOO0000O0o0Ooo0OOooOo0OOoooo0OOO0o0O0oooo00ooOO00ooOOo0oOO0OoooooOOOOoOo0Oo0ooO0oo0OoOoOoO0OO0Oo00O0ooOOOo0oooo0oOO0O0o00O00o0OooOo0oOoOo000000OoOo0oO00oOOOoOoOOO0OOOOoOooo00ooooOOooO0o000OOooOO0O0oO00o00OooOoo00oOooooo00OO0oOOo0Oo00OoOo0OOOo0o0oO0O0o0O00oooooo0OO0O000000ooO0o0O0OO0OO000O00oOO0oO00oOoO0O0OOO0OOoo0oOo000oOOOO0o0o0OOo0OOOooOOOo0oOOo0o0O0Oo0o00oO0Oo000oO0O00OOoooo0OO0OOO0oOooOoO0OOO00oO0ooOOoOOoOoO0OoO0O0OOo0OOO0O0oOoOooOoO0ooo0o0ooO0oOoOo00ooOoO0oO00o0o0OOOoOOOOOOooOOo0oooO0O0Oo0o0o00oo0OOoO0O0OooOO0oo00ooO0OO00oO0O0OOOoo0oO0oOOo00oo0O0oOoo00oOo0O0OoOoOOOoOooO000o0ooO00O0OOO00oO0ooOo00O00oO0O0oOoooOOOO0oO000OoOoo0O0OooO0Ooooooo0O00oOO0OOooo0O000o0OO000OoOoo0OoOO0ooO0O00ooO0OoOOOoOOoo00o0oO0o0oO0ooo0OOo00oO00O00O0O00o0Oo0OOO000OOoo00ooO00o0O0o0oO000Oooo000OOOo0OOO0OoO0OoOo0OOoO0o0OoOOo000OO000OoooOooOoO0oo0o0oOOO0oOoooOo0OOo00oooOoOoOOo00oOooOooOOo0o000oO00o0O0oOo0ooOooO00Oo0OoO0O0oOOo00o0o00O0o0OOO0o0o00ooooOOoOooO0ooOoOOoO0o0O0oOooO000OOO");
 var parser=type.getConstructor(String.class,boolean.class).newInstance("1.8*<skill.var.temp_0>",true);
 var result=type.getMethod("strictfpboolean",SkillMetadata.class,AbstractEntity.class).invoke(parser,data,target);
 System.out.println("ORIGINAL RESULT: "+result); assertEquals(18d,(Double)result,1e-10);
 var cfgType=Class.forName("FatherOfApmm.-!作者QQ1748064976!-.这里是包名.不限形式破解死妈O不限形式剽窃死爸o不限形式抄袭死全家0oo00oo0oO0oO00O00OooooO0o0o0O0OooooO0ooooOo000oOo0oo0O00OOoO0oo0ooOOO00OO0O000Ooo00O0oOOO0ooOo0OOOO00oOOoOO0O00ooOOoo0ooo0oOoOOoOo0o0OOO000o0oO0O0ooo0ooO00OOoOO000oooooo0o0oOOoOOO0OO00O0OooOOoO00Oo0oooo0O0oOO0oOOoO000O0oOooo0o00oooooOoo0oOOo00oo0OOO0Oo0O0o0O00O0o0O0000OoOOoO0OoO0oOO0OOOoO00Ooo0o0oO0oOOooOOO0ooo0oOO000O0oO0OoOOOoo0OooOOO0oOOOoo0oOoOo00o0Ooo00ooo0o00000000OOo000Oooo00Ooo0OO0oO0oOo0OoOoOOO0oOO00oo00oo00ooo0o00OO00OOo0Oo0OOo0ooO0OOo0oOO0OOO0OoOO0O000o0000OoOOoo0000oOO000oOOO00oo0O0OoOOOo0oOOO0oO00oOOOOo0oo0oO0ooO0oooO00O00ooo0o000O0oo0Oo0OOOooO0ooooOOO0O0o000o000oO00o0oOooOO0OoOOOOo0ooo0O00o0O00OO0000o0OOOOooOo0oOo000OoO0O00o0oOoOOoOoo00oO0o0ooOOoooOoOo00oOOOO00oOOo0OoOO00oo0OOoo0o0ooo0ooOO0oOOooO0OOoO0OOOo00Ooo00OoOo0OOoOO0O000O0ooOOo0000ooOOo0ooooo0O00O00oo0o0OooO00Oo0O0oOOO0OoOO00OO00oOoo0OOo00oooo0O000oo0oooo0o0OoOo0o0Oo0oo00O0o00oo0O00ooO0Oo0OOoO0O0ooO0Oo00oOOO0Oo0O0OoOoO0OooOoOo0oo0O0OOOooO0OoOo0Ooo0O0O00ooo0OOooO000OOO0oo00O0oOOo0oOoOooOo");
 var cfg=cfgType.getConstructor(io.lumine.mythic.api.config.MythicLineConfig.class).newInstance(config);
 var baml=(java.util.Map<?,?>)cfgType.getMethod("finallyboolean",String[].class,String.class,boolean.class,String[].class).invoke(cfg,new String[]{"baml"},null,true,new String[0]);
 System.out.println("BAML KEYS: "+baml.keySet());
 assertEquals(18d,(Double)type.getMethod("strictfpboolean",SkillMetadata.class,AbstractEntity.class).invoke(baml.get("魔法伤害"),data,target),1e-10);
 }
}
}
}
