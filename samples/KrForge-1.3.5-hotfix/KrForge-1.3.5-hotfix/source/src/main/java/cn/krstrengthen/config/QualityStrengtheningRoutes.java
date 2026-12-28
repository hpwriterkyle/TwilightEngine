package cn.krstrengthen.config;

import org.bukkit.ChatColor;
import org.bukkit.configuration.ConfigurationSection;
import java.util.*;

/** Routes use the target enhancement level and only visible equipment Lore. */
public final class QualityStrengtheningRoutes {
    public record Stage(int minTarget, int maxTarget, String stoneId) {}
    public record Route(List<String> qualities, List<Stage> stages) {}
    public record Decision(boolean applicable, String error, String quality, String requiredStoneId, int nextLevel) {
        public boolean allowed() { return error.isEmpty(); }
    }
    private final boolean enabled;
    private final String lockKey;
    private final List<Route> routes;
    private final Map<String, List<String>> materialNames;

    private QualityStrengtheningRoutes(boolean enabled, String lockKey, List<Route> routes,
                                      Map<String, List<String>> materialNames) {
        this.enabled = enabled;
        this.lockKey = lockKey;
        this.routes = List.copyOf(routes);
        this.materialNames = Map.copyOf(materialNames);
    }

    public static QualityStrengtheningRoutes load(ConfigurationSection section, Map<String, StoneRule> stones) {
        if (section == null || !section.getBoolean("enabled", true))
            return new QualityStrengtheningRoutes(false, "强化系数", List.of(), Map.of());
        String lockKey = section.getString("lock-key", "强化系数");
        List<Route> routes = new ArrayList<>();
        Set<String> known = new HashSet<>();
        ConfigurationSection groups = section.getConfigurationSection("routes");
        if (groups == null) throw new IllegalArgumentException("strengthening-routes.routes 不能为空");
        for (String id : groups.getKeys(false)) {
            ConfigurationSection group = groups.getConfigurationSection(id);
            if (group == null) throw new IllegalArgumentException("无效强化路线：" + id);
            List<String> qualities = group.getStringList("lore-contains").stream().map(QualityStrengtheningRoutes::plain).toList();
            if (qualities.isEmpty()) throw new IllegalArgumentException("强化路线必须配置 lore-contains：" + id);
            for (String quality : qualities)
                if (quality.isBlank() || !known.add(quality)) throw new IllegalArgumentException("空白或重复的强化品质：" + quality);
            List<Stage> stages = new ArrayList<>();
            int previous = 0;
            for (Map<?, ?> map : group.getMapList("stages")) {
                int min = integer(map.get("min-target")), max = integer(map.get("max-target"));
                String stone = Objects.toString(map.get("stone"), "");
                StoneRule rule = stones.get(stone);
                if (min != previous + 1 || max < min || rule == null || rule.scroll()
                    || (!rule.lockKey().isBlank() && !lockKey.equals(rule.lockKey())))
                    throw new IllegalArgumentException("强化路线阶段不连续或材料无效：" + id + " / " + stone);
                stages.add(new Stage(min, max, stone));
                previous = max;
            }
            if (stages.isEmpty()) throw new IllegalArgumentException("强化路线没有阶段：" + id);
            routes.add(new Route(qualities, List.copyOf(stages)));
        }
        Map<String, List<String>> names = new LinkedHashMap<>();
        ConfigurationSection aliases = section.getConfigurationSection("material-names");
        if (aliases != null) for (String id : aliases.getKeys(false)) {
            if (!stones.containsKey(id)) throw new IllegalArgumentException("强化材料别名指向未知配置：" + id);
            names.put(id, aliases.getStringList(id).stream().map(QualityStrengtheningRoutes::plain).toList());
        }
        return new QualityStrengtheningRoutes(true, lockKey, routes, names);
    }

    private static int integer(Object value) {
        try { return Integer.parseInt(Objects.toString(value, "")); }
        catch (NumberFormatException ex) { throw new IllegalArgumentException("强化路线目标等级必须是整数", ex); }
    }

    public static String plain(String value) {
        return ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&', Objects.toString(value, ""))).trim();
    }

    public boolean manages(StoneRule stone, String effectiveLockKey) {
        return enabled && !stone.scroll() && lockKey.equals(effectiveLockKey);
    }

    public String materialId(String displayName) {
        if (!enabled) return null;
        String name = plain(displayName);
        for (var entry : materialNames.entrySet()) if (entry.getValue().contains(name)) return entry.getKey();
        return null;
    }

    public Decision next(List<String> lore, int currentLevel) {
        if (!enabled) return new Decision(false, "", "", "", currentLevel);
        Set<String> found = new LinkedHashSet<>();
        if (lore != null) for (String line : lore) {
            String visible = plain(line);
            for (Route route : routes) for (String quality : route.qualities())
                if (visible.contains(quality)) found.add(quality);
        }
        if (found.isEmpty()) return reject("装备 Lore 中没有可识别的品质，无法选择强化路线", "", currentLevel);
        // Some legacy/SX-Item weapons retain more than one quality marker in Lore
        // (for example 以太 + 染噬). This is valid equipment state; choose the
        // strongest recognized route deterministically instead of blocking use.
        String quality = found.stream().max(java.util.Comparator.comparingInt(QualityStrengtheningRoutes::qualityPriority)).orElseThrow();
        if (currentLevel < 0) return reject("强化等级不能为负数", quality, currentLevel);
        Route route = routes.stream().filter(it -> it.qualities().contains(quality)).findFirst().orElseThrow();
        int max = route.stages().getLast().maxTarget();
        if (currentLevel >= max) return reject(quality + "品质已达到强化上限 +" + max, quality, currentLevel);
        int target = currentLevel + 1;
        Stage stage = route.stages().stream().filter(it -> target >= it.minTarget() && target <= it.maxTarget()).findFirst().orElseThrow();
        return new Decision(true, "", quality, stage.stoneId(), target);
    }

    public Decision validate(List<String> lore, int currentLevel, StoneRule stone, String effectiveLockKey) {
        if (!manages(stone, effectiveLockKey)) return new Decision(false, "", "", "", currentLevel);
        Decision next = next(lore, currentLevel);
        if (!next.allowed()) return next;
        if (!stone.id().equals(next.requiredStoneId()))
            return new Decision(true, next.quality() + "品质 +" + currentLevel + " → +" + next.nextLevel()
                    + " 需要「" + materialName(next.requiredStoneId()) + "」", next.quality(), next.requiredStoneId(), currentLevel);
        Route route = routes.stream().filter(it -> it.qualities().contains(next.quality())).findFirst().orElseThrow();
        Stage stage = route.stages().stream().filter(it -> it.stoneId().equals(next.requiredStoneId())
                && next.nextLevel() >= it.minTarget() && next.nextLevel() <= it.maxTarget()).findFirst().orElseThrow();
        int target = (int) Math.min(stage.maxTarget(), (long) currentLevel + stone.raise());
        return new Decision(true, "", next.quality(), next.requiredStoneId(), target);
    }

    public String materialName(String id) {
        List<String> names = materialNames.get(id);
        return names == null || names.isEmpty() ? id : names.getFirst();
    }

    private static int qualityPriority(String quality) {
        return switch (plain(quality)) {
            case "极品" -> 60;
            case "染噬" -> 50;
            case "独特" -> 40;
            case "以太" -> 30;
            case "奥术" -> 20;
            case "平凡" -> 10;
            default -> 0;
        };
    }

    private Decision reject(String error, String quality, int level) {
        return new Decision(true, error, quality, "", level);
    }
}
