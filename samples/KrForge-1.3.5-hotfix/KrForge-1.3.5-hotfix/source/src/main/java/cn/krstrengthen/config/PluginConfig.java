package cn.krstrengthen.config;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class PluginConfig {
    private final String title;
    private final String lockKey;
    private final boolean consumeLuckyOnFail;
    private final boolean regenerateSxItem;
    private final boolean preserveNbt;
    private final boolean keepSxOnlyRandomLore;
    private final double economyFallbackCost;
    private final List<String> preserveNbtExclude;
    private final List<LoreSectionRule> keepLoreSections;
    private final List<LoreLineRule> keepLoreLines;
    private final GuiSlots slots;
    private final Map<String, StoneRule> stones;
    private final QualityStrengtheningRoutes strengtheningRoutes;
    private final Map<String, LuckyStoneRule> luckyStones;
    private final Map<String, UpgradeStoneRule> upgradeStones;
    private final String upgradeLevelKey;
    private final String upgradeUseCountPrefix;
    private final Map<String, String> messages;
    private final GuiItems guiItems;
    private final List<String> confirmPreviewLore;

    private PluginConfig(String title, String lockKey, boolean consumeLuckyOnFail, boolean regenerateSxItem,
                         boolean preserveNbt, boolean keepSxOnlyRandomLore, double economyFallbackCost, List<String> preserveNbtExclude, List<LoreSectionRule> keepLoreSections,
                         List<LoreLineRule> keepLoreLines,
                         GuiSlots slots,
                         Map<String, StoneRule> stones, QualityStrengtheningRoutes strengtheningRoutes, Map<String, LuckyStoneRule> luckyStones,
                         Map<String, UpgradeStoneRule> upgradeStones,
                         String upgradeLevelKey, String upgradeUseCountPrefix,
                         Map<String, String> messages, GuiItems guiItems, List<String> confirmPreviewLore) {
        this.title = title;
        this.lockKey = lockKey;
        this.consumeLuckyOnFail = consumeLuckyOnFail;
        this.regenerateSxItem = regenerateSxItem;
        this.preserveNbt = preserveNbt;
        this.keepSxOnlyRandomLore = keepSxOnlyRandomLore;
        this.economyFallbackCost = economyFallbackCost;
        this.preserveNbtExclude = preserveNbtExclude;
        this.keepLoreSections = keepLoreSections;
        this.keepLoreLines = keepLoreLines;
        this.slots = slots;
        this.stones = stones;
        this.strengtheningRoutes = strengtheningRoutes;
        this.luckyStones = luckyStones;
        this.upgradeStones = upgradeStones;
        this.upgradeLevelKey = upgradeLevelKey;
        this.upgradeUseCountPrefix = upgradeUseCountPrefix;
        this.messages = messages;
        this.guiItems = guiItems;
        this.confirmPreviewLore = confirmPreviewLore;
    }

    public static PluginConfig load(FileConfiguration config) {
        return load(config, null);
    }

    public static PluginConfig load(FileConfiguration config, FileConfiguration upgradeConfig) {
        String title = color(config.getString("settings.title", "&0装备强化"));
        String lockKey = config.getString("settings.nbt-lock-key", "强化系数");
        boolean consumeLuckyOnFail = config.getBoolean("settings.consume-lucky-on-fail", true);
        boolean regenerateSxItem = config.getBoolean("settings.regenerate-sx-item", true);
        boolean preserveNbt = config.getBoolean("settings.preserve-nbt", true);
        boolean keepSxOnlyRandomLore = config.getBoolean("settings.keep-sx-only-random-lore", true);
        double economyFallbackCost = Math.max(0.0D, config.getDouble("economy.default-cost", config.getDouble("economy.cost", 0.0D)));
        List<String> preserveNbtExclude = config.getStringList("settings.preserve-nbt-exclude");
        if (preserveNbtExclude.isEmpty()) {
            preserveNbtExclude = new ArrayList<>();
            preserveNbtExclude.add("SX-Item");
            preserveNbtExclude.add("display");
        }
        GuiSlots slots = new GuiSlots(
                config.getInt("slots.equipment", 11),
                config.getInt("slots.stone", 13),
                config.getInt("slots.lucky", 15),
                config.getInt("slots.confirm", 22)
        );
        Map<String, StoneRule> stones = loadStones(config.getConfigurationSection("stones"));
        QualityStrengtheningRoutes routes = QualityStrengtheningRoutes.load(config.getConfigurationSection("strengthening-routes"), stones);
        return new PluginConfig(title, lockKey, consumeLuckyOnFail, regenerateSxItem, preserveNbt, keepSxOnlyRandomLore, economyFallbackCost,
                preserveNbtExclude, loadLoreSections(config.getConfigurationSection("keep-lore-sections")),
                loadLoreLines(config.getConfigurationSection("keep-lore-lines")), slots,
                stones, routes,
                loadLuckyStones(config.getConfigurationSection("lucky-stones")),
                loadUpgradeStones(upgradeConfig == null ? null : upgradeConfig.getConfigurationSection("upgrade-stones")),
                upgradeConfig == null ? "等级区间" : upgradeConfig.getString("settings.level-range-key", "等级区间"),
                upgradeConfig == null ? "升阶石使用次数_" : upgradeConfig.getString("settings.use-count-prefix", "升阶石使用次数_"),
                loadMessages(config.getConfigurationSection("messages")),
                GuiItems.load(config.getConfigurationSection("gui")),
                loadColoredStringList(config, "gui.confirm.preview-lore", List.of(
                        "&7成功率: &a{chance}%",
                        "&7需要强化石: &f{stone_amount}",
                        "&7消耗金币: &6{cost}"
                )));
    }

    private static Map<String, StoneRule> loadStones(ConfigurationSection section) {
        if (section == null) {
            return Collections.emptyMap();
        }
        Map<String, StoneRule> result = new LinkedHashMap<>();
        for (String id : section.getKeys(false)) {
            ConfigurationSection item = section.getConfigurationSection(id);
            if (item == null) {
                continue;
            }
            Map<Integer, Double> chances = new LinkedHashMap<>();
            Map<Integer, Double> costs = new LinkedHashMap<>();
            ConfigurationSection chanceSection = item.getConfigurationSection("success");
            if (chanceSection != null) {
                for (String level : chanceSection.getKeys(false)) {
                    chances.put(parseInt(level, 0), parseChance(chanceSection.get(level)));
                }
            }
            ConfigurationSection costSection = item.getConfigurationSection("cost");
            if (costSection != null) {
                for (String level : costSection.getKeys(false)) {
                    costs.put(parseInt(level, 0), parseCost(costSection.get(level)));
                }
            }
            result.put(id, new StoneRule(id, color(item.getString("name", "")),
                    item.getInt("min-level", 0), item.getInt("max-level", 0),
                    Math.max(1, item.getInt("raise", 1)),
                    item.getBoolean("scroll", id.toLowerCase().startsWith("scroll_")),
                    item.getString("lock-key", ""), chances, costs));
        }
        return result;
    }

    private static List<LoreSectionRule> loadLoreSections(ConfigurationSection section) {
        if (section == null) {
            return Collections.emptyList();
        }
        List<LoreSectionRule> result = new ArrayList<>();
        for (String id : section.getKeys(false)) {
            ConfigurationSection item = section.getConfigurationSection(id);
            if (item == null) {
                continue;
            }
            LoreSectionRule rule = new LoreSectionRule(id, color(item.getString("start", "")), color(item.getString("end", "")));
            if (!rule.isIncomplete()) {
                result.add(rule);
            }
        }
        return result;
    }

    private static List<LoreLineRule> loadLoreLines(ConfigurationSection section) {
        if (section == null) {
            return Collections.emptyList();
        }
        List<LoreLineRule> result = new ArrayList<>();
        for (String id : section.getKeys(false)) {
            ConfigurationSection item = section.getConfigurationSection(id);
            if (item == null) {
                continue;
            }
            LoreLineRule rule = new LoreLineRule(id, color(item.getString("contains", "")), item.getString("regex", ""));
            if (!rule.isIncomplete()) {
                result.add(rule);
            }
        }
        return result;
    }

    private static Map<String, LuckyStoneRule> loadLuckyStones(ConfigurationSection section) {
        if (section == null) {
            return Collections.emptyMap();
        }
        Map<String, LuckyStoneRule> result = new LinkedHashMap<>();
        for (String id : section.getKeys(false)) {
            ConfigurationSection item = section.getConfigurationSection(id);
            if (item != null) {
                result.put(id, new LuckyStoneRule(id, color(item.getString("name", "")),
                        Math.max(0.0D, item.getDouble("bonus", 0.0D))));
            }
        }
        return result;
    }

    private static Map<String, UpgradeStoneRule> loadUpgradeStones(ConfigurationSection section) {
        if (section == null) {
            return Collections.emptyMap();
        }
        Map<String, UpgradeStoneRule> result = new LinkedHashMap<>();
        for (String id : section.getKeys(false)) {
            ConfigurationSection item = section.getConfigurationSection(id);
            if (item == null) {
                continue;
            }
            UpgradeStoneRule.Type type;
            try {
                type = UpgradeStoneRule.Type.valueOf(item.getString("type", "ADD").trim().toUpperCase());
            } catch (IllegalArgumentException ignored) {
                continue;
            }
            result.put(id, new UpgradeStoneRule(
                    id,
                    color(item.getString("name", "")),
                    type,
                    Math.max(1, item.getInt("amount", 1)),
                    item.getInt("target-level", 0),
                    Math.max(0, item.getInt("max-uses", 0))
            ));
        }
        return result;
    }

    private static Map<String, String> loadMessages(ConfigurationSection section) {
        Map<String, String> result = new LinkedHashMap<>();
        String prefix = section == null ? "" : color(section.getString("prefix", ""));
        if (section != null) {
            for (String key : section.getKeys(false)) {
                if (!"prefix".equals(key)) {
                    result.put(key, prefix + color(section.getString(key, "")));
                }
            }
        }
        result.putIfAbsent("reset-no-item", prefix + color("&c请将需要重置的装备拿在主手。"));
        result.putIfAbsent("reset-invalid-equipment", prefix + color("&c主手物品没有可恢复的 SX-Item.Lock 数据。"));
        result.putIfAbsent("reset-success", prefix + color("&a已将主手装备的强化系数重置为 0，其他数据未修改。"));
        result.putIfAbsent("reset-failed", prefix + color("&c强化系数重置失败，请查看后台日志。"));
        result.putIfAbsent("upgrade-success", prefix + color("&a升阶成功！装备等级区间已提升至 {level}。"));
        result.putIfAbsent("upgrade-limit", prefix + color("&c该升阶石在这件装备上的使用次数已达到上限。"));
        result.putIfAbsent("upgrade-invalid-level", prefix + color("&c该装备没有可识别的等级区间。"));
        result.putIfAbsent("upgrade-invalid-target", prefix + color("&c该直升升阶石的目标等级配置无效。"));
        result.putIfAbsent("upgrade-no-change", prefix + color("&c目标等级与当前装备等级相同，无法升阶。"));
        result.putIfAbsent("upgrade-invalid-stone", prefix + color("&c升阶石配置无效。"));
        result.putIfAbsent("upgrade-failed", prefix + color("&c升阶失败，SX-Item 装备数据未能安全更新。"));
        return result;
    }

    static ItemIcon loadIcon(ConfigurationSection section, String fallbackMaterialName, String fallbackName) {
        Material fallbackMaterial = matchMaterial(fallbackMaterialName, Material.STONE);
        if (section == null) {
            return new ItemIcon(fallbackMaterial, 0, color(fallbackName), Collections.emptyList());
        }
        Material material = matchMaterial(section.getString("material", fallbackMaterial.name()), fallbackMaterial);
        if (material == null) {
            material = fallbackMaterial;
        }
        List<String> lore = new ArrayList<>();
        for (String line : section.getStringList("lore")) {
            lore.add(color(line));
        }
        return new ItemIcon(material, section.getInt("data", 0), color(section.getString("name", fallbackName)), lore);
    }

    private static List<String> loadColoredStringList(FileConfiguration config, String path, List<String> fallback) {
        List<String> source = config.getStringList(path);
        if (source.isEmpty()) {
            source = fallback;
        }
        List<String> result = new ArrayList<>();
        for (String line : source) {
            result.add(color(line));
        }
        return result;
    }

    private static Material matchMaterial(String materialName, Material fallback) {
        if (materialName == null || materialName.trim().isEmpty()) {
            return fallback;
        }
        Material material = Material.matchMaterial(materialName);
        if (material != null) {
            return material;
        }
        try {
            material = Material.class.getMethod("matchMaterial", String.class, boolean.class)
                    .invoke(null, materialName, true) instanceof Material matched ? matched : null;
        } catch (ReflectiveOperationException ignored) {
            material = null;
        }
        return material == null ? fallback : material;
    }

    public String message(String key) {
        return messages.getOrDefault(key, color("&cMissing message: " + key));
    }

    public static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text == null ? "" : text);
    }

    public static double clampChance(double chance) {
        return Math.max(0.0D, Math.min(100.0D, chance));
    }

    private static int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static double parseChance(Object value) {
        if (value instanceof Number) {
            return clampChance(((Number) value).doubleValue());
        }
        if (value instanceof String) {
            String text = ((String) value).trim();
            if (text.endsWith("%")) {
                text = text.substring(0, text.length() - 1).trim();
            }
            try {
                return clampChance(Double.parseDouble(text));
            } catch (NumberFormatException ignored) {
                return 0.0D;
            }
        }
        return 0.0D;
    }

    private static double parseCost(Object value) {
        if (value instanceof Number) {
            return Math.max(0.0D, ((Number) value).doubleValue());
        }
        if (value instanceof String) {
            try {
                return Math.max(0.0D, Double.parseDouble(((String) value).trim()));
            } catch (NumberFormatException ignored) {
                return 0.0D;
            }
        }
        return 0.0D;
    }

    public String title() {
        return title;
    }

    public String lockKey() {
        return lockKey;
    }

    public boolean consumeLuckyOnFail() {
        return consumeLuckyOnFail;
    }

    public boolean regenerateSxItem() {
        return regenerateSxItem;
    }

    public boolean preserveNbt() {
        return preserveNbt;
    }

    public boolean keepSxOnlyRandomLore() {
        return keepSxOnlyRandomLore;
    }

    public double economyFallbackCost() {
        return economyFallbackCost;
    }

    public List<String> preserveNbtExclude() {
        return preserveNbtExclude;
    }

    public List<LoreSectionRule> keepLoreSections() {
        return keepLoreSections;
    }

    public List<LoreLineRule> keepLoreLines() {
        return keepLoreLines;
    }

    public GuiSlots slots() {
        return slots;
    }

    public Map<String, StoneRule> stones() {
        return stones;
    }

    public QualityStrengtheningRoutes strengtheningRoutes() { return strengtheningRoutes; }

    public Map<String, LuckyStoneRule> luckyStones() {
        return luckyStones;
    }

    public Map<String, UpgradeStoneRule> upgradeStones() {
        return upgradeStones;
    }

    public String upgradeLevelKey() {
        return upgradeLevelKey;
    }

    public String upgradeUseCountPrefix() {
        return upgradeUseCountPrefix;
    }

    public GuiItems guiItems() {
        return guiItems;
    }

    public List<String> confirmPreviewLore() {
        return confirmPreviewLore;
    }
}
