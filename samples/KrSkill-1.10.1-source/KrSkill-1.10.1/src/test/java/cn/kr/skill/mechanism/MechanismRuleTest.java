package cn.kr.skill.mechanism;
import cn.kr.skill.api.mechanism.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class MechanismRuleTest {
    MechanismRule rule(String text) throws Exception {var yaml=new YamlConfiguration();yaml.loadFromString(text);return MechanismRule.parse("test",yaml);}
    @Test void emptyTypesAreNeverInferredAndFiltersAreNormalized(){
        assertTrue(SkillTypes.normalize(null).isEmpty());assertFalse(SkillTypes.matches(Set.of("projectile"),Set.of()));
        assertEquals(Set.of("projectile","fire"),SkillTypes.normalize(List.of(" Projectile ","fire","FIRE"," ")));
        assertTrue(SkillTypes.matches(Set.of("projectile"),Set.of("projectile","fire")));
    }
    @Test void growthMustSpecifyPositiveDuration() throws Exception {
        assertThrows(IllegalArgumentException.class,()->rule("trigger: KILL\naction: GROWTH\n"));
        assertThrows(IllegalArgumentException.class,()->rule("trigger: KILL\naction: GROWTH\nduration-ticks: -1\n"));
        assertEquals(200,rule("trigger: KILL\naction: GROWTH\nduration-ticks: 200\n").parameters().durationTicks());
    }
    @Test void repeatOnlyAllowsProjectileCastAndRejectsInvalidNumbers(){
        assertThrows(IllegalArgumentException.class,()->rule("trigger: CAST\naction: REPEAT\n"));
        assertThrows(IllegalArgumentException.class,()->rule("trigger: HIT\naction: REPEAT\nskill-types: [projectile]\n"));
        assertThrows(IllegalArgumentException.class,()->rule("trigger: CAST\naction: REPEAT\nskill-types: [projectile]\nchance: .nan\n"));
        assertThrows(IllegalArgumentException.class,()->rule("trigger: HURT\naction: GUARD\n"));
    }
    @Test void displayClassifiesWithoutColorAndBossWins(){
        assertEquals(MechanismService.MobTier.BOSS,MechanismService.MobTier.classify("§c精英首领",List.of("精英"),List.of("首领")));
        assertEquals(MechanismService.MobTier.ELITE,MechanismService.MobTier.classify("&a精英 骷髅",List.of("精英"),List.of("首领")));
        assertEquals(MechanismService.MobTier.NORMAL,MechanismService.MobTier.classify("骷髅",List.of(""),List.of("")));
    }
}
