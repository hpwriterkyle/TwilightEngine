package cn.kr.skill.data;

import cn.kr.skill.model.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class LoadoutPersistenceTest {
    @Test void migrationMovesMouseBindingsAndKeepsOnlyTwoFreePassives() {
        var yaml = new YamlConfiguration();
        yaml.set("job.id", "mage"); yaml.set("job.bindings.LEFT", "old"); yaml.set("job.bindings.Q", "new");
        yaml.set("bindings.learned.RIGHT", "fire");
        yaml.set("passives.main", "one"); yaml.set("passives.associate.0", "two"); yaml.set("passives.associate.1", "three");
        var data = PlayerSkillCodec.read(yaml);
        assertEquals("new", data.jobBinding(SkillTrigger.Q).orElseThrow());
        assertEquals("fire", data.binding(SkillSource.LEARNED, SkillTrigger.F).orElseThrow());
        assertTrue(data.jobBinding(SkillTrigger.LEFT).isEmpty());
        assertEquals(Set.of("one", "two"), data.equippedPassiveSkillIds());
        assertEquals("three", data.associatePassive(1));
        assertFalse(data.inscriptionUnlocked(2));
        data.inscription(0, null); PlayerSkillCodec.write(yaml, data);
        assertNull(PlayerSkillCodec.read(yaml).inscription(0)); // never resurrect cleared legacy passives
    }
    @Test void fullLoadoutsAndExplicitEmptySlotsSurviveRestart() throws Exception {
        var data = new PlayerSkillData(); data.jobId("mage.with.dot"); data.jobActive("fire"); data.jobBind(SkillTrigger.Q, "fire");
        data.bind(SkillSource.LEARNED, SkillTrigger.F, "dash"); data.rememberLoadout();
        data.jobId("warrior"); data.clearJobBindings(); data.jobBind(SkillTrigger.R, "slash");
        data.bind(SkillSource.EQUIPMENT, SkillTrigger.F, "sword"); data.rememberLoadout();
        assertTrue(data.restoreLoadout("mage.with.dot")); data.jobId("mage.with.dot");
        data.jobUnbind(SkillTrigger.Q); data.unbind(SkillSource.LEARNED, SkillTrigger.F);
        data.unlockedInscriptions().add(3); data.inscription(3, "aura");
        var yaml = new YamlConfiguration(); PlayerSkillCodec.write(yaml, data);
        var loaded = new YamlConfiguration(); loaded.loadFromString(yaml.saveToString()); var copy = PlayerSkillCodec.read(loaded);
        assertTrue(copy.restoreLoadout("warrior")); assertEquals("slash", copy.jobBinding(SkillTrigger.R).orElseThrow());
        assertEquals("sword", copy.binding(SkillSource.EQUIPMENT, SkillTrigger.F).orElseThrow());
        assertTrue(copy.restoreLoadout("mage.with.dot")); assertTrue(copy.jobBindings().isEmpty());
        assertTrue(copy.binding(SkillSource.EQUIPMENT, SkillTrigger.F).isEmpty()); assertTrue(copy.binding(SkillSource.LEARNED, SkillTrigger.F).isEmpty());
        assertEquals("fire", copy.jobActive()); assertEquals("aura", copy.inscription(3)); assertTrue(copy.inscriptionUnlocked(3));
    }
    @Test void removingSkillAlsoRemovesInactiveJobReferences() {
        var data = new PlayerSkillData(); data.jobId("old"); data.bind(SkillSource.LEARNED,SkillTrigger.Q,"lost"); data.rememberLoadout();
        data.jobId("new"); data.unbind(SkillSource.LEARNED,SkillTrigger.Q);
        assertTrue(data.removeSkill("lost")); assertTrue(data.restoreLoadout("old"));
        assertTrue(data.binding(SkillSource.LEARNED,SkillTrigger.Q).isEmpty());
    }
    @Test void mouseCannotBeEquippedAndPassivesCannotBypassLocksOrDuplicate() {
        var data = new PlayerSkillData(); data.bind(SkillSource.LEARNED, SkillTrigger.LEFT, "bad"); data.jobBind(SkillTrigger.RIGHT, "bad");
        assertTrue(data.boundSkillIds().isEmpty()); assertTrue(data.jobBindings().isEmpty());
        data.inscription(0, "a"); data.inscription(1, "a"); assertNull(data.inscription(0)); assertEquals("a", data.inscription(1));
        data.inscription(2, "b"); assertNull(data.inscription(2));
    }
}
