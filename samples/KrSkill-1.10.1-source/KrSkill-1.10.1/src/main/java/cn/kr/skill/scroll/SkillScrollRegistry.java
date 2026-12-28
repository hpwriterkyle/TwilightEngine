package cn.kr.skill.scroll;

import cn.kr.skill.KrSkillPlugin;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.io.File;

public final class SkillScrollRegistry {
    private final KrSkillPlugin plugin;
    private final Map<String, SkillScrollDefinition> scrolls = new LinkedHashMap<>();

    public SkillScrollRegistry(KrSkillPlugin plugin) {
        this.plugin = plugin;
        load();
    }

    private void load() {
        ConfigurationSection root = plugin.getConfig().getConfigurationSection("scrolls.definitions");
        if (root != null) {
            for (String id : root.getKeys(false)) {
                ConfigurationSection section = root.getConfigurationSection(id);
                if (section != null) scrolls.put(normalize(id), parseScroll(id, section, null));
            }
        }
        File folder = new File(plugin.getDataFolder(), "scrolls");
        if (!folder.isDirectory() || folder.listFiles() == null) return;
        File[] files = folder.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (files == null) return;
        java.util.Arrays.sort(files, java.util.Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        for (File file : files) {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            String id = yaml.getString("id", file.getName().substring(0, file.getName().length() - 4));
            scrolls.put(normalize(id), parseScroll(id, yaml, file));
        }
    }

    private SkillScrollDefinition parseScroll(String id, ConfigurationSection section, File source) {
        Material icon = Material.matchMaterial(section.getString("icon", "ENCHANTED_BOOK"));
        if (icon == null) icon = Material.ENCHANTED_BOOK;
        List<ScrollTask> tasks = parseTasks(section.getConfigurationSection("tasks"));
        String taskFolder = section.getString("tasks-folder", id);
        if (source != null) {
            File sibling = new File(source.getParentFile(), taskFolder);
            if (!sibling.isDirectory()) sibling = new File(source.getParentFile(), source.getName().replaceFirst("\\.yml$", "") + File.separator + "tasks");
            if (sibling.isDirectory()) tasks.addAll(parseTaskFiles(sibling));
        }
        return new SkillScrollDefinition(id, section.getString("display", id), icon,
                Math.max(0, section.getInt("required-level", 0)), Collections.unmodifiableList(tasks));
    }

    private List<ScrollTask> parseTaskFiles(File folder) {
        List<ScrollTask> result = new ArrayList<>();
        File[] files = folder.listFiles();
        if (files == null) return result;
        java.util.Arrays.sort(files, java.util.Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        for (File file : files) {
            if (file.isDirectory()) {
                // A task may also be a folder: <scroll>/<order-task-id>/task.yml.
                File[] nested = file.listFiles((dir, name) -> name.equalsIgnoreCase("task.yml") || name.equalsIgnoreCase("config.yml"));
                if (nested != null && nested.length > 0) {
                    YamlConfiguration yaml = YamlConfiguration.loadConfiguration(nested[0]);
                    String id = yaml.getString("id", file.getName());
                    result.add(parseTask(id, yaml));
                }
                continue;
            }
            if (!file.getName().toLowerCase(Locale.ROOT).endsWith(".yml")) continue;
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            String id = yaml.getString("id", file.getName().substring(0, file.getName().length() - 4));
            result.add(parseTask(id, yaml));
        }
        return result;
    }

    private List<ScrollTask> parseTasks(ConfigurationSection taskSection) {
        List<ScrollTask> result = new ArrayList<>();
        if (taskSection == null) return result;
        for (String taskId : taskSection.getKeys(false)) {
            ConfigurationSection task = taskSection.getConfigurationSection(taskId);
            if (task != null) result.add(parseTask(taskId, task));
        }
        return result;
    }

    private ScrollTask parseTask(String taskId, ConfigurationSection task) {
        Material itemMaterial = Material.matchMaterial(task.getString("material", "PAPER"));
        if (itemMaterial == null) itemMaterial = Material.PAPER;
        ScrollTaskType type = ScrollTaskType.parse(task.getString("type", "ITEM"));
        return new ScrollTask(taskId, task.getString("display", taskId), task.getString("skill", ""), type,
                task.getString("target", ""), Math.max(1, task.getInt("amount", 1)), itemMaterial,
                task.getString("name", ""), Math.max(0, task.getInt("required-level", 0)));
    }

    public Optional<SkillScrollDefinition> get(String id) {
        return Optional.ofNullable(scrolls.get(normalize(id)));
    }

    public List<SkillScrollDefinition> all() {
        return List.copyOf(scrolls.values());
    }

    private String normalize(String id) {
        return id == null ? "" : id.trim().toLowerCase(Locale.ROOT);
    }
}
