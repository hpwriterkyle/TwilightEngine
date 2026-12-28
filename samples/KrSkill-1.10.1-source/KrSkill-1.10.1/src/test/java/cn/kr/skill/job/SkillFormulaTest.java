package cn.kr.skill.job;

import java.util.ArrayList;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SkillFormulaTest {
    @Test void precedenceLevelsPlaceholdersAndUnaryOperands() {
        var formula = SkillFormula.compile("(level*0.16+2.0)*%ap_技能伤害加成%");
        assertEquals(21.6, formula.evaluate(1, token -> { assertEquals("%ap_技能伤害加成%", token); return 10.0; }), 1e-9);
        assertEquals(36, formula.evaluate(10, token -> 10.0), 1e-9);
        assertEquals(-2, SkillFormula.compile("-2*(3+2)/5").evaluate(1, token -> null));
        assertEquals(3.01, SkillFormula.compile("1e-2 + +3").evaluate(1, token -> null), 1e-9);
    }
    @Test void supportsTenIndependentDamageSlots() {
        var expressions = new ArrayList<String>(); var formulas = new ArrayList<SkillFormula>();
        for (int i = 0; i < 10; i++) { expressions.add("level+" + i); formulas.add(SkillFormula.compile(expressions.get(i))); }
        assertEquals(10, formulas.size());
        for (int i = 0; i < 10; i++) assertEquals(3 + i, formulas.get(i).evaluate(3, token -> null), 1e-9);
    }
    @Test void rejectsScriptsUnknownVariablesAndMalformedExpressions() {
        for (String text : new String[]{"", "level2", "player.getLevel()", "1;2", "2**3", "%oops", "(1+2", "1..2", "1e999", "1+"})
            assertThrows(IllegalArgumentException.class, () -> SkillFormula.compile(text), text);
        assertThrows(IllegalArgumentException.class, () -> SkillFormula.compile("(".repeat(80) + "1" + ")".repeat(80)));
    }
    @Test void rejectsInvalidValuesBeforeMythicRuns() {
        assertThrows(IllegalArgumentException.class, () -> SkillFormula.compile("1/(level-1)").evaluate(1, token -> 1.0));
        assertThrows(IllegalArgumentException.class, () -> SkillFormula.compile("%ap_missing%").evaluate(1, token -> null));
        assertThrows(IllegalArgumentException.class, () -> SkillFormula.compile("%ap_missing%").evaluate(1, token -> Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> SkillFormula.compile("1e308*10").evaluate(1, token -> null));
    }
}
