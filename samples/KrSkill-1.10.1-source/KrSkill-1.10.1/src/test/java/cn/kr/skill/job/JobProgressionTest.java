package cn.kr.skill.job;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.data.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.junit.jupiter.api.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JobProgressionTest {
    KrSkillPlugin plugin; Player player; PlayerSkillData data; PlayerDataStore store;
    JobProgression progression; YamlConfiguration config; JobService jobs;
    JobDefinition.Ability skill; JobDefinition job;
    @BeforeEach void setup() {
        plugin = mock(KrSkillPlugin.class); config = new YamlConfiguration(); when(plugin.getConfig()).thenReturn(config);
        config.set("jobs.leveling.max-level", 10); config.set("jobs.leveling.player-level-placeholder", "%player_level%");
        config.set("jobs.leveling.required-player-levels.2", 10); config.set("jobs.leveling.required-player-levels.3", 20);
        store = mock(PlayerDataStore.class); when(plugin.data()).thenReturn(store);
        player = mock(Player.class); when(player.getUniqueId()).thenReturn(UUID.randomUUID()); when(player.hasPermission("krskill.use")).thenReturn(true);
        when(player.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
        data = new PlayerSkillData(); data.jobId("guardian"); data.skillPoints(5); when(store.get(player.getUniqueId())).thenReturn(data);
        jobs = mock(JobService.class); when(plugin.jobs()).thenReturn(jobs); when(jobs.resolvePlaceholder(player, "%player_level%")).thenReturn("10");
        progression = new JobProgression(plugin);
        skill = new JobDefinition.Ability("hit", "Hit", List.of(), "MMHit", 1, 0, 0, 0, 1, "", null);
        job = new JobDefinition("guardian", "Guardian", List.of(), true, null, "", 1, List.of(skill), skill);
    }
    @Test void upgradesOneLevelForOnePointAndChecksEveryThreshold() {
        assertEquals("", progression.upgrade(player, job, skill, false));
        assertEquals(2, progression.level(data, job, skill, false)); assertEquals(4, data.skillPoints());
        assertFalse(progression.upgrade(player, job, skill, false).isEmpty()); assertEquals(4, data.skillPoints());
        when(jobs.resolvePlaceholder(player, "%player_level%")).thenReturn("20");
        assertEquals("", progression.upgrade(player, job, skill, false)); assertEquals(3, data.skillPoints());
        assertFalse(progression.upgrade(player, job, skill, false).isEmpty()); // Missing level 4 threshold.
        verify(store, times(2)).save(player.getUniqueId());
    }
    @Test void missingInvalidOrInsufficientPlayerLevelNeverConsumesPoints() {
        for (String value : List.of("%player_level%", "NaN", "Infinity", "-1", "9", "level 100")) {
            when(jobs.resolvePlaceholder(player, "%player_level%")).thenReturn(value);
            assertFalse(progression.upgrade(player, job, skill, false).isEmpty());
        }
        config.set("jobs.leveling.player-level-placeholder", ""); assertFalse(progression.upgrade(player, job, skill, false).isEmpty());
        assertEquals(5, data.skillPoints()); verify(store, never()).save(any());
    }
    @Test void deniesNoPointsWrongJobNoPermissionAndFullLevel() {
        data.skillPoints(0); assertFalse(progression.upgrade(player, job, skill, false).isEmpty()); data.skillPoints(5);
        data.jobId("other"); assertFalse(progression.upgrade(player, job, skill, false).isEmpty()); data.jobId("guardian");
        when(player.hasPermission("krskill.use")).thenReturn(false); assertFalse(progression.upgrade(player, job, skill, false).isEmpty());
        when(player.hasPermission("krskill.use")).thenReturn(true); config.set("jobs.leveling.max-level", 1);
        assertFalse(progression.upgrade(player, job, skill, false).isEmpty()); assertEquals(5, data.skillPoints());
    }
    @Test void preservesProgressAcrossSwitchesAndDistinguishesUltimateFromActive() throws Exception {
        progression.upgrade(player, job, skill, false);
        assertEquals(1, progression.level(data, job, skill, true));
        data.jobId("other"); data.jobId("guardian"); assertEquals(2, progression.level(data, job, skill, false));
        var yaml = new YamlConfiguration(); PlayerSkillCodec.write(yaml, data);
        var reloaded = new YamlConfiguration(); reloaded.loadFromString(yaml.saveToString()); var copy = PlayerSkillCodec.read(reloaded);
        assertEquals(4, copy.skillPoints()); assertEquals(data.jobSkillLevels(), copy.jobSkillLevels());
        assertEquals(2, progression.level(copy, job, skill, false));
        config.set("jobs.leveling.max-level", 1); assertEquals(1, progression.level(copy, job, skill, false));
        config.set("jobs.leveling.max-level", 10); assertEquals(2, progression.level(copy, job, skill, false));
        var legacy = PlayerSkillCodec.read(new YamlConfiguration()); assertEquals(0, legacy.skillPoints()); assertEquals(1, progression.level(legacy, job, skill, false));
    }
}
