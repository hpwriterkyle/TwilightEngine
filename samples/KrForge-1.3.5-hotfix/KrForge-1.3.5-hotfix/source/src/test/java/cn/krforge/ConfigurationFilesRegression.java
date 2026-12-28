package cn.krforge;

import org.bukkit.configuration.file.YamlConfiguration;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.Function;

public final class ConfigurationFilesRegression {
    private static int checks;
    private static final Function<String, InputStream> RESOURCES = name -> ConfigurationFilesRegression.class.getClassLoader().getResourceAsStream(name);
    private static void check(boolean ok, String message) { checks++; if (!ok) throw new AssertionError(message); }
    private static YamlConfiguration legacy(String name) throws Exception {
        var config = new YamlConfiguration();
        config.load(Path.of("src/test/resources/legacy-1.2.0", name).toFile());
        return config;
    }
    private static Path directory() throws Exception { return Files.createTempDirectory(Path.of("build"), "split-config-"); }
    private static void saveDefaults(Path directory) throws Exception {
        for (var entry : ForgeConfiguration.bundled(RESOURCES).entrySet()) entry.getValue().save(directory.resolve(entry.getKey()).toFile());
    }
    private static Path backup(Path directory) throws Exception {
        try (var dirs = Files.list(directory.resolve("migration-backup"))) { return dirs.findFirst().orElseThrow(); }
    }
    private static void rejects(CheckedAction action, String message) {
        boolean rejected = false;
        try { action.run(); } catch (Exception ex) { rejected = ex.getMessage().contains(message); }
        check(rejected, "rejects: " + message);
    }
    private interface CheckedAction { void run() throws Exception; }
    public static void main(String[] args) throws Exception {
        ownership(); migrate(); priority(); invalidFiles(); liveEdits();
        System.out.println("PASS " + checks + " split configuration checks");
    }

    private static void ownership() throws Exception {
        var docs = ForgeConfiguration.bundled(RESOURCES);
        var global = docs.get("config.yml");
        check(global.getInt("config-version") == 2, "schema version saved only in main config");
        for (String key : List.of("reforge", "reforge-settings", "settings", "stones", "gui", "messages", "strengthening-routes", "upgrade-stones"))
            check(!global.contains(key), "main config has no feature data: " + key);
        check(global.contains("language.reforge.reforged"), "reforge language belongs to global config");
        check(global.contains("language.strengthen.success"), "strengthen language belongs to global config");
        check(global.contains("keep-lore-sections.宝石"), "shared Lore retention remains global");
        check(global.getBoolean("forge.operation-log"), "shared logging remains global");
        check(docs.get("reforge.yml").getConfigurationSection("reforge").getKeys(false).size() >= 25, "all reforge materials migrated");
        check(docs.get("reforge.yml").contains("forge.lock-item"), "lock material belongs to reforge config");
        check(docs.get("strengthen.yml").contains("upgrade-stones.level_1"), "upgrade stones folded into strengthen config");
        check(docs.get("strengthen.yml").contains("strengthening-routes.routes.unique"), "quality routes belong to strengthen config");
        check(docs.get("inherit.yml").getString("inherit-item").equals("强化继承石"), "inherit material has its own file");
        var runtime = ForgeConfiguration.compose(docs);
        check(runtime.upgrade().getString("settings.level-range-key").equals("等级区间"), "legacy upgrade API reads new file");
        check(runtime.strengthening().message("success").contains("强化成功"), "strength language still resolves");
        check(runtime.language().getString("reforged").contains("重铸结果"), "reforge language still resolves");
    }

