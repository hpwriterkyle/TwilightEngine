package cn.kr.apmm;

import java.util.*;
import java.util.function.ToDoubleFunction;

/** Resolves comma-separated skill labels into additive percentage bonuses. */
final class DamageFlags {
    private DamageFlags() { }

    static Map<String, String> read(org.bukkit.configuration.ConfigurationSection config) {
        var section = config.getConfigurationSection("damage-flags");
        if (section == null) return Map.of();
        Map<String, String> result = new LinkedHashMap<>();
        for (String key : section.getKeys(false)) {
            String label = normalize(key);
            String attribute = section.getString(key, "").trim();
            if (!label.isEmpty() && !attribute.isEmpty()) result.put(label, attribute);
        }
        return Collections.unmodifiableMap(result);
    }

    static double multiplier(String rawFlags, Map<String, String> mappings,
                             ToDoubleFunction<String> attributeValue) {
        if (rawFlags == null || rawFlags.isBlank() || mappings.isEmpty()) return 1d;
        double bonus = 0;
        Set<String> seen = new HashSet<>();
        for (String token : rawFlags.split("[,，]")) {
            String label = normalize(token);
            if (label.isEmpty() || !seen.add(label)) continue;
            String attribute = mappings.get(label);
            if (attribute == null) continue;
            double value = attributeValue.applyAsDouble(attribute);
            if (Double.isFinite(value)) bonus += value;
        }
        double result = 1d + bonus / 100d;
        return Double.isFinite(result) ? Math.max(0d, result) : 1d;
    }

    static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
