package cn.kr.skill.scroll;

import org.bukkit.Material;

public record ScrollTask(
        String id,
        String display,
        String skillId,
        ScrollTaskType type,
        String target,
        int amount,
        Material itemMaterial,
        String itemName,
        int requiredLevel
) {
    public String key(String scrollId) {
        return scrollId.toLowerCase(java.util.Locale.ROOT) + ":" + id.toLowerCase(java.util.Locale.ROOT);
    }
}
