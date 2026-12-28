package cn.kr.skill.weapon;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.service.AttributePlusVariableService;
import org.bukkit.entity.Player;
import java.util.*;
import java.util.regex.Pattern;

/** Percent bonuses are summed once, then multiplied with the existing lore speed. */
final class AttackSpeedBonus {
    private static final String PATH = "weapon-attack-speed.";
    private static final Pattern AP = Pattern.compile("%(?:ap|attributeplus)_([^%]+)%", Pattern.CASE_INSENSITIVE);
    private static final Pattern NUMBER = Pattern.compile("[+-]?(?:[0-9]+(?:\\.[0-9]+)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?[%％]?");
    private final KrSkillPlugin plugin;
    AttackSpeedBonus(KrSkillPlugin plugin) { this.plugin = plugin; }

    double multiplier(Player player) {
        var config = plugin.getConfig();
        if (!config.getBoolean(PATH + "enabled", true)) return 1;
        List<String> sources = config.contains(PATH + "sources") ? config.getStringList(PATH + "sources") : List.of("%ap_gongsu:max%");
        Set<String> seen = new HashSet<>();
        java.math.BigDecimal sum = java.math.BigDecimal.ZERO;
        for (String source : sources) {
            var value = resolve(player, source.trim());
            if (value == null || !Double.isFinite(value.value()) || !seen.add(value.key())) continue;
            sum = sum.add(java.math.BigDecimal.valueOf(value.value()));
        }
        double cap = config.getDouble(PATH + "max-bonus-percent", 500);
        if (!Double.isFinite(cap) || cap < 0) cap = 500;
        sum = sum.min(java.math.BigDecimal.valueOf(cap)).max(java.math.BigDecimal.valueOf(-100));
        return Math.max(0, 1 + sum.doubleValue() / 100.0);
    }
    private AttributePlusVariableService.BonusValue resolve(Player player, String source) {
        if (source.isEmpty()) return null;
        var ap = AP.matcher(source);
        if (ap.matches()) {
            String name = ap.group(1).toLowerCase(Locale.ROOT), selector = "max";
            int colon = name.indexOf(':');
            if (colon >= 0) { selector = name.substring(colon + 1); name = name.substring(0, colon); }
            else for (String suffix : List.of("_max-zero", "_min-zero", "_max", "_min")) {
                if (name.endsWith(suffix)) { selector = suffix.substring(1); name = name.substring(0, name.length() - suffix.length()); break; }
            }
            if (!Set.of("max", "min", "max-zero", "min-zero").contains(selector)) return null;
            return AttributePlusVariableService.readCombatBonus(player, name, true, selector).orElse(null);
        }
        if (!source.contains("%")) return AttributePlusVariableService.readCombatBonus(player, source, false, "max").orElse(null);
        // Other PlaceholderAPI providers are supported as one numeric value.
        try {
            if (plugin.getServer() == null || plugin.getServer().getPluginManager() == null
                    || plugin.getServer().getPluginManager().getPlugin("PlaceholderAPI") == null) return null;
            Class<?> api = Class.forName("me.clip.placeholderapi.PlaceholderAPI");
            String resolved = WeaponDefinition.plain(String.valueOf(api.getMethod("setPlaceholders", Player.class, String.class).invoke(null, player, source))).trim();
            if (!NUMBER.matcher(resolved).matches()) return null;
            return new AttributePlusVariableService.BonusValue("placeholder:" + source.toLowerCase(Locale.ROOT),
                    Double.parseDouble(resolved.replace("%", "").replace("％", "")));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) { return null; }
    }
}