    private static void migrate() throws Exception {
        Path dir = directory();
        var config = legacy("config.yml");
        config.set("stones.primary.success.0", 47.3);
        config.set("stones.primary.cost.0", 1234.0);
        config.set("stones.primary.success.1", 0.0);
        config.set("stones.primary.cost.1", 0.0);
        config.set("reforge.魔力余烬.custom-marker", "preserve custom rule");
        config.set("forge.lock-item", "自定义锁定石");
        config.set("forge.inherit-item", "自定义继承石");
        config.set("forge.relic-inherit-item", "自定义遗物继承石");
        config.set("forge.operation-log", false);
        config.set("messages", null);
        config.set("messages.success", "自定义强化成功 {level}");
        config.set("debug", true);
        config.save(dir.resolve("config.yml").toFile());
        var language = legacy("lang.yml"); language.set("reforged", "自定义重铸成功"); language.save(dir.resolve("lang.yml").toFile());
        var upgrade = legacy("upgrade-stones.yml"); upgrade.set("settings.level-range-key", "自定义等级");
        upgrade.set("upgrade-stones.level_1.amount", 3); upgrade.save(dir.resolve("upgrade-stones.yml").toFile());
        Map<String, String> raw = new LinkedHashMap<>();
        for (String name : List.of("config.yml", "lang.yml", "upgrade-stones.yml")) raw.put(name, Files.readString(dir.resolve(name)));
        check(ForgeConfiguration.initialize(dir.toFile(), RESOURCES), "legacy migration performed");
        var loaded = ForgeConfiguration.load(dir.toFile());
        check(loaded.strengthening().stones().get("primary").chanceAt(0) == 47.3, "custom chance preserved");
        check(loaded.strengthening().stones().get("primary").costAt(0) == 1234.0, "custom price preserved");
        check(loaded.strengthening().stones().get("primary").chanceAt(1) == 0.0, "explicit zero chance preserved");
        check(loaded.strengthening().stones().get("primary").costAt(1) == 0.0, "explicit zero price preserved");
        check(loaded.runtime().getString("reforge.魔力余烬.custom-marker").equals("preserve custom rule"), "custom reforge field preserved");
        check(loaded.runtime().getString("forge.lock-item").equals("自定义锁定石"), "custom lock material preserved");
        check(loaded.runtime().getString("forge.inherit-item").equals("自定义继承石"), "custom inherit material preserved");
        check(loaded.runtime().getString("forge.relic-inherit-item").equals("自定义遗物继承石"), "custom relic inherit material preserved");
        check(!loaded.runtime().getBoolean("forge.operation-log"), "logging setting remains false");
        check(loaded.runtime().getBoolean("debug"), "debug setting preserved");
        check(loaded.strengthening().message("success").contains("自定义强化成功"), "custom strength language migrated");
        check(loaded.strengthening().message("put-equipment").contains("请放入"), "partial legacy language inherits bundled text without losing edits");
        check(loaded.language().getString("reforged").equals("自定义重铸成功"), "legacy language migrated");
        check(loaded.upgrade().getString("settings.level-range-key").equals("自定义等级"), "custom upgrade key migrated");
        check(loaded.strengthening().upgradeStones().get("level_1").amount() == 3, "custom upgrade material migrated");
        check(!Files.exists(dir.resolve("lang.yml")) && !Files.exists(dir.resolve("upgrade-stones.yml")), "retired files removed from active config directory");
        Path backup = backup(dir);
        for (var entry : raw.entrySet()) check(Files.readString(backup.resolve(entry.getKey())).equals(entry.getValue()), "byte-exact backup: " + entry.getKey());
        var main = YamlConfiguration.loadConfiguration(dir.resolve("config.yml").toFile());
        check(!main.contains("stones") && !main.contains("reforge") && !main.contains("forge.inherit-item"), "feature rules removed from main after migration");
        Map<String, String> first = new HashMap<>();
        for (String name : ForgeConfiguration.FILES) first.put(name, Files.readString(dir.resolve(name)));
        check(!ForgeConfiguration.initialize(dir.toFile(), RESOURCES), "migration idempotent");
        for (var entry : first.entrySet()) check(Files.readString(dir.resolve(entry.getKey())).equals(entry.getValue()), "no config rewriting after migration: " + entry.getKey());
        try (var files = Files.list(dir.resolve("migration-backup"))) { check(files.count() == 1, "no repeated migration backup"); }
    }

    private static void priority() throws Exception {
        Path dir = directory();
        legacy("config.yml").save(dir.resolve("config.yml").toFile());
        var existing = ForgeConfiguration.bundled(RESOURCES).get("strengthen.yml");
        existing.set("stones.primary.success.0", 12.5);
        existing.set("strengthening-routes.enabled", false);
        existing.save(dir.resolve("strengthen.yml").toFile());
        ForgeConfiguration.initialize(dir.toFile(), RESOURCES);
        var loaded = ForgeConfiguration.load(dir.toFile());
        check(loaded.strengthening().stones().get("primary").chanceAt(0) == 12.5, "existing split feature file wins over legacy config");
        check(!loaded.runtime().getBoolean("strengthening-routes.enabled"), "disabled route in prepared feature file preserved");
        check(Files.exists(backup(dir).resolve("strengthen.yml")), "existing feature file also backed up");
        Path fresh = directory();
        var seed = ForgeConfiguration.bundled(RESOURCES).get("config.yml");
        seed.set("config-version", null);
        seed.save(fresh.resolve("config.yml").toFile());
        check(ForgeConfiguration.initialize(fresh.toFile(), RESOURCES), "fresh install expands all four files");
        for (String name : ForgeConfiguration.FILES) check(Files.exists(fresh.resolve(name)), "fresh file present: " + name);
        check(ForgeConfiguration.load(fresh.toFile()).runtime().contains("reforge.魔力余烬"), "fresh default rules available");
    }

