package cn.kr.skill.combat;

import org.bukkit.entity.Player;
import org.serverct.ersha.AttributePlus;
import org.serverct.ersha.api.AttributeAPI;
import java.util.List;

final class AttributePlusStaminaAttributes implements StaminaAttributes {
    @Override public Names names(String currentId, String maximumId, String regenerationId) {
        // AP defaultKey maps ORIGINAL ATTRIBUTE NAMES -> configured names.
        // Only placeholderKey maps IDs such as jlnow / jlmax -> configured names.
        return StaminaAttributes.resolve(AttributePlus.INSTANCE.getAttributeManager().placeholderKey,
                currentId, maximumId, regenerationId);
    }
    @Override public boolean hasSource(Player player, String source) {
        var data = AttributeAPI.getAttrData(player);
        return data.containsSource(source) || (data.getPersistent() != null
                && data.getPersistent().getPersistentSource(source) != null);
    }
    @Override public double value(Player player, String attribute) {
        Number[] numbers = AttributeAPI.getAttrData(player).getAttributeValue(attribute);
        if (numbers == null || numbers.length == 0 || numbers[numbers.length - 1] == null) return 0;
        double result = numbers[numbers.length - 1].doubleValue();
        return Double.isFinite(result) ? Math.max(0, result) : 0;
    }
    @Override public void replaceSource(Player player, String source, List<String> attributes) {
        var data = AttributeAPI.getAttrData(player);
        // Migrate only our configured source from 1.1.8 persistence to the same
        // ordinary AP source mechanism used by the user's mana script.
        if (data.getPersistent() != null && data.getPersistent().getPersistentSource(source) != null)
            AttributeAPI.takePersistentSourceAttribute(data, source);
        AttributeAPI.addSourceAttribute(data, source, attributes);
        AttributeAPI.updateAttribute(player);
    }
}
