package cn.kr.skill.config;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.model.SkillDefinition;
import cn.kr.skill.model.SkillMode;
import cn.kr.skill.model.PassiveCategory;
import cn.kr.skill.model.PassiveTrigger;
import cn.kr.skill.model.PotionEffectDefinition;
import cn.kr.skill.job.SkillFormula;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.io.File;

public final class SkillRegistry {
    private final KrSkillPlugin plugin;
    private final Map<String, java.util.List<cn.kr.skill.api.mechanism.MechanismRule>> mechanisms = new HashMap<>();
    public java.util.Map<String, java.util.List<cn.kr.skill.api.mechanism.MechanismRule>> mechanisms() { return java.util.Map.copyOf(mechanisms); }
    private final Map<String, SkillDefinition> skills = new HashMap<>();

    public SkillRegistry(KrSkillPlugin plugin) {
        this.plugin = plugin;
        load();
    }

    private void load() {
        ConfigurationSection section = plugin.getConfig().getConfigurationSection("skills");
        if (section != null) {
            for (String id : section.getKeys(false)) {
                ConfigurationSection skill = section.getConfigurationSection(id);
                if (skill != null) {
                    skills.put(normalize(id), parseSkill(id, skill));
                }
            }
        }

        // External files intentionally override an in-config skill with the same id.
        // Supported layouts:
        //   Skills/<group>.yml                  (skills: { SkillId: {...} })
        //   Skills/<group>/<file>.yml           (skills: { SkillId: {...} })
        //   Skills/<skill-id>/skill.yml         (legacy single-skill format)
        File skillsFolder = new File(plugin.getDataFolder(), "Skills");
        loadExternalFiles(skillsFolder);
    }

