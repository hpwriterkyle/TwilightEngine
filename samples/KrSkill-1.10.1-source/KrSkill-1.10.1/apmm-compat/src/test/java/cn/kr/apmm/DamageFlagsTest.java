package cn.kr.apmm;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class DamageFlagsTest {
    @Test void configSupportsUnlimitedLabelToOtherAttributeMappings() {
        var config = new YamlConfiguration();
        config.set("damage-flags.群体", "群体技能伤害");
        config.set("damage-flags.闪电", "闪电技能伤害");
        config.set("damage-flags.自定义", "自定义技能伤害");
        assertEquals(Map.of("群体", "群体技能伤害", "闪电", "闪电技能伤害", "自定义", "自定义技能伤害"), DamageFlags.read(config));
    }

    @Test void twoTenPercentFlagsProduceTwentyPercentFinalMultiplier() {
        var values = Map.of("群体技能伤害", 10d, "闪电技能伤害", 10d);
        var mappings = Map.of("群体", "群体技能伤害", "闪电", "闪电技能伤害");
        assertEquals(1.2, DamageFlags.multiplier("群体,闪电", mappings, a -> values.get(a)), 1e-10);
    }

    @Test void labelsAreTrimmedCaseInsensitiveAndDuplicateFlagsCountOnce() {
        var mappings = Map.of("群体", "aoe", "闪电", "lightning");
        var values = Map.of("aoe", 10d, "lightning", 5d);
        assertEquals(1.15, DamageFlags.multiplier(" 群体 ,AOE,闪电,群体 ", mappings, a -> values.getOrDefault(a, 0d)), 1e-10);
    }

    @Test void unknownAndInvalidValuesDoNotBreakDamage() {
        var mappings = Map.of("群体", "aoe", "闪电", "lightning");
        assertEquals(1, DamageFlags.multiplier("未知,群体", mappings, a -> Double.NaN), 1e-10);
        assertEquals(0, DamageFlags.multiplier("群体", mappings, a -> -100d), 1e-10);
        assertEquals(1, DamageFlags.multiplier("", mappings, a -> { throw new AssertionError(); }), 1e-10);
    }

    @Test void attributeReaderRunsOncePerDistinctFlag() {
        var calls = new AtomicInteger();
        var mappings = Map.of("群体", "aoe");
        assertEquals(1.1, DamageFlags.multiplier("群体,群体", mappings, a -> { calls.incrementAndGet(); return 10; }), 1e-10);
        assertEquals(1, calls.get());
    }
}