    private static void invalidFiles() throws Exception {
        Path brokenLegacy = directory();
        Files.writeString(brokenLegacy.resolve("config.yml"), "stones: [invalid\n");
        String before = Files.readString(brokenLegacy.resolve("config.yml"));
        rejects(() -> ForgeConfiguration.initialize(brokenLegacy.toFile(), RESOURCES), "config.yml");
        check(Files.readString(brokenLegacy.resolve("config.yml")).equals(before), "bad legacy YAML not modified");
        check(!Files.exists(brokenLegacy.resolve("reforge.yml")), "bad legacy YAML creates no feature files");
        Path invalidRule = directory();
        var old = legacy("config.yml");old.set("strengthening-routes.routes.perfect.stages", List.of(Map.of("min-target", 1, "max-target", 30, "stone", "missing")));
        old.save(invalidRule.resolve("config.yml").toFile());
        rejects(() -> ForgeConfiguration.initialize(invalidRule.toFile(), RESOURCES), "材料无效");
        check(!Files.exists(invalidRule.resolve("migration-backup")), "semantic errors rejected before staging any file");
        for (String name : ForgeConfiguration.FILES) {
            Path dir = directory();saveDefaults(dir);
            Files.writeString(dir.resolve(name), "broken: [invalid\n");
            rejects(() -> ForgeConfiguration.load(dir.toFile()), name);
        }
        Path missing = directory();saveDefaults(missing);Files.delete(missing.resolve("inherit.yml"));
        rejects(() -> ForgeConfiguration.initialize(missing.toFile(), RESOURCES), "inherit.yml");
        check(!Files.exists(missing.resolve("inherit.yml")), "missing post-migration file not silently reset to defaults");
        Path wrongOwner = directory();saveDefaults(wrongOwner);
        var main = YamlConfiguration.loadConfiguration(wrongOwner.resolve("config.yml").toFile());
        main.set("stones.primary.name", "错误位置");main.save(wrongOwner.resolve("config.yml").toFile());
        rejects(() -> ForgeConfiguration.load(wrongOwner.toFile()), "strengthen.yml");
    }

    private static void liveEdits() throws Exception {
        Path dir = directory();saveDefaults(dir);
        var first = ForgeConfiguration.load(dir.toFile());
        var reforge = YamlConfiguration.loadConfiguration(dir.resolve("reforge.yml").toFile());
        reforge.set("reforge.魔力余烬", null);
        reforge.save(dir.resolve("reforge.yml").toFile());
        var strength = YamlConfiguration.loadConfiguration(dir.resolve("strengthen.yml").toFile());
        strength.set("stones.primary.success.0", 77.0);strength.save(dir.resolve("strengthen.yml").toFile());
        var inherit = YamlConfiguration.loadConfiguration(dir.resolve("inherit.yml").toFile());
        inherit.set("inherit-item", "第二个继承石");inherit.save(dir.resolve("inherit.yml").toFile());
        var main = YamlConfiguration.loadConfiguration(dir.resolve("config.yml").toFile());
        main.set("language.reforge.reforged", "重载后的消息");main.save(dir.resolve("config.yml").toFile());
        var next = ForgeConfiguration.load(dir.toFile());
        check(!next.runtime().contains("reforge.魔力余烬"), "removed reforge rule is not resurrected by main or defaults");
        check(next.strengthening().stones().get("primary").chanceAt(0) == 77.0, "strength edit takes effect on next snapshot");
        check(next.runtime().getString("forge.inherit-item").equals("第二个继承石"), "inherit edit takes effect on next snapshot");
        check(next.language().getString("reforged").equals("重载后的消息"), "global language reload takes effect");
        check(first.runtime().contains("reforge.魔力余烬") && first.strengthening().stones().get("primary").chanceAt(0) == 100.0, "new load never mutates active snapshot");
        Files.writeString(dir.resolve("strengthen.yml"), "broken: [invalid\n");
        rejects(() -> ForgeConfiguration.load(dir.toFile()), "strengthen.yml");
        check(first.runtime().contains("reforge.魔力余烬"), "failed reload leaves active snapshot usable");
    }
}