    private void loadExternalFiles(File folder) {
        File[] entries = folder.listFiles();
        if (entries == null) return;
        java.util.Arrays.sort(entries, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        for (File entry : entries) {
            if (entry.isDirectory()) {
                loadExternalFiles(entry);
                continue;
            }
            if (!entry.isFile() || !entry.getName().toLowerCase(Locale.ROOT).endsWith(".yml")) {
                continue;
            }
            loadExternalFile(entry);
        }
    }

    private void loadExternalFile(File file) {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection section = yaml.getConfigurationSection("skills");
        if (section != null) {
            for (String id : section.getKeys(false)) {
                ConfigurationSection skill = section.getConfigurationSection(id);
                if (skill != null) {
                    skills.put(normalize(id), parseSkill(id, skill));
                }
            }
            return;
        }

        // Backward-compatible single-skill file format. The folder name is the
        // fallback ID, while an explicit id: field still takes precedence.
        String fallback = file.getName().substring(0, file.getName().length() - 4);
        if (file.getName().equalsIgnoreCase("skill.yml") && file.getParentFile() != null) {
            fallback = file.getParentFile().getName();
        }
        String id = yaml.getString("id", fallback);
        if (yaml.contains("mode") || yaml.contains("mythic-skill") || yaml.contains("display")) {
            skills.put(normalize(id), parseSkill(id, yaml));
        }
    }

    private SkillDefinition parseSkill(String id, ConfigurationSection skill) {
        java.util.List<cn.kr.skill.api.mechanism.MechanismRule> rules = new java.util.ArrayList<>();
        var mechanism = skill.getConfigurationSection("mechanisms");
        if (mechanism != null) for (String key : mechanism.getKeys(false)) try {
            var config = mechanism.getConfigurationSection(key);
            if (config != null && config.getBoolean("enabled", true)) rules.add(cn.kr.skill.api.mechanism.MechanismRule.parse(id + ":" + key, config));
        } catch (IllegalArgumentException error) { plugin.getLogger().warning("Skill " + id + ".mechanisms." + key + ": " + error.getMessage()); }
        mechanisms.put(normalize(id), java.util.List.copyOf(rules));
        Material material = Material.matchMaterial(skill.getString("material", "BOOK"));
        if (material == null) {
            material = Material.BOOK;
        }
        return new SkillDefinition(
                id,
                skill.getString("display", id),
                SkillMode.valueOf(skill.getString("mode", "ACTIVE").toUpperCase(Locale.ROOT)),
                skill.getString("mythic-skill", id),
                material,
                skill.getStringList("lore"),
                skill.getString("main-hand-lore", ""),
                skill.getDouble("cooldown", 0.0D),
                skill.getInt("mana", 0),
                skill.getDouble("cast-time", 0.0D),
                skill.getDouble("passive-interval", 1.0D),
                PassiveTrigger.parse(skill.getString("passive-trigger")).orElse(null),
                skill.getDouble("passive-chance", PassiveTrigger.parse(skill.getString("passive-trigger")).orElse(null) == PassiveTrigger.WEAPONS ? 1.0D : 0.0D),
                skill.getStringList("attribute-lines"),
                passiveCategory(skill),
                potionEffects(skill),
                Math.max(0.0D, skill.getDouble("soul-cost", skill.getDouble("jinghun-cost", 0.0D))),
                summonMob(skill),
                summonRespawnSeconds(skill),
                skill.getBoolean("default", false),
                skill.contains("default"),
                cn.kr.skill.api.mechanism.SkillTypes.normalize(skill.getStringList("skill-types")),
                skill.getString("equipment-id", ""),
                skill.getInt("custom-model-data", -1),
                Math.max(1, skill.getInt("level", 1)),
                damageExpressions(skill),
                damageFormulas(skill),
                inscriptionType(skill)
        );
    }

    private String inscriptionType(ConfigurationSection skill) {
        String value = skill.getString("inscription-type", skill.getString("inscriptionType", ""));
        if (value == null || value.isBlank()) value = skill.getString("passive-type", skill.getString("passive-category", ""));
        return value == null ? "" : value.trim();
    }

    private List<String> damageExpressions(ConfigurationSection skill) {
        List<String> result = new ArrayList<>(java.util.Collections.nCopies(10, ""));
        for (int index = 0; index < result.size(); index++) {
            String key = index == 0 ? "damage" : "damage" + index;
            String expression = skill.getString(key, "");
            if (index == 0 && (expression == null || expression.isBlank())) expression = skill.getString("damage0", "");
            result.set(index, expression == null ? "" : expression.trim());
        }
        return java.util.Collections.unmodifiableList(result);
    }

    private List<SkillFormula> damageFormulas(ConfigurationSection skill) {
        List<SkillFormula> result = new ArrayList<>(java.util.Collections.nCopies(10, null));
        List<String> expressions = damageExpressions(skill);
        for (int index = 0; index < expressions.size(); index++) {
            String expression = expressions.get(index);
            if (expression.isBlank()) continue;
            try {
                result.set(index, SkillFormula.compile(expression));
            } catch (IllegalArgumentException error) {
                plugin.getLogger().warning("Skill " + skill.getName() + "." + (index == 0 ? "damage" : "damage" + index) + ": " + error.getMessage());
            }
        }
        return java.util.Collections.unmodifiableList(result);
    }

    private String summonMob(ConfigurationSection skill) {
        String value = skill.getString("summon-mob", skill.getString("summon-type", ""));
        ConfigurationSection summon = skill.getConfigurationSection("summon");
        if ((value == null || value.isBlank()) && summon != null) {
            value = summon.getString("mob", summon.getString("type", ""));
        }
        if ((value == null || value.isBlank()) && skill.isString("summon")) {
            value = skill.getString("summon", "");
        }
        return value == null ? "" : value.trim();
    }

    private double summonRespawnSeconds(ConfigurationSection skill) {
        ConfigurationSection summon = skill.getConfigurationSection("summon");
        double fallback = skill.getDouble("summon-respawn-seconds", 10.0D);
        return Math.max(0.0D, summon == null ? fallback : summon.getDouble("respawn-seconds", fallback));
    }

    private List<PotionEffectDefinition> potionEffects(ConfigurationSection skill) {
        ConfigurationSection section = skill.getConfigurationSection("potion-effects");
        if (section == null) {
            section = skill.getConfigurationSection("status-effects");
        }
        List<PotionEffectDefinition> result = new ArrayList<>();
        if (section != null) {
            for (String key : section.getKeys(false)) {
                ConfigurationSection effect = section.getConfigurationSection(key);
                String typeName = effect == null ? section.getString(key, key) : effect.getString("type", key);
                addPotionEffect(result, skill, effect, typeName);
            }
        }
        // Also accept a list of maps: potion-effects: [{type: SPEED, amplifier: 1}]
        for (Map<?, ?> map : skill.getMapList("potion-effects")) {
            String typeName = map.get("type") == null ? null : String.valueOf(map.get("type"));
            addPotionEffect(result, skill, map, typeName);
        }
        return List.copyOf(result);
    }

    private void addPotionEffect(List<PotionEffectDefinition> result, ConfigurationSection skill,
                                 ConfigurationSection effect, String typeName) {
        addPotionEffect(result, skill, effect == null ? Map.of() : effect.getValues(false), typeName);
    }

    private void addPotionEffect(List<PotionEffectDefinition> result, ConfigurationSection skill,
                                 Map<?, ?> effect, String typeName) {
        if (typeName == null) {
            return;
        }
        typeName = typeName.trim().toUpperCase(Locale.ROOT);
        if (typeName.startsWith("MINECRAFT:")) {
            typeName = typeName.substring("MINECRAFT:".length());
        }
        PotionEffectType type = Registry.EFFECT.get(NamespacedKey.minecraft(typeName.toLowerCase(Locale.ROOT)));
        if (type == null) {
            plugin.getLogger().warning("Unknown potion effect '" + typeName + "' in skill '" + skill.getName() + "'.");
            return;
        }
        int amplifier = intValue(effect.get("amplifier"), 0);
        double durationSeconds = doubleValue(effect.get("duration-seconds"), 4.0D);
        int durationTicks = (int) Math.max(1L, Math.round(durationSeconds * 20.0D));
        boolean ambient = booleanValue(effect.get("ambient"), false);
        boolean particles = booleanValue(effect.get("particles"), true);
        boolean icon = booleanValue(effect.get("icon"), true);
        result.add(new PotionEffectDefinition(type, amplifier, durationTicks, ambient, particles, icon));
    }

    private int intValue(Object value, int fallback) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return value == null ? fallback : Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private double doubleValue(Object value, double fallback) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        try {
            return value == null ? fallback : Double.parseDouble(String.valueOf(value));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private boolean booleanValue(Object value, boolean fallback) {
        return value == null ? fallback : value instanceof Boolean bool ? bool : Boolean.parseBoolean(String.valueOf(value));
    }

    private PassiveCategory passiveCategory(ConfigurationSection skill) {
        if (!"PASSIVE".equalsIgnoreCase(skill.getString("mode", "ACTIVE"))) {
            return PassiveCategory.ASSOCIATE;
        }
        String configured = skill.getString("passive-type",
                skill.getString("passive-category",
                        skill.getString("passive-slot", skill.getString("type", ""))));
        if (configured != null && !configured.isBlank()) {
            return PassiveCategory.parse(configured);
        }
        // Support the requested boolean-style options:
        // main: true / associate: true. Main wins if both are accidentally enabled.
        if (booleanOption(skill, "main") || "main".equalsIgnoreCase(skill.getString("main", ""))) {
            return PassiveCategory.MAIN;
        }
        if (booleanOption(skill, "associate") || "associate".equalsIgnoreCase(skill.getString("associate", ""))) {
            return PassiveCategory.ASSOCIATE;
        }
        return PassiveCategory.ASSOCIATE;
    }

    private boolean booleanOption(ConfigurationSection section, String key) {
        Object value = section.get(key);
        return value instanceof Boolean bool
                ? bool
                : value != null && Boolean.parseBoolean(String.valueOf(value));
    }

    public Optional<SkillDefinition> get(String id) {
        return Optional.ofNullable(skills.get(normalize(id)));
    }

    public Collection<SkillDefinition> all() {
        List<SkillDefinition> sorted = new ArrayList<>(skills.values());
        sorted.sort(Comparator.comparing(SkillDefinition::id, String.CASE_INSENSITIVE_ORDER));
        return sorted;
    }

    public boolean contains(String id) {
        return skills.containsKey(normalize(id));
    }

    private String normalize(String id) {
        return id == null ? "" : id.toLowerCase(Locale.ROOT);
    }
}
