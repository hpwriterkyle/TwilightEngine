package cn.kr.apmm;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
class FormulasTest {
 @Test void userFormulaAndChangingVariables(){
  assertEquals(18,Formulas.evaluate("1.8*<skill.var.temp_0>",p->"10"),1e-10);
  assertEquals(36,Formulas.evaluate("1.8*<skill.var.temp_0>",p->"20"),1e-10);
 }
 @Test void arithmeticAndScientificNotation(){assertEquals(13,Formulas.evaluate("sqrt(16)+3^2",p->null));assertEquals(10,Formulas.evaluate("1e2/10",p->null));}
 @Test void negativePlaceholderIsAnOperand(){assertEquals(9,Formulas.evaluate("<skill.var.x>^2",p->"-3"));}
 @Test void papiNumericValue(){assertEquals(51,Formulas.evaluate("%ap_魔法伤害:max%*2+1",p->"25"));}
 @Test void missingNonnumericAndInjectionFail(){for(String value:new String[]{"null","<skill.var.x>","2+500","NaN","Infinity",""})assertThrows(IllegalArgumentException.class,()->Formulas.evaluate("2*<skill.var.x>",p->value));}
 @Test void invalidMathFails(){assertThrows(RuntimeException.class,()->Formulas.evaluate("1/0",p->null));assertThrows(RuntimeException.class,()->Formulas.evaluate("sqrt(-1)",p->null));}
 @Test void parseOriginalList(){var map=Formulas.attributes("{物理伤害=0;魔法伤害=1.8*<skill.var.temp_0>}");assertEquals(2,map.size());assertEquals("1.8*<skill.var.temp_0>",map.get("魔法伤害"));}
 @Test void commasInsideFunctionAndPlaceholderArePreserved(){var map=Formulas.attributes("{a=f(1,2);b=%placeholder_a,b%;c=4}");assertEquals("f(1,2)",map.get("a"));assertEquals(3,map.size());}
 @Test void invalidListFails(){for(String value:new String[]{"{a=}","{a=1;a=2}","{a=(1}","{a=<missing}"})assertThrows(IllegalArgumentException.class,()->Formulas.attributes(value));}
 @Test void basicMultipliersThenAdditionsAndInputUnchanged(){
  Number[] original={10d,20d};var baseline=Map.of("魔法伤害",original,"物理伤害",new Number[]{5d,5d});
  var result=Formulas.compose(baseline,Set.of(),1,Map.of("魔法伤害",18d,"物理伤害",0d),Map.of("额外火焰附加",500d));
  assertArrayEquals(new Number[]{180d,360d},result.get("魔法伤害"));assertArrayEquals(new Number[]{0d,0d},result.get("物理伤害"));assertArrayEquals(new Number[]{500d,500d},result.get("额外火焰附加"));assertArrayEquals(new Number[]{10d,20d},original);
 }
 @Test void zeroBaselineStaysZero(){var result=Formulas.compose(Map.of("魔法伤害",new Number[]{0d,0d}),Set.of(),1,Map.of("魔法伤害",18d),Map.of());assertEquals(0d,result.get("魔法伤害")[0]);}
 @Test void basicFalseExcludesOnlyDamageBasesAndKeepsOtherAttributes(){
  Number[] physical={100d,200d},magic={50d,80d};
  var baseline=Map.of("物理伤害",physical,"魔法伤害",magic,"暴击几率",new Number[]{35d,35d},"暴击伤害",new Number[]{150d,150d},"吸血几率",new Number[]{20d,20d},"火焰伤害",new Number[]{8d,12d});
  var result=Formulas.compose(baseline,Set.of("物理伤害","魔法伤害"),1,Map.of("物理伤害",999d,"魔法伤害",999d),Map.of("物理伤害",18d));
  assertArrayEquals(new Number[]{18d,18d},result.get("物理伤害"));
  assertArrayEquals(new Number[]{0d,0d},result.get("魔法伤害"));
  for(String key:List.of("暴击几率","暴击伤害","吸血几率","火焰伤害"))assertArrayEquals(baseline.get(key),result.get(key));
  assertArrayEquals(new Number[]{100d,200d},physical);assertArrayEquals(new Number[]{50d,80d},magic);
 }
 @Test void preservedAttributesStillRespectExplicitMultipliersAndAdditions(){
  var result=Formulas.compose(Map.of("物理伤害",new Number[]{100d,100d},"暴击几率",new Number[]{10d,20d},"穿透",new Number[]{3d,4d}),Set.of("物理伤害","魔法伤害"),2,Map.of("暴击几率",3d),Map.of("暴击几率",5d,"物理伤害",30d));
  assertArrayEquals(new Number[]{30d,30d},result.get("物理伤害"));
  assertArrayEquals(new Number[]{35d,65d},result.get("暴击几率"));
  assertArrayEquals(new Number[]{6d,8d},result.get("穿透"));
 }
 @Test void excludedBaseNamesMayBeRemapped(){
  var result=Formulas.compose(Map.of("攻击力",new Number[]{90d,120d},"法术强度",new Number[]{40d,60d},"额外伤害",new Number[]{6d,6d}),Set.of("攻击力","法术强度"),1,Map.of(),Map.of());
  assertArrayEquals(new Number[]{0d,0d},result.get("攻击力"));assertArrayEquals(new Number[]{0d,0d},result.get("法术强度"));assertEquals(6d,result.get("额外伤害")[0]);
 }
 @Test void logExampleWithEscapedPlaceholderAndDelay(){
  var list=Formulas.attributes("{物理伤害=\\<skill.var.temp_0>}");
  assertEquals(42d,Formulas.evaluate(list.get("物理伤害"),p->{assertEquals("<skill.var.temp_0>",p);return "42";}));
  assertEquals(84d,Formulas.evaluate("2*\\<skill.var.temp_0\\>",p->"42"));
 }
}
