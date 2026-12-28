package cn.krstrengthen;

import cn.krstrengthen.config.*;
import cn.krstrengthen.service.*;
import github.saukiya.sxitem.data.expression.ExpressionManager;
import github.saukiya.sxitem.data.expression.impl.*;
import github.saukiya.sxitem.data.random.INode;
import github.saukiya.sxitem.data.random.nodes.SingletonNode;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.*;
import java.nio.file.*;
import java.util.*;

public final class QualityStrengtheningRegression {
    private static int checks;
    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
    private static YamlConfiguration defaults() throws Exception {
        return cn.krforge.ForgeConfiguration.compose(cn.krforge.ForgeConfiguration.bundled(
                name -> QualityStrengtheningRegression.class.getClassLoader().getResourceAsStream(name))).runtime();
    }
    private static PluginConfig loaded() throws Exception { return PluginConfig.load(defaults()); }
    private static void rejected(Runnable test, String text) {
        boolean rejected = false;
        try { test.run(); } catch (IllegalArgumentException ex) { rejected = ex.getMessage().contains(text); }
        check(rejected, "rejected with useful message: " + text);
    }
    public static void main(String[] args) throws Exception {
        matrix(); boundaries(); compatibility(); migration(); expressions();
        System.out.println("PASS " + checks + " quality strengthening checks");
    }

    private static void matrix() throws Exception {
        var config = loaded();
        var policy = config.strengtheningRoutes();
        for (String quality : List.of("平凡", "奥术", "以太", "染噬", "独特", "极品")) {
            var lore = new ArrayList<>(List.of("§7攻击力: 10", "&6品质：【" + quality + "】"));
            var original = List.copyOf(lore);
            for (int level = 0; level <= 30; level++) {
                String expected = quality.equals("极品") ? "colorless"
                        : quality.equals("独特") ? (level < 15 ? "mideum" : "high")
                        : level < 15 ? "primary" : "mideum";
                for (String id : List.of("primary", "mideum", "high", "colorless")) {
                    var decision = policy.validate(lore, level, config.stones().get(id), "强化系数");
                    boolean allowed = level < 30 && id.equals(expected);
                    check(decision.applicable(), "all ordinary materials checked");
                    check(decision.allowed() == allowed, quality + " +" + level + " / " + id);
                    if (allowed) {
                        check(decision.nextLevel() == level + 1, "exactly one level progression");
                        check(decision.requiredStoneId().equals(expected), "correct material requested");
                    } else check(!decision.error().isBlank(), "rejection explains route or level cap");
                }
            }
            check(lore.equals(original), "route validation never modifies equipment Lore");
        }
        var primary = config.stones().get("primary");
        check(!policy.validate(List.of(), 0, primary, "强化系数").allowed(), "missing quality blocked");
        check(!policy.validate(null, 0, primary, "强化系数").allowed(), "null Lore blocked");
        check(!policy.validate(List.of("未知品质"), 0, primary, "强化系数").allowed(), "unknown quality blocked");
        check(policy.validate(List.of("奥术", "以太"), 0, primary, "强化系数").allowed(), "multiple normal qualities remain usable");
        check(policy.validate(List.of("以太", "染噬"), 0, primary, "强化系数").allowed(), "ether plus corrupted markers remain usable");
        check(policy.validate(List.of("独特 极品"), 0, config.stones().get("colorless"), "强化系数").allowed() == !config.stones().get("colorless").hasChanceAt(0), "multiple route markers remain usable without conflict");
        check(policy.next(List.of("以太", "染噬"), 0).quality().equals("染噬"), "corrupted route wins mixed ether marker");
        check(policy.next(List.of("以太", "独特"), 0).quality().equals("独特"), "unique route wins mixed ether marker");
        check(policy.validate(List.of("奥术", "奥术"), 0, primary, "强化系数").allowed(), "duplicate same quality allowed");
        check(!policy.validate(List.of("平凡"), -1, primary, "强化系数").allowed(), "negative level blocked");
        check(!policy.validate(List.of("极品"), Integer.MAX_VALUE, primary, "强化系数").allowed(), "overflow level blocked");
        check(policy.materialId("§x§f§f§a§a§0§0无暇强化石").equals("high"), "hex-colored new spelling recognized");
        check(policy.materialId("&b无瑕强化石").equals("high"), "old spelling recognized");
        check(policy.materialId("§d强化石").equals("primary"), "colored regular stone recognized");
        check(policy.materialId("高级强化石") == null, "material names cannot accidentally substring-match");
        check(policy.materialId("纯净强化石").equals("mideum"), "pure stone does not match regular stone");
    }

