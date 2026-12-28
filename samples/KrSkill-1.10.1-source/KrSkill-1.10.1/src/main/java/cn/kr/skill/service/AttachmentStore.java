package cn.kr.skill.service;

import java.util.*;

/** Mirrors AP's independent attacker/target accumulators, never sums independent thresholds. */
public final class AttachmentStore {
    public static final List<String> TYPES = List.of("fire", "ice", "lightning", "poison", "bleed", "aether", "chaos", "phase");
    private final Map<UUID, Map<String, Entry>> targets = new HashMap<>();
    private record Entry(String type, double value, double max, long expires, long cooldown, long active) { }
    public boolean update(UUID target, UUID owner, String type, double value, double max, long expires, long cooldown, long active) {
        type = normalizeType(type);
        if (target == null || owner == null || type == null || !Double.isFinite(value) || !Double.isFinite(max) || max <= 0) return false;
        var entries = targets.computeIfAbsent(target, id -> new HashMap<>());
        String key = owner + ":" + type;
        Entry old = entries.get(key);
        entries.put(key, new Entry(type, Math.max(0, Math.min(value, max)), max, expires, cooldown,
                active > 0 ? active : old == null ? 0 : old.active));
        return true;
    }
    /** Accept API IDs and the display names used by AP element/ailment scripts. */
    public static String normalizeType(String value) {
        if (value == null) return null;
        String name = value.replaceAll("(?i)[§&][0-9a-fk-orx]", "").trim().toLowerCase(Locale.ROOT);
        name = name.replace("元素-", "").replace("异常-", "");
        return switch (name) {
            case "fire", "火", "火焰", "火元素", "火焰伤害", "火元素伤害", "点燃" -> "fire";
            case "ice", "frost", "冰", "冰冻", "冰元素", "冰元素伤害", "冰冻伤害", "冻结" -> "ice";
            case "lightning", "雷", "雷电", "闪电", "雷元素", "雷元素伤害", "闪电伤害", "感电" -> "lightning";
            case "poison", "毒", "毒性", "毒素", "中毒", "中毒伤害", "毒素伤害" -> "poison";
            case "bleed", "流血", "流血伤害", "出血" -> "bleed";
            case "aether", "以太", "以太伤害" -> "aether";
            case "chaos", "混沌", "混沌伤害" -> "chaos";
            case "phase", "虚化", "虚化伤害" -> "phase";
            default -> null;
        };
    }
    public List<Map<String, Object>> snapshot(UUID target, long now) {
        var entries = targets.get(target);
        if (entries == null) return List.of();
        List<Map<String, Object>> result = new ArrayList<>();
        for (String type : TYPES) {
            Entry best = null;
            long active = 0, cooldown = 0;
            for (Entry e : entries.values()) if (e.type.equals(type)) {
                active = Math.max(active, e.active);
                cooldown = Math.max(cooldown, e.cooldown);
                if (e.expires > now && e.value > 0 && (best == null || e.value / e.max > best.value / best.max)) best = e;
            }
            if (best == null && active <= now && cooldown <= now) continue;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", type); row.put("value", best == null ? 0 : best.value); row.put("max", best == null ? 500 : best.max);
            row.put("expiresMs", best == null ? 0 : best.expires - now);
            row.put("activeMs", Math.max(0, active - now)); row.put("cooldownMs", Math.max(0, cooldown - now));
            result.add(row);
        }
        return result;
    }
    public void prune(long now) {
        targets.values().forEach(entries -> entries.values().removeIf(e -> Math.max(e.expires, Math.max(e.cooldown, e.active)) <= now));
        targets.values().removeIf(Map::isEmpty);
    }
    public void remove(UUID id) { targets.remove(id); targets.values().forEach(entries -> entries.keySet().removeIf(key -> key.startsWith(id + ":"))); }
    public void clear() { targets.clear(); }
}
