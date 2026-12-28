package cn.krforge;

import cn.krstrengthen.config.PluginConfig;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.Function;

/** Four files on disk; one validated runtime snapshot for migrated feature implementations. */
public final class ForgeConfiguration {
    public static final List<String> FILES = List.of("config.yml", "reforge.yml", "strengthen.yml", "inherit.yml");
    private static final List<String> REFORGE_KEYS = List.of("reforge-settings", "reforge", "equip-slot", "stone-slot", "result-slot");
    private static final List<String> STRENGTHEN_KEYS = List.of("settings", "economy", "slots", "strengthening-routes", "stones", "lucky-stones", "gui");
    public record Snapshot(YamlConfiguration runtime, YamlConfiguration upgrade, YamlConfiguration language,
                           PluginConfig strengthening) {}
    private ForgeConfiguration() {}

    public static Map<String, YamlConfiguration> bundled(Function<String, InputStream> resources) throws Exception {
        Map<String, YamlConfiguration> result = new LinkedHashMap<>();
        for (String name : FILES) {
            try (InputStream stream = resources.apply(name)) {
                if (stream == null) throw new IOException("缺少随附配置 " + name);
                var config = new YamlConfiguration();
                try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) { config.load(reader); }
                result.put(name, config);
            }
        }
        return result;
    }

    private static YamlConfiguration read(Path file) throws Exception {
        var config = new YamlConfiguration();
        try { config.load(file.toFile()); }
        catch (Exception ex) { throw new IOException(file.getFileName() + "：" + ex.getMessage(), ex); }
        return config;
    }

    private static YamlConfiguration optional(Path file) throws Exception {
        return Files.exists(file) ? read(file) : new YamlConfiguration();
    }

    public static Snapshot load(File directory) throws Exception {
        Map<String, YamlConfiguration> documents = new LinkedHashMap<>();
        for (String name : FILES) documents.put(name, read(directory.toPath().resolve(name)));
        return compose(documents);
    }

    public static Snapshot compose(Map<String, YamlConfiguration> documents) {
        for (String name : FILES) if (!documents.containsKey(name)) throw new IllegalArgumentException("缺少配置 " + name);
        var global = documents.get("config.yml");
        for (String key : REFORGE_KEYS) if (global.contains(key)) throw new IllegalArgumentException(key + " 请放在 reforge.yml");
        for (String key : STRENGTHEN_KEYS) if (global.contains(key)) throw new IllegalArgumentException(key + " 请放在 strengthen.yml");
        if (global.contains("messages")) throw new IllegalArgumentException("messages 请移到 config.yml 的 language.strengthen");
        var runtime = copy(global);
        overlay(runtime, documents.get("reforge.yml"));
        overlay(runtime, documents.get("strengthen.yml"));
        var inherit = documents.get("inherit.yml");
        for (String name : List.of("inherit-item", "relic-inherit-item")) {
            String value = inherit.getString(name);
            if (value == null || value.isBlank()) throw new IllegalArgumentException("inherit.yml 缺少 " + name);
            runtime.set("forge." + name, value);
        }
        replace(global, "language.strengthen", runtime, "messages");
        var language = new YamlConfiguration();
        var text = global.getConfigurationSection("language.reforge");
        if (text != null) overlay(language, text);
        var upgrade = new YamlConfiguration();
        replace(documents.get("strengthen.yml"), "upgrade-settings", upgrade, "settings");
        replace(documents.get("strengthen.yml"), "upgrade-stones", upgrade, "upgrade-stones");
        return new Snapshot(runtime, upgrade, language, PluginConfig.load(runtime, upgrade));
    }

    /** First split is backed up and staged before any active file changes. Config marker is committed last. */
    public static boolean initialize(File directory, Function<String, InputStream> resources) throws Exception {
        Path folder = directory.toPath();
        var legacy = read(folder.resolve("config.yml"));
        if (legacy.getInt("config-version", 0) >= 2) { load(directory); return false; }
        var defaults = bundled(resources);
        Map<String, YamlConfiguration> result = split(legacy,
                optional(folder.resolve("lang.yml")), optional(folder.resolve("upgrade-stones.yml")), defaults);
        // An already prepared independent feature file has priority over legacy values.
        for (String name : List.of("reforge.yml", "strengthen.yml", "inherit.yml")) {
            if (Files.exists(folder.resolve(name))) overlayRoots(result.get(name), read(folder.resolve(name)));
        }
        compose(result); // semantic errors must not modify any active file
        List<String> originals = new ArrayList<>(FILES);
        originals.addAll(List.of("lang.yml", "upgrade-stones.yml"));
        Path backup = folder.resolve("migration-backup").resolve("config-split-" + UUID.randomUUID());
        Files.createDirectories(backup.resolve("pending"));
        Set<String> existed = new HashSet<>();
        for (String name : originals) if (Files.exists(folder.resolve(name))) {
            Files.copy(folder.resolve(name), backup.resolve(name));
            existed.add(name);
        }
        for (var entry : result.entrySet()) entry.getValue().save(backup.resolve("pending").resolve(entry.getKey()).toFile());
        try {
            for (String name : List.of("reforge.yml", "strengthen.yml", "inherit.yml", "config.yml"))
                Files.copy(backup.resolve("pending").resolve(name), folder.resolve(name), StandardCopyOption.REPLACE_EXISTING);
            // Retired files are already preserved byte-for-byte in the migration backup.
            for (String name : List.of("lang.yml", "upgrade-stones.yml")) Files.deleteIfExists(folder.resolve(name));
            Files.writeString(folder.resolve("config-files-migration.txt"),
                    "配置已拆分：config.yml / reforge.yml / strengthen.yml / inherit.yml\n"
                    + "原文件备份：" + backup.toAbsolutePath() + "\n"
                    + "lang.yml 已合并到 config.yml 的 language.reforge。\n"
                    + "upgrade-stones.yml 已合并到 strengthen.yml 的 upgrade-settings / upgrade-stones。\n",
                    StandardCharsets.UTF_8);
        } catch (IOException ex) {
            for (String name : originals) {
                try {
                    if (existed.contains(name)) Files.copy(backup.resolve(name), folder.resolve(name), StandardCopyOption.REPLACE_EXISTING);
                    else Files.deleteIfExists(folder.resolve(name));
                } catch (IOException rollback) { ex.addSuppressed(rollback); }
            }
            throw ex;
        }
        return true;
    }

    public static Map<String, YamlConfiguration> split(YamlConfiguration old, YamlConfiguration oldLanguage,
                                                       YamlConfiguration oldUpgrade,
                                                       Map<String, YamlConfiguration> defaults) {
        var global = copy(defaults.get("config.yml"));
        overlay(global, old);
        for (String key : REFORGE_KEYS) global.set(key, null);
        for (String key : STRENGTHEN_KEYS) global.set(key, null);
        global.set("messages", null);
        for (String key : List.of("lock-item", "inherit-item", "relic-inherit-item")) global.set("forge." + key, null);
        var forge = global.getConfigurationSection("forge");
        if (forge != null && forge.getKeys(false).isEmpty()) global.set("forge", null);
        if (!oldLanguage.getKeys(false).isEmpty()) overlayAt(global, "language.reforge", oldLanguage);
        var messages = old.getConfigurationSection("messages");
        if (messages != null) overlayAt(global, "language.strengthen", messages);
        global.set("config-version", 2);
        var reforge = copy(defaults.get("reforge.yml"));
        for (String key : REFORGE_KEYS) if (old.contains(key)) replace(old, key, reforge, key);
        if (old.contains("forge.lock-item")) replace(old, "forge.lock-item", reforge, "forge.lock-item");
        var strengthen = copy(defaults.get("strengthen.yml"));
        for (String key : STRENGTHEN_KEYS) if (old.contains(key)) replace(old, key, strengthen, key);
        // The 1.2.0 route migration added these only when absent. Preserve the same upgrade behavior.
        for (String key : List.of("strengthening-routes", "stones.colorless"))
            if (!strengthen.contains(key)) replace(defaults.get("strengthen.yml"), key, strengthen, key);
        if (oldUpgrade.contains("settings")) replace(oldUpgrade, "settings", strengthen, "upgrade-settings");
        if (oldUpgrade.contains("upgrade-stones")) replace(oldUpgrade, "upgrade-stones", strengthen, "upgrade-stones");
        var inherit = copy(defaults.get("inherit.yml"));
        for (String key : List.of("inherit-item", "relic-inherit-item"))
            if (old.contains("forge." + key)) replace(old, "forge." + key, inherit, key);
        var result = new LinkedHashMap<String, YamlConfiguration>();
        result.put("config.yml", global);
        result.put("reforge.yml", reforge);
        result.put("strengthen.yml", strengthen);
        result.put("inherit.yml", inherit);
        return result;
    }

    private static YamlConfiguration copy(ConfigurationSection source) {
        var result = new YamlConfiguration();
        overlay(result, source);
        return result;
    }
    private static void overlayRoots(ConfigurationSection target, ConfigurationSection source) {
        for (String key : source.getKeys(false)) replace(source, key, target, key);
    }
    private static void overlay(ConfigurationSection target, ConfigurationSection source) {
        for (String key : source.getKeys(false)) {
            Object value = source.get(key);
            if (value instanceof ConfigurationSection child) {
                var section = target.getConfigurationSection(key);
                if (section == null) section = target.createSection(key);
                if (child.getKeys(false).isEmpty()) target.createSection(key);
                else overlay(section, child);
            } else target.set(key, value);
        }
    }
    private static void overlayAt(ConfigurationSection target, String path, ConfigurationSection source) {
        var section = target.getConfigurationSection(path);
        if (section == null) section = target.createSection(path);
        overlay(section, source);
    }
    private static void replace(ConfigurationSection source, String from, ConfigurationSection target, String to) {
        Object value = source.get(from);
        target.set(to, null);
        if (value instanceof ConfigurationSection section) overlay(target.createSection(to), section);
        else if (value != null) target.set(to, value);
    }
}