    private static void boundaries() throws Exception {
        var config = loaded();
        var routes = config.strengtheningRoutes();
        check(routes.next(List.of("平凡"), 14).requiredStoneId().equals("primary"), "+14 -> +15 regular stone");
        check(routes.next(List.of("平凡"), 15).requiredStoneId().equals("mideum"), "+15 -> +16 pure stone");
        check(routes.next(List.of("独特"), 14).requiredStoneId().equals("mideum"), "unique +15 pure stone");
        check(routes.next(List.of("独特"), 15).requiredStoneId().equals("high"), "unique +16 flawless stone");
        check(routes.next(List.of("极品"), 29).requiredStoneId().equals("colorless"), "perfect +30 colorless stone");
        check(!routes.next(List.of("极品"), 30).allowed(), "+30 hard cap");
        var yaml = defaults();
        yaml.set("stones.primary.raise", 5);
        var raised = PluginConfig.load(yaml);
        check(raised.strengtheningRoutes().validate(List.of("平凡"), 13, raised.stones().get("primary"), "强化系数").nextLevel() == 15,
                "multi-level material cannot cross stage boundary");
        check(config.stones().get("primary").chanceAt(10) == 10.0, "existing regular stone chance preserved");
        check(!config.stones().get("primary").hasChanceAt(11), "missing chance never fabricated");
        check(config.stones().get("mideum").chanceAt(15) == 5.0, "existing pure stone chance preserved");
        check(config.stones().get("mideum").costAt(15) == 10000.0, "existing cost preserved");
        check(!config.stones().get("colorless").hasChanceAt(0), "new colorless balance deliberately unset");
        var error = StrengthenResult.detailedError("wrong material");
        check(error.type() == StrengthenResult.Type.ERROR && !error.consumeStone() && !error.consumeLucky()
                && !error.consumeEco() && error.equipment() == null, "route errors cannot charge or replace equipment");
        yaml = defaults();
        yaml.set("strengthening-routes.routes.normal.stages", List.of(Map.of("min-target", 2, "max-target", 30, "stone", "primary")));
        var invalid = yaml;
        rejected(() -> PluginConfig.load(invalid), "不连续");
        yaml = defaults();
        yaml.set("strengthening-routes.routes.perfect.stages", List.of(Map.of("min-target", 1, "max-target", 30, "stone", "missing")));
        var missing = yaml;
        rejected(() -> PluginConfig.load(missing), "材料无效");
    }

    private static void compatibility() throws Exception {
        var config = loaded();
        var routes = config.strengtheningRoutes();
        for (String id : List.of("scroll_1", "scroll_10", "scroll_20", "relic_scroll_1"))
            check(!routes.validate(List.of(), 0, config.stones().get(id), "强化系数").applicable(), "scroll remains compatible: " + id);
        check(!routes.validate(List.of(), 0, config.stones().get("relic"), "遗物强化倍率").applicable(), "relic route excluded");
        var yaml = defaults();
        yaml.set("strengthening-routes.enabled", false);
        var disabled = PluginConfig.load(yaml);
        check(!disabled.strengtheningRoutes().validate(List.of(), 0, disabled.stones().get("primary"), "强化系数").applicable(), "routes can be disabled");
        check(disabled.stones().get("primary").accepts(0), "legacy range still available");
        check(!disabled.stones().get("primary").accepts(11), "legacy max range unchanged");
        check(config.stones().get("scroll_20").scroll() && config.stones().get("scroll_20").raise() == 20, "scroll target unchanged");
        check(config.stones().get("relic").chanceAt(5) == 50.0, "relic balance unchanged");
    }

