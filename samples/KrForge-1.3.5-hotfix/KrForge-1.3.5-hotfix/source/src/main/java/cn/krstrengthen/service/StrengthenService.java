package cn.krstrengthen.service;

import cn.krstrengthen.KrStrengthenPlugin;
import cn.krstrengthen.config.LuckyStoneRule;
import cn.krstrengthen.config.PluginConfig;
import cn.krstrengthen.config.StoneRule;
import cn.krstrengthen.config.UpgradeStoneRule;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Random;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class StrengthenService {
    private static final Pattern LEVEL_LORE_PATTERN = Pattern.compile("(?:等级区间|物品等级)\\D*([+-]?\\d+)");
    private final KrStrengthenPlugin plugin;
    private final SxItemNbtService nbtService = new SxItemNbtService();
    private final SxItemRegenerateService regenerateService;
    private final Random random = new Random();

    public StrengthenService(KrStrengthenPlugin plugin) {
        this.plugin = plugin;
        this.regenerateService = new SxItemRegenerateService(plugin, nbtService);
    }

    public StrengthenResult strengthen(Player player, ItemStack equipment, ItemStack stone, ItemStack luckyStone) {
        PluginConfig config = plugin.pluginConfig();
        if (isEmpty(equipment)) {
            return StrengthenResult.error("put-equipment");
        }
        if (isEmpty(stone)) {
            return StrengthenResult.error("put-stone");
        }

        try { equipment = cn.krforge.StableRenderer.prepare(player, equipment); }
        catch (Exception ex) { player.sendMessage("§c" + ex.getMessage()); return StrengthenResult.error("invalid-equipment"); }

        UpgradeStoneRule upgradeStoneRule = findUpgradeStone(stone);
        if (upgradeStoneRule != null) {
            return upgrade(player, equipment, upgradeStoneRule);
        }

        StoneRule stoneRule = findStoneRule(stone);
        if (stoneRule == null) {
            return StrengthenResult.error("invalid-stone");
        }

        String lockKey = lockKey(config, stoneRule);
        LevelRead levelRead = nbtService.readLockLevel(equipment, lockKey);
        if (levelRead.status() == LevelRead.Status.MISSING) {
            return StrengthenResult.error("invalid-equipment");
        }
        if (levelRead.status() == LevelRead.Status.INVALID) {
            return StrengthenResult.error("invalid-level");
        }

        int currentLevel = levelRead.level();
        var route = config.strengtheningRoutes().validate(cn.krforge.ForgeService.lore(equipment), currentLevel, stoneRule, lockKey);
        if (!route.allowed()) return StrengthenResult.detailedError(route.error());
        if (!route.applicable() && !stoneRule.accepts(currentLevel)) {
            return StrengthenResult.rangeError(currentLevel, stoneRule.minLevel(), stoneRule.scroll() ? stoneRule.raise() - 1 : stoneRule.maxLevel());
        }
        int nextLevel = route.applicable() ? route.nextLevel()
                : stoneRule.scroll() ? stoneRule.raise() : (int) Math.min(stoneRule.maxLevel(), (long) currentLevel + stoneRule.raise());
        if (nextLevel <= currentLevel) return StrengthenResult.detailedError("已达到该材料可强化的等级上限，未消耗材料");
        if (route.applicable() && !stoneRule.hasChanceAt(currentLevel))
            return StrengthenResult.detailedError("材料「" + config.strengtheningRoutes().materialName(stoneRule.id())
                    + "」缺少当前 +" + currentLevel + " 的成功率配置（stones." + stoneRule.id()
                    + ".success." + currentLevel + "），未消耗材料或金币");
        try {
            var generator = github.saukiya.sxitem.SXItem.getItemManager().getGenerator(equipment);
            StrengtheningExpressions.validate(generator.getConfigString(), lockKey, nextLevel,
                    cn.krforge.StableRenderer.randoms(generator), github.saukiya.sxitem.SXItem.getRandomManager().getMap(),
                    nbtService.readLockData(equipment));
        } catch (IllegalArgumentException ex) { return StrengthenResult.detailedError(ex.getMessage()); }

        double economyCost = stoneRule.scroll() ? 0.0D : stoneRule.costAt(currentLevel);
        if (!stoneRule.scroll() && economyCost <= 0.0D) {
            economyCost = config.economyFallbackCost();
        }
        if (economyCost > 0.0D) {
            if (!plugin.isEconomyAvailable()) {
                return StrengthenResult.error("economy-unavailable", economyCost, currentLevel, stoneRule.chanceAt(currentLevel));
            }
            if (!plugin.hasEconomy(player, economyCost)) {
                return StrengthenResult.error("economy-no-funds", economyCost, currentLevel, stoneRule.chanceAt(currentLevel));
            }
        }

        LuckyStoneRule luckyRule = stoneRule.scroll() || isEmpty(luckyStone) ? null : findLuckyStone(luckyStone);
        double chance = PluginConfig.clampChance(stoneRule.chanceAt(currentLevel) + (luckyRule == null ? 0.0D : luckyRule.bonus()));
        boolean success = random.nextDouble() * 100.0D < chance;
        boolean consumeLucky = luckyRule != null && (success || config.consumeLuckyOnFail());
        boolean consumeEco = economyCost > 0.0D;
        if (!success) {
            return StrengthenResult.fail(consumeLucky, consumeEco, economyCost, currentLevel, chance);
        }

        ItemStack updated;
        if (true) {
            updated = regenerateService.regenerate(player, equipment, lockKey, nextLevel);
            if (updated == null) {
                return StrengthenResult.error("regenerate-failed");
            }
        } else {
            updated = nbtService.writeLockLevel(equipment, lockKey, nextLevel);
        }
        return StrengthenResult.success(updated, consumeLucky, consumeEco, economyCost, nextLevel, chance);
    }

    public boolean isScroll(ItemStack item) {
        StoneRule rule = findStoneRule(item);
        return rule != null && rule.scroll();
    }

    public boolean isUpgradeStone(ItemStack item) {
        return findUpgradeStone(item) != null;
    }

    public LevelRead readLevel(ItemStack equipment) {
        return nbtService.readLockLevel(equipment, plugin.pluginConfig().lockKey());
    }

    public LevelRead readLevel(ItemStack equipment, StoneRule rule) {
        return nbtService.readLockLevel(
                equipment, rule == null ? plugin.pluginConfig().lockKey()
                        : lockKey(plugin.pluginConfig(), rule)
        );
    }

    public ItemStack resetLevel(ItemStack equipment) {
        return nbtService.writeLockLevel(equipment, plugin.pluginConfig().lockKey(), 0);
    }

    public boolean canResetLevel(ItemStack equipment) {
        return nbtService.hasLockGroup(equipment);
    }

    public StoneRule findStoneRule(ItemStack item) {
        String name = displayName(item);
        if (name == null) {
            return null;
        }
        for (StoneRule rule : plugin.pluginConfig().stones().values()) {
            if (rule.name().equals(name)) {
                return rule;
            }
        }
        String routeMaterial = plugin.pluginConfig().strengtheningRoutes().materialId(name);
        return routeMaterial == null ? null : plugin.pluginConfig().stones().get(routeMaterial);
    }

    public java.util.List<String> routeHints(ItemStack equipment) {
        if (isEmpty(equipment)) return java.util.List.of("§7品质按装备 Lore 判定");
        var level = readLevel(equipment);
        if (level.status() != LevelRead.Status.OK) return java.util.List.of();
        var config = plugin.pluginConfig();
        var next = config.strengtheningRoutes().next(cn.krforge.ForgeService.lore(equipment), level.level());
        if (!next.applicable()) return java.util.List.of();
        if (!next.allowed()) return java.util.List.of("§e" + next.error());
        var lines = new java.util.ArrayList<String>();
        lines.add("§e" + next.quality() + " · +" + level.level() + " → +" + next.nextLevel());
        lines.add("§7需要材料：§f" + config.strengtheningRoutes().materialName(next.requiredStoneId()));
        var required = config.stones().get(next.requiredStoneId());
        if (!required.hasChanceAt(level.level())) lines.add("§c当前等级成功率尚未配置");
        return lines;
    }

    public UpgradeStoneRule findUpgradeStone(ItemStack item) {
        String name = displayName(item);
        if (name == null) {
            return null;
        }
        for (UpgradeStoneRule rule : plugin.pluginConfig().upgradeStones().values()) {
            if (rule.name().equals(name)) {
                return rule;
            }
        }
        return null;
    }

    private StrengthenResult upgrade(Player player, ItemStack equipment, UpgradeStoneRule rule) {
        PluginConfig config = plugin.pluginConfig();
        Integer currentLevel = readUpgradeLevel(equipment, config.upgradeLevelKey());
        if (currentLevel == null) {
            return StrengthenResult.error("upgrade-invalid-level");
        }

        Map<String, String> lockData = nbtService.readLockData(equipment);
        String countKey = config.upgradeUseCountPrefix() + rule.id();
        int uses = parseInteger(lockData.get(countKey), 0);
        int nextLevel;
        Map<String, String> finalValues = new LinkedHashMap<>();
        switch (rule.type()) {
            case ADD:
                if (rule.hasLimit() && uses >= rule.maxUses()) {
                    return StrengthenResult.error("upgrade-limit");
                }
                nextLevel = currentLevel + rule.amount();
                finalValues.put(countKey, String.valueOf(uses + 1));
                break;
            case SET:
                nextLevel = rule.targetLevel();
                if (nextLevel <= 0) {
                    return StrengthenResult.error("upgrade-invalid-target");
                }
                break;
            case SET_DOWN:
                nextLevel = rule.targetLevel();
                if (nextLevel <= 0) {
                    return StrengthenResult.error("upgrade-invalid-target");
                }
                break;
            case HOLY_ADD:
                nextLevel = currentLevel + rule.amount();
                break;
            default:
                return StrengthenResult.error("upgrade-invalid-stone");
        }
        if (nextLevel == currentLevel || (rule.type() != UpgradeStoneRule.Type.SET_DOWN && nextLevel < currentLevel)) {
            return StrengthenResult.error("upgrade-no-change");
        }
        finalValues.put(config.upgradeLevelKey(), String.valueOf(nextLevel));

        ItemStack updated;
        if (true) {
            updated = regenerateService.regenerateRandomLevel(
                    player, equipment, config.upgradeLevelKey(), currentLevel, nextLevel, finalValues
            );
        } else {
            updated = nbtService.writeLockData(equipment, finalValues);
        }
        if (updated == null) {
            return StrengthenResult.error("upgrade-failed");
        }
        return StrengthenResult.success("upgrade-success", updated, false, false, 0.0D, nextLevel, 100.0D);
    }

    private Integer readUpgradeLevel(ItemStack equipment, String levelKey) {
        Map<String, String> lockData = nbtService.readLockData(equipment);
        Integer fromLock = parseInteger(lockData.get(levelKey), null);
        if (fromLock != null) {
            return fromLock;
        }
        if (isEmpty(equipment) || !equipment.hasItemMeta() || equipment.getItemMeta() == null
                || !equipment.getItemMeta().hasLore() || equipment.getItemMeta().getLore() == null) {
            return null;
        }
        for (String line : equipment.getItemMeta().getLore()) {
            Matcher matcher = LEVEL_LORE_PATTERN.matcher(line);
            if (matcher.find()) {
                return parseInteger(matcher.group(1), null);
            }
        }
        return null;
    }

    private int parseInteger(String value, int fallback) {
        Integer parsed = parseInteger(value, (Integer) null);
        return parsed == null ? fallback : parsed;
    }

    private Integer parseInteger(String value, Integer fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    public double previewChance(StoneRule stoneRule, int currentLevel, ItemStack luckyStone) {
        LuckyStoneRule luckyRule = stoneRule.scroll() || isEmpty(luckyStone) ? null : findLuckyStone(luckyStone);
        return PluginConfig.clampChance(stoneRule.chanceAt(currentLevel) + (luckyRule == null ? 0.0D : luckyRule.bonus()));
    }

    public double previewEconomyCost(StoneRule stoneRule, int currentLevel) {
        if (stoneRule.scroll()) {
            return 0.0D;
        }
        double economyCost = stoneRule.costAt(currentLevel);
        return economyCost <= 0.0D ? plugin.pluginConfig().economyFallbackCost() : economyCost;
    }

    private LuckyStoneRule findLuckyStone(ItemStack item) {
        String name = displayName(item);
        if (name == null) {
            return null;
        }
        for (LuckyStoneRule rule : plugin.pluginConfig().luckyStones().values()) {
            if (rule.name().equals(name)) {
                return rule;
            }
        }
        return null;
    }

    private String displayName(ItemStack item) {
        if (isEmpty(item) || !item.hasItemMeta()) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.hasDisplayName() ? meta.getDisplayName() : null;
    }

    private boolean isEmpty(ItemStack item) {
        return item == null || item.getType() == Material.AIR || item.getAmount() <= 0;
    }

    private String lockKey(PluginConfig config, StoneRule rule) {
        return rule.lockKey() == null || rule.lockKey().isBlank()
                ? config.lockKey() : rule.lockKey();
    }
}
