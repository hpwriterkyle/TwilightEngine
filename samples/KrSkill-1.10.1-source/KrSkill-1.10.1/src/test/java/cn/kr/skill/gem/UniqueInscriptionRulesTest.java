package cn.kr.skill.gem;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class UniqueInscriptionRulesTest {
    YamlConfiguration config() {var c=new YamlConfiguration();c.set("x.mythic-item","UniqueX");c.set("x.targets",List.of(Map.of("job","mage","skill","blood","kind","active","mythic-skill","B")));return c;}
    @Test void preciseAllowlistAndEmptyConfiguration() {
        assertNull(new UniqueInscriptionRules(null).get("X"));var rules=new UniqueInscriptionRules(config());var x=rules.get("UniqueX");
        assertEquals("B",x.replacement("mage","blood",false));assertEquals("",x.replacement("other","blood",false));
        assertEquals("",x.replacement("mage","other",false));assertEquals("",x.replacement("mage","blood",true));assertNull(rules.get("NameOnly"));
    }
    @Test void rejectsMissingAndAmbiguousRules() {
        var empty=config();empty.set("x.targets",List.of());assertThrows(IllegalArgumentException.class,()->new UniqueInscriptionRules(empty));
        var c=config();c.set("x.targets",List.of(Map.of("job","mage","skill","blood","mythic-skill","B")));var invalid=c;assertThrows(IllegalArgumentException.class,()->new UniqueInscriptionRules(invalid));
    }
    @Test void rejectsDuplicateItemsAndTargets() {
        var c=config();c.set("y",c.getConfigurationSection("x").getValues(true));assertThrows(IllegalArgumentException.class,()->new UniqueInscriptionRules(c));
        var d=config();var targets=new ArrayList<>(d.getMapList("x.targets"));targets.add(targets.get(0));d.set("x.targets",targets);assertThrows(IllegalArgumentException.class,()->new UniqueInscriptionRules(d));
    }
    @Test void supportsMultipleExplicitTargetsAndDisabledEntries() {
        var c=config();c.set("x.targets",List.of(Map.of("job","mage","skill","blood","kind","active","mythic-skill","B"),Map.of("job","mage","skill","blood","kind","rage","mythic-skill","C")));
        assertEquals("C",new UniqueInscriptionRules(c).get("UniqueX").replacement("mage","blood",true));c.set("x.enabled",false);assertNull(new UniqueInscriptionRules(c).get("UniqueX"));
    }
}
