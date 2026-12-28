package com.github.ginirohikocha.reforge.cache;

import com.github.ginirohikocha.reforge.ChaReforge;
import com.github.ginirohikocha.reforge.entity.LoreSectionRule;
import com.github.ginirohikocha.reforge.entity.Reforge;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ConfigCache {
    private static final Map<String, Reforge> REFORGES = new LinkedHashMap<String, Reforge>();
    private static final List<LoreSectionRule> KEEP_LORE_SECTIONS = new ArrayList<LoreSectionRule>();
    private static String equipSlot = "kr_reforge_equip_slot";
    private static String stoneSlot = "kr_reforge_stone_slot";
    private static String resultSlot = "kr_reforge_result_slot";

    private ConfigCache() {
    }

    public static void load() {
        FileConfiguration config = ChaReforge.getConfigYaml().getConfig();
        equipSlot = config.getString("equip-slot", equipSlot);
        stoneSlot = config.getString("stone-slot", stoneSlot);
        resultSlot = config.getString("result-slot", resultSlot);

        REFORGES.clear();
        ConfigurationSection root = config.getConfigurationSection("reforge");
        if (root != null) {
            for (String id : root.getKeys(false)) {
                ConfigurationSection section = root.getConfigurationSection(id);
                Reforge reforge = new Reforge();
                reforge.setId(id);
                if (section != null) {
                    reforge.setRandom(section.getStringList("random"));
                    reforge.setRandomOne(section.getStringList("random-one"));
                    reforge.setUnlockOne(section.getStringList("unlock-one"));
                    reforge.setFixed(readStringMap(section.getConfigurationSection("fixed")));
                    reforge.setFixedOne(readListMap(section.getConfigurationSection("fixed-one")));
                }
                REFORGES.put(id, reforge);
            }
        }

        KEEP_LORE_SECTIONS.clear();
        ConfigurationSection keep = config.getConfigurationSection("keep-lore-sections");
        if (keep != null) {
            for (String key : keep.getKeys(false)) {
                ConfigurationSection section = keep.getConfigurationSection(key);
                if (section == null) {
                    continue;
                }
                LoreSectionRule rule = new LoreSectionRule(section.getString("start"), section.getString("end"));
                if (!rule.isIncomplete()) {
                    KEEP_LORE_SECTIONS.add(rule);
                }
            }
        }
    }

    public static Reforge get(String id) {
        return REFORGES.get(id);
    }

    public static List<LoreSectionRule> getKeepLoreSections() {
        return new ArrayList<LoreSectionRule>(KEEP_LORE_SECTIONS);
    }

    public static String getEquipSlot() {
        return equipSlot;
    }

    public static String getStoneSlot() {
        return stoneSlot;
    }

    public static String getResultSlot() {
        return resultSlot;
    }

    private static Map<String, String> readStringMap(ConfigurationSection section) {
        Map<String, String> map = new LinkedHashMap<String, String>();
        if (section == null) {
            return map;
        }
        for (String key : section.getKeys(false)) {
            map.put(key, section.getString(key));
        }
        return map;
    }

    private static Map<String, List<String>> readListMap(ConfigurationSection section) {
        Map<String, List<String>> map = new LinkedHashMap<String, List<String>>();
        if (section == null) {
            return map;
        }
        for (String key : section.getKeys(false)) {
            map.put(key, section.getStringList(key));
        }
        return map;
    }
}
