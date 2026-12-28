package cn.kr.apmm;
import org.bukkit.entity.LivingEntity;
import org.serverct.ersha.api.AttributeAPI;
import org.serverct.ersha.attribute.data.*;
import java.util.*;
/** Builds a private AP source graph; never registers a source on the actual caster. */
public final class SupportAttributes {
    private SupportAttributes() {}
    static HashMap<String, Number[]> baseValues(Map<String, Number[]> baseline, Set<String> excluded) {
        var values = new HashMap<String, Number[]>();
        baseline.forEach((key, range) -> values.put(key, excluded.contains(key) ? new Number[]{0d,0d} : range.clone()));
        return values;
    }
    public static AttributeData combine(LivingEntity caster, Map<String, Number[]> baseline, Set<String> excluded, List<String> lore) {
        AttributeData copy = new AttributeData(); copy.setSourceEntity(caster); copy.setCentral(new AttributeCentral(copy));
        HashMap<String, Number[]> base = baseValues(baseline, excluded);
        AttributeAPI.addSourceAttribute(copy, "KrDamageAP-base", base);
        AttributeAPI.addSourceAttribute(copy, "KrDamageAP-support", lore);
        return copy;
    }
}
