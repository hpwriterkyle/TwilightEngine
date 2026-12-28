package cn.kr.skill.weapon;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.service.AttributePlusVariableService;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AttackSpeedBonusTest {
    @Test void sumsIndependentStatsDeduplicatesAliasesAndClampsAfterSumming() {
        var plugin = mock(KrSkillPlugin.class); var player = mock(Player.class); var config = new YamlConfiguration();
        when(plugin.getConfig()).thenReturn(config); var bonus = new AttackSpeedBonus(plugin);
        config.set("weapon-attack-speed.sources", List.of("%ap_gongsu:max%", "%attributeplus_gongsu_max%", "攻击速度加成", "%ap_haste:max%"));
        try (var ap = mockStatic(AttributePlusVariableService.class)) {
            var total = Optional.of(new AttributePlusVariableService.BonusValue("attribute:攻击速度加成", 100));
            ap.when(() -> AttributePlusVariableService.readCombatBonus(player, "gongsu", true, "max")).thenReturn(total);
            ap.when(() -> AttributePlusVariableService.readCombatBonus(player, "攻击速度加成", false, "max")).thenReturn(total);
            ap.when(() -> AttributePlusVariableService.readCombatBonus(player, "haste", true, "max"))
                    .thenReturn(Optional.of(new AttributePlusVariableService.BonusValue("attribute:haste", 50)));
            assertEquals(2.5, bonus.multiplier(player));
            config.set("weapon-attack-speed.max-bonus-percent", 120); assertEquals(2.2, bonus.multiplier(player));
            config.set("weapon-attack-speed.max-bonus-percent", 0); assertEquals(1, bonus.multiplier(player));
            config.set("weapon-attack-speed.enabled", false); assertEquals(1, bonus.multiplier(player));
        }
    }
    @Test void defaultSourceUsesPercentAndInvalidValuesAreIgnored() {
        var plugin = mock(KrSkillPlugin.class); var player = mock(Player.class); var config = new YamlConfiguration();
        when(plugin.getConfig()).thenReturn(config); var bonus = new AttackSpeedBonus(plugin);
        try (var ap = mockStatic(AttributePlusVariableService.class)) {
            for (double[] sample : new double[][]{{100,2}, {50,1.5}, {-50,0.5}, {-100,0}, {-200,0}, {1000,6}, {Double.NaN,1}, {Double.POSITIVE_INFINITY,1}}) {
                ap.when(() -> AttributePlusVariableService.readCombatBonus(player, "gongsu", true, "max"))
                        .thenReturn(Optional.of(new AttributePlusVariableService.BonusValue("variable:gongsu", sample[0])));
                assertEquals(sample[1], bonus.multiplier(player), 0.00001);
            }
            ap.when(() -> AttributePlusVariableService.readCombatBonus(player, "gongsu", true, "max")).thenReturn(Optional.empty());
            assertEquals(1, bonus.multiplier(player));
            config.set("weapon-attack-speed.sources", List.of()); assertEquals(1, bonus.multiplier(player));
        }
    }
}
