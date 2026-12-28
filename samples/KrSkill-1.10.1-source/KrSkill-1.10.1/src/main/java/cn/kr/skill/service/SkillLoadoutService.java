package cn.kr.skill.service;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.KrRogueGuard;
import cn.kr.skill.model.*;
import org.bukkit.entity.Player;
import java.util.*;

/** One authoritative assignment per physical trigger, shared by all active skill sources. */
public final class SkillLoadoutService {
    private final KrSkillPlugin plugin;
    public SkillLoadoutService(KrSkillPlugin plugin) { this.plugin = plugin; }
    public List<SkillDefinition> available(Player player, SkillSource source) {
        Set<String> ids = source == SkillSource.LEARNED
                ? plugin.data().get(player.getUniqueId()).learnedSkills() : EquipmentSkillScanner.scan(plugin, player);
        return ids.stream().map(id -> plugin.skills().get(id).orElse(null)).filter(Objects::nonNull)
                .filter(skill -> skill.mode() == SkillMode.ACTIVE).distinct().sorted(Comparator.comparing(SkillDefinition::id)).toList();
    }
    public boolean bind(Player player, SkillSource source, String id, SkillTrigger trigger) {
        if (!allowed(player, trigger) || available(player, source).stream().noneMatch(skill -> skill.id().equalsIgnoreCase(id))) return false;
        String actual = plugin.skills().get(id).orElseThrow().id();
        plugin.data().get(player.getUniqueId()).bind(source, trigger, actual);
        plugin.data().save(player.getUniqueId()); return true;
    }
    public boolean unbind(Player player, SkillTrigger trigger) {
        if (!allowed(player, trigger)) return false;
        var data = plugin.data().get(player.getUniqueId());
        data.jobUnbind(trigger);
        data.clearGemBinding(trigger);
        for (SkillSource source : SkillSource.values()) data.unbind(source, trigger);
        plugin.data().save(player.getUniqueId()); return true;
    }
    private boolean allowed(Player player, SkillTrigger trigger) {
        return trigger != null && trigger.isBindable() && player.hasPermission("krskill.use") && !KrRogueGuard.blocked(player) && !player.isDead();
    }
}
