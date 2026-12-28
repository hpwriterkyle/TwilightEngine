package cn.kr.apmm;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class SupportAttributesTest {
    @Test void excludedBaseValuesAreClearedBeforeSupportMergeAndInputArraysStayIndependent() {
        Number[] physical={100d,150d};Number[] crit={10d,20d};var baseline=Map.of("physical",physical,"crit",crit);
        var copy=SupportAttributes.baseValues(baseline,Set.of("physical"));
        assertArrayEquals(new Number[]{0d,0d},copy.get("physical"));assertArrayEquals(crit,copy.get("crit"));
        copy.get("crit")[0]=99d;assertArrayEquals(new Number[]{10d,20d},crit);assertArrayEquals(new Number[]{100d,150d},physical);
        assertArrayEquals(physical,SupportAttributes.baseValues(baseline,Set.of()).get("physical"));
        var composed=Formulas.compose(copy,Set.of(),2,Map.of(),Map.of("physical",30d));assertEquals(30d,composed.get("physical")[0]);
    }
}
