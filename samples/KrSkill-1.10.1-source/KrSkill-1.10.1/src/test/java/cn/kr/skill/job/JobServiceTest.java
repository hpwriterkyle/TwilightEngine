package cn.kr.skill.job;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.data.*;
import cn.kr.skill.model.SkillTrigger;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JobServiceTest {
    @TempDir Path dir;
    @Test void independentSelectionSurvivesYamlRoundTrip() throws Exception {
        var data = new PlayerSkillData();
        data.jobId("necromancer"); data.jobActive("curse"); data.learnedSkills().add("old-skill");
        var yaml = new YamlConfiguration(); PlayerSkillCodec.write(yaml, data);
        var loaded = new YamlConfiguration(); loaded.loadFromString(yaml.saveToString());
        var copy = PlayerSkillCodec.read(loaded);
        assertEquals("necromancer",copy.jobId()); assertEquals("curse",copy.jobActive());
        assertTrue(copy.learnedSkills().contains("old-skill"));
        assertEquals("",PlayerSkillCodec.read(new YamlConfiguration()).jobId());
        data.jobBind(SkillTrigger.R, "slash"); data.jobBind(SkillTrigger.V, "rage");
        yaml = new YamlConfiguration(); PlayerSkillCodec.write(yaml, data);
        copy = PlayerSkillCodec.read(yaml);
        assertEquals("slash", copy.jobBinding(SkillTrigger.R).orElseThrow());
        assertEquals("rage", copy.jobBinding(SkillTrigger.V).orElseThrow());
    }
    @Test void switchingJobsRestoresLearnedWeaponAndEmptySlots() throws Exception {
        var plugin=mock(KrSkillPlugin.class); when(plugin.getDataFolder()).thenReturn(dir.toFile());
        when(plugin.getLogger()).thenReturn(java.util.logging.Logger.getAnonymousLogger());
        var config=new YamlConfiguration(); config.set("jobs.mode","multi"); when(plugin.getConfig()).thenReturn(config);
        for (String job:java.util.List.of("guardian","necromancer")) {
            var folder=Files.createDirectories(dir.resolve("job/"+job));
            for(String file:java.util.List.of("job.yml","active.yml","ultimate.yml")) Files.copy(Path.of("docs/job-example",job,file),folder.resolve(file));
        }
        var store=mock(PlayerDataStore.class); when(plugin.data()).thenReturn(store); var data=new PlayerSkillData();
        var player=mock(Player.class); when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getPersistentDataContainer()).thenReturn(mock(org.bukkit.persistence.PersistentDataContainer.class));
        when(store.get(player.getUniqueId())).thenReturn(data);
        var service=new JobService(plugin); assertTrue(service.set(player,"guardian"));
        data.clearJobBindings(); data.bind(cn.kr.skill.model.SkillSource.LEARNED,SkillTrigger.Q,"learned");
        data.bind(cn.kr.skill.model.SkillSource.EQUIPMENT,SkillTrigger.F,"weapon");
        assertTrue(service.set(player,"necromancer")); data.bind(cn.kr.skill.model.SkillSource.LEARNED,SkillTrigger.Q,"other");
        assertTrue(service.set(player,"guardian")); assertTrue(data.jobBindings().isEmpty());
        assertEquals("learned",data.binding(cn.kr.skill.model.SkillSource.LEARNED,SkillTrigger.Q).orElseThrow());
        assertEquals("weapon",data.binding(cn.kr.skill.model.SkillSource.EQUIPMENT,SkillTrigger.F).orElseThrow());
        assertTrue(service.set(player,"necromancer")); assertEquals("other",data.binding(cn.kr.skill.model.SkillSource.LEARNED,SkillTrigger.Q).orElseThrow());
    }
    @Test void exampleLoadsAndRageFailureReservesOnlyJobTrigger() throws Exception {
        var plugin = mock(KrSkillPlugin.class);
        when(plugin.getDataFolder()).thenReturn(dir.toFile());
        when(plugin.getLogger()).thenReturn(java.util.logging.Logger.getAnonymousLogger());
        when(plugin.getConfig()).thenReturn(new YamlConfiguration());
        when(plugin.color(anyString())).thenAnswer(a -> a.getArgument(0));
        var folder=Files.createDirectories(dir.resolve("job/necromancer"));
        for(String file : new String[]{"job.yml","active.yml","ultimate.yml"})
            Files.copy(Path.of("docs/job-example/necromancer",file),folder.resolve(file));
        var store=mock(PlayerDataStore.class);when(plugin.data()).thenReturn(store);
        var player=mock(Player.class); var id=UUID.randomUUID();when(player.getUniqueId()).thenReturn(id);
        when(player.getPersistentDataContainer()).thenReturn(mock(org.bukkit.persistence.PersistentDataContainer.class));
        var data=new PlayerSkillData(); when(store.get(id)).thenReturn(data);
        var service=new JobService(plugin);
        assertNull(service.current(player)); assertFalse(service.trigger(player,SkillTrigger.R));
        data.jobId("necromancer");data.jobActive("curse");
        assertEquals(2,service.current(player).active().size());
        assertEquals(100,service.current(player).ultimate().rageCost());
        assertFalse(service.trigger(player,SkillTrigger.G));
        // With no running AP, rage fails closed and MM must never be invoked.
        assertTrue(service.trigger(player,SkillTrigger.T));
        verify(player).sendMessage(contains("怒气不足"));
        service.reload(); assertEquals("curse",data.jobActive());
        assertTrue(service.attributes(player).contains("攻击力: 10"));
        assertFalse(service.set(player,"missing"));
        assertEquals("curse",data.jobActive());
        assertTrue(service.set(player,"NECROMANCER"));
        assertEquals("curse",data.jobActive());
        data.jobId(""); data.jobActive("");
        assertTrue(service.set(player,"necromancer"));
        assertEquals("necromancer",data.jobId());
        assertEquals(service.current(player).active().getFirst().id(),data.jobActive());
        verify(store,times(2)).save(id);
    }
}
