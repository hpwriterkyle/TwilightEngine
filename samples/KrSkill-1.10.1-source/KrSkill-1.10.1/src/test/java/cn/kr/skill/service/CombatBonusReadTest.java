package cn.kr.skill.service;

import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.function.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CombatBonusReadTest {
    @Test void readsRegularAttributeTotalAndCanonicalizesPlaceholderAndName() {
        Function<String, Number[]> total = name -> {
            assertEquals("攻击速度加成", name);
            return new Number[]{50.0, 100.0};
        };
        UnaryOperator<String> mapping = name -> { assertEquals("gongsu", name); return "攻击速度加成"; };
        var placeholder = AttributePlusVariableService.combatBonus(Map.of(), "gongsu", true, "max", mapping, total).orElseThrow();
        var attribute = AttributePlusVariableService.combatBonus(Map.of(), "攻击速度加成", false, "max", mapping, total).orElseThrow();
        assertEquals(100.0, placeholder.value()); assertEquals(attribute, placeholder);
        assertEquals(50.0, AttributePlusVariableService.combatBonus(Map.of(), "gongsu", true, "min", mapping, total).orElseThrow().value());
    }
    @Test void repeatedVariableReadsNeverConsumeVariableOrAddRegularAttributeAgain() {
        var values = new HashMap<String, Number>(); values.put("gongsu", 100.0);
        Function<String, Number[]> total = name -> { fail("Must not also read the stat when a live variable exists"); return null; };
        UnaryOperator<String> mapping = name -> { fail("Must not map an already resolved variable"); return null; };
        for (int i = 0; i < 10; i++)
            assertEquals(100.0, AttributePlusVariableService.combatBonus(values, "gongsu", true, "max", mapping, total).orElseThrow().value());
        assertEquals(100.0, values.get("gongsu")); assertEquals(1, values.size());
    }
}
