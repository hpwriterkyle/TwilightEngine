package cn.kr.skill.gem;

import org.bukkit.configuration.ConfigurationSection;
import java.util.*;

/** Explicit item-to-skill allowlist. Matching never relies on display names or Lore. */
public final class UniqueInscriptionRules {
    public record Target(String job, String skill, String kind, String mythicSkill) {
        public boolean matches(String job, String skill, boolean rage) {
            return this.job.equals(job) && this.skill.equals(skill) && kind.equals(rage ? "rage" : "active");
        }
    }
    public record Definition(String id, String item, List<Target> targets) {
        public String replacement(String job, String skill, boolean rage) {
            return targets.stream().filter(t -> t.matches(job, skill, rage)).map(Target::mythicSkill).findFirst().orElse("");
        }
    }
    private final Map<String, Definition> items = new LinkedHashMap<>();
    public UniqueInscriptionRules(ConfigurationSection section) {
        if (section == null) return;
        for (String id : section.getKeys(false)) {
            var entry = section.getConfigurationSection(id);
            if (entry == null) throw new IllegalArgumentException("Invalid unique inscription: " + id);
            if (!entry.getBoolean("enabled", true)) continue;
            String item = entry.getString("mythic-item", "").trim();
            if (item.isEmpty() || items.containsKey(item)) throw new IllegalArgumentException("Missing/duplicate unique mythic-item: " + id);
            List<Target> targets = new ArrayList<>(); Set<List<String>> seen = new HashSet<>();
            for (var target : entry.getMapList("targets")) {
                String job = value(target, "job"), skill = value(target, "skill"), kind = value(target, "kind"), mm = value(target, "mythic-skill");
                if (job.isEmpty() || skill.isEmpty() || !Set.of("active", "rage").contains(kind) || mm.isEmpty()
                        || !seen.add(List.of(job, skill, kind))) throw new IllegalArgumentException("Invalid/duplicate unique target: " + id);
                targets.add(new Target(job, skill, kind, mm));
            }
            if (targets.isEmpty()) throw new IllegalArgumentException("Unique inscription has no targets: " + id);
            items.put(item, new Definition(id, item, List.copyOf(targets)));
        }
    }
    private static String value(Map<?, ?> values, String key) { Object value = values.get(key); return value instanceof String s ? s.trim() : ""; }
    public Definition get(String item) { return items.get(item); }
    public Set<String> itemIds() { return Collections.unmodifiableSet(items.keySet()); }
}
