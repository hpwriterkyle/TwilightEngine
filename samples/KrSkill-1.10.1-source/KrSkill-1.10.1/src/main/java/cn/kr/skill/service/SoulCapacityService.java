package cn.kr.skill.service;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.model.PassiveCategory;
import cn.kr.skill.model.SkillDefinition;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class SoulCapacityService {
    private static final Pattern NUMBER = Pattern.compile("[-+]?(?:\\d+\\.?\\d*|\\.\\d+)");
    private final KrSkillPlugin plugin;

    public SoulCapacityService(KrSkillPlugin plugin) {
        this.plugin = plugin;
    }

    public SoulUsage usage(Player player, String targetSlot, SkillDefinition candidate) {
        double capacity = Math.max(0.0D, value(player, "passive.soul.capacity-placeholder", "%ap_jinghun:max%"));
        double efficiency = Math.max(0.0D, value(player, "passive.soul.efficiency-placeholder", "%ap_jinghunxiaoneng:max%"));
        double factor = Math.max(0.0D, 1.0D - efficiency / 100.0D);
        double used = 0.0D;
        var data = plugin.data().get(player.getUniqueId());
        for (int index = 0; index < 4; index++) used += slotCost(data.associatePassive(index), "associate-" + index, targetSlot, candidate, factor);
        for (int index = 0; index < 6; index++) used += slotCost(data.soulPassive(index), "soul-" + index, targetSlot, candidate, factor);
        double candidateCost = candidate == null ? 0.0D : candidate.soulCost() * factor;
        return new SoulUsage(capacity, efficiency, used, candidateCost);
    }

    private double slotCost(String skillId, String slot, String targetSlot, SkillDefinition candidate, double factor) {
        if (skillId == null || slot.equalsIgnoreCase(targetSlot)
                || (candidate != null && skillId.equalsIgnoreCase(candidate.id()))) return 0.0D;
        SkillDefinition equipped = plugin.skills().get(skillId).orElse(null);
        return equipped != null
                && (equipped.passiveCategory() == PassiveCategory.SOUL
                || (equipped.passiveCategory() == PassiveCategory.ASSOCIATE && equipped.soulCost() > 0.0D))
                ? equipped.soulCost() * factor : 0.0D;
    }

    public String format(double value) {
        if (value == Math.rint(value)) return String.valueOf((long) value);
        return String.format(Locale.ROOT, "%.2f", value).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    private double value(Player player, String path, String fallback) {
        String placeholder = plugin.getConfig().getString(path, fallback);
        if (placeholder == null || placeholder.isBlank()) return 0.0D;
        String resolved = AttributePlusVariableService.resolveVariables(player,
                placeholder.replace("%attributeplus_", "%ap_"));
        if (plugin.getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            try {
                Class<?> api = Class.forName("me.clip.placeholderapi.PlaceholderAPI");
                Method method = api.getMethod("setPlaceholders", Player.class, String.class);
                resolved = String.valueOf(method.invoke(null, player, resolved));
            } catch (ReflectiveOperationException ignored) {
            }
        }
        Matcher matcher = NUMBER.matcher(resolved);
        if (!matcher.find()) return 0.0D;
        try {
            return Double.parseDouble(matcher.group());
        } catch (NumberFormatException ignored) {
            return 0.0D;
        }
    }

    public record SoulUsage(double capacity, double efficiencyPercent, double used, double candidateCost) {
        private static final double EPSILON = 0.000001D;
        public double totalAfterInstall() { return used + candidateCost; }
        public double remainingAfterInstall() { return Math.max(0.0D, capacity - totalAfterInstall()); }
        public boolean canInstall() { return totalAfterInstall() <= capacity + EPSILON; }
    }
}
