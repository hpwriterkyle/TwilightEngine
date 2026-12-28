package cn.kr.skill.combat;

import cn.kr.skill.KrSkillPlugin;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RollConfigMigrationTest {
    @Test void migratesLegacySpeedAndCooldownButPreservesIndividualOverrides() throws Exception {
        var plugin = mock(KrSkillPlugin.class);
        var config = new YamlConfiguration(); when(plugin.getConfig()).thenReturn(config);
        config.set("combat.roll.speed", 1.3);
        config.set("combat.roll.cooldown-ticks", 25);
        config.set("combat.roll.animation", "oldRoll");
        config.set("combat.roll.directions.left.x", 2.1);
        config.set("combat.roll.directions.left.y", 0.22);
        config.set("combat.roll.directions.left.mythic-skill", "LeftRoll");
        var migration = KrSkillPlugin.class.getDeclaredMethod("migrateCombatConfig"); migration.setAccessible(true);
        migration.invoke(plugin);
        assertEquals(25, config.getLong("combat.roll.global-cooldown-ticks"));
        for (String key : java.util.List.of("forward", "back", "right"))
            assertEquals(1.3, config.getDouble("combat.roll.directions." + key + ".x"));
        assertEquals(2.1, config.getDouble("combat.roll.directions.left.x"));
        assertEquals(0.22, config.getDouble("combat.roll.directions.left.y"));
        assertEquals("LeftRoll", config.getString("combat.roll.directions.left.mythic-skill"));
        assertFalse(config.contains("combat.roll.animation"));
        assertFalse(config.contains("combat.roll.speed"));
        assertFalse(config.contains("combat.roll.cooldown-ticks"));
        config.set("combat.roll.global-cooldown-ticks", 40);
        migration.invoke(plugin); assertEquals(40, config.getLong("combat.roll.global-cooldown-ticks"));
        assertEquals(1.3, config.getDouble("combat.roll.directions.forward.x"));
    }
}