    private static void migration() throws Exception {
        Path dir = Files.createTempDirectory(Path.of("build"), "quality-migration-");
        Path file = dir.resolve("config.yml");
        var yaml = defaults();
        yaml.set("config-version", null);
        yaml.set("language", null);
        yaml.set("upgrade-settings", null);
        yaml.set("upgrade-stones", null);
        yaml.set("strengthening-routes", null);
        yaml.set("stones.colorless", null);
        yaml.set("stones.primary.success.0", 47.3);
        yaml.set("stones.primary.cost.0", 1234.0);
        yaml.set("settings.custom-admin-option", "keep me");
        yaml.save(file.toFile());
        String old = Files.readString(file);
        check(cn.krforge.ForgeConfiguration.initialize(dir.toFile(), name -> QualityStrengtheningRegression.class.getClassLoader().getResourceAsStream(name)), "old config upgrades");
        yaml = cn.krforge.ForgeConfiguration.load(dir.toFile()).runtime();
        var config = cn.krforge.ForgeConfiguration.load(dir.toFile()).strengthening();
        check(config.stones().get("primary").chanceAt(0) == 47.3, "administrator probability not overwritten");
        check(config.stones().get("primary").costAt(0) == 1234.0, "administrator cost not overwritten");
        check(yaml.getString("settings.custom-admin-option").equals("keep me"), "unrelated setting preserved");
        Path backup;try(var backups=Files.list(dir.resolve("migration-backup"))){backup=backups.findFirst().orElseThrow();}
        check(Files.readString(backup.resolve("config.yml")).equals(old), "exact pre-migration backup");
        check(config.strengtheningRoutes().next(List.of("极品"), 0).requiredStoneId().equals("colorless"), "migrated new material resolved");
        check(!cn.krforge.ForgeConfiguration.initialize(dir.toFile(), name -> QualityStrengtheningRegression.class.getClassLoader().getResourceAsStream(name)), "migration idempotent");
        var strengthFile=dir.resolve("strengthen.yml");
        yaml=YamlConfiguration.loadConfiguration(strengthFile.toFile());
        yaml.set("strengthening-routes.enabled", false);
        yaml.save(strengthFile.toFile());
        cn.krforge.ForgeConfiguration.initialize(dir.toFile(), name -> QualityStrengtheningRegression.class.getClassLoader().getResourceAsStream(name));
        check(!cn.krforge.ForgeConfiguration.load(dir.toFile()).runtime().getBoolean("strengthening-routes.enabled"), "user-disabled routes remain disabled");
        check(Files.readString(backup.resolve("config.yml")).equals(old), "backup never overwritten");
    }

    private static void expressions() {
        ExpressionManager.register(new LockStringExpression(), 'l');
        ExpressionManager.register(new CalculatorExpression(), 'c');
        Map<String, INode> local = new LinkedHashMap<>();
        local.put("16显示", new SingletonNode("&c+16"));
        local.put("16基数", new SingletonNode("1.65"));
        var locks = new LinkedHashMap<>(Map.of("强化系数", "15", "品质", "独特"));
        var before = new LinkedHashMap<>(locks);
        String template = "Name: <l:<l:强化系数>显示>\nLore: <c:10 * <l:<l:强化系数>基数>>";
        StrengtheningExpressions.validate(template, "强化系数", 16, local, Map.of(), locks);
        check(locks.equals(before), "preflight does not mutate source Lock");
        rejected(() -> StrengtheningExpressions.validate(template, "强化系数", 23, local, Map.of(), locks), "23显示");
        rejected(() -> StrengtheningExpressions.validate("<l:<l:强化系数>基数>", "强化系数", 23, local, Map.of(), locks), "23基数");
        local.put("23显示", new SingletonNode("&c+23"));
        local.put("23基数", new SingletonNode("NaN"));
        rejected(() -> StrengtheningExpressions.validate(template, "强化系数", 23, local, Map.of(), locks), "有效数值");
        local.put("23基数", new SingletonNode("2.05"));
        StrengtheningExpressions.validate(template, "强化系数", 23, local, Map.of(), locks);
        check(locks.equals(before), "configured future target supported without modifying old values");
        StrengtheningExpressions.validate("固定模板不依赖强化显示或倍率", "强化系数", 30, Map.of(), Map.of(), locks);
        check(true, "templates without level-specific expressions do not require unrelated keys");
    }
}
