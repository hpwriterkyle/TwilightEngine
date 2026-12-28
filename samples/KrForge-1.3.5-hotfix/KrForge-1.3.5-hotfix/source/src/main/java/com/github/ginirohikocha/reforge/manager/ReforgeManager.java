package com.github.ginirohikocha.reforge.manager;

import com.github.ginirohikocha.nbtapi.forge.NBT;
import com.github.ginirohikocha.nbtapi.forge.iface.ReadWriteNBT;
import com.github.ginirohikocha.nbtapi.forge.iface.ReadableNBT;
import com.github.ginirohikocha.reforge.cache.ConfigCache;
import com.github.ginirohikocha.reforge.entity.Reforge;
import github.saukiya.sxitem.SXItem;
import github.saukiya.sxitem.data.item.IGenerator;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

public final class ReforgeManager {
    private static final Random RANDOM = new Random();
    private static final String SLOT_SEPARATOR = "\u001E";
    private static final String AUGMENT_USE_KEY = "ChaReforge_点金次数";
    private static final String AUGMENT_PREFIX_KEY = "ChaReforge_点金前缀";
    private static final String AUGMENT_SUFFIX_KEY = "ChaReforge_点金后缀";
    private static final String FIXED_RANDOM_GROUP_KEY = "固定词条roll值";
    private static final String UNIQUE_GRANTED_KEY = "ChaReforge_已暗金";
    private static final String[] FOUNDATION_RANDOM_GROUPS = new String[] {"盔甲基底", "盔甲额外基底"};

    private ReforgeManager() {
    }

    public static void reforgeInGui(Player player) {
        if (player != null) {
            player.sendMessage(lang("use-new-gui", "请使用 /creforge 打开新版重铸界面"));
        }
    }

    public static Reforge getReforge(ItemStack stone) {
        String name = displayName(stone);
        if (isBlank(name)) {
            return null;
        }
        String normalizedName = normalize(name);
        ConfigurationSection root = config().getConfigurationSection("reforge");
        if (root == null) {
            return null;
        }
        for (String id : root.getKeys(false)) {
            ConfigurationSection section = root.getConfigurationSection(id);
            if (section == null) {
                continue;
            }
            List<String> names = new ArrayList<String>();
            names.add(id);
            names.add(section.getString("name", id));
            names.addAll(section.getStringList("names"));
            for (String candidate : names) {
                if (!isBlank(candidate) && normalize(candidate).equals(normalizedName)) {
                    Reforge reforge = ConfigCache.get(id);
                    if (reforge == null) {
                        reforge = new Reforge();
                        reforge.setId(id);
                    }
                    return reforge;
                }
            }
        }
        return null;
    }

    public static boolean hasAction(Reforge reforge, String action) {
        if (reforge == null || isBlank(reforge.getId()) || isBlank(action)) {
            return false;
        }
        ConfigurationSection section = config().getConfigurationSection("reforge." + reforge.getId());
        return section != null && action.equalsIgnoreCase(section.getString("action", "legacy"));
    }

    public static boolean skipPostRefresh(Reforge reforge) {
        if (reforge == null || isBlank(reforge.getId())) {
            return false;
        }
        ConfigurationSection section = config().getConfigurationSection("reforge." + reforge.getId());
        if (section == null) {
            return false;
        }
        String action = section.getString("action", "legacy");
        return "augment-affix".equalsIgnoreCase(action)
                || "quality-up".equalsIgnoreCase(action)
                || "corrupt".equalsIgnoreCase(action)
                || "purify".equalsIgnoreCase(action)
                || "chance-unique".equalsIgnoreCase(action)
                || "set-unique".equalsIgnoreCase(action)
                || "reroll-unique".equalsIgnoreCase(action)
                || "reroll-corrupt".equalsIgnoreCase(action)
                || "reroll-corrupt-suffix".equalsIgnoreCase(action)
                || "reroll-base".equalsIgnoreCase(action)
                || "reroll-random-group".equalsIgnoreCase(action)
                || "reroll-fixed-roll".equalsIgnoreCase(action)
                || "reroll-foundation".equalsIgnoreCase(action)
                || "reroll-divine".equalsIgnoreCase(action)
                || GodForgeDustPolicy.ACTION.equalsIgnoreCase(action)
                || "repair-unique".equalsIgnoreCase(action)
                || "repair-item".equalsIgnoreCase(action)
                || "refresh-item".equalsIgnoreCase(action)
                || isAffixRerollAction(action);
    }

    public static void restoreAffixLore(Player player, ItemStack item) {
        if (player == null || isEmpty(item)) {
            return;
        }
        Map<String, String> locks = readLockData(item);
        if (locks.isEmpty()) {
            return;
        }
        ConfigurationSection section = new org.bukkit.configuration.file.YamlConfiguration();
        Rule rule = Rule.from(section, locks, item);
        restoreOverflowAffixLore(player, item, rule, locks);
    }

    public static ItemStack repairHeldItem(Player player, ItemStack item) {
        if (player == null || isEmpty(item)) {
            return null;
        }
        Map<String, String> locks = readLockData(item);
        Rule rule = Rule.from(new org.bukkit.configuration.file.YamlConfiguration(), locks, item);
        rule.normalizeLegacyAffixLocks(locks);
        captureStableRandomLocks(item, locks);
        if (hasAffixTemplate(item, rule)) {
            preserveExistingAffixLore(item, rule, locks);
        }
        removeAugmentData(rule, locks);
        ItemStack prepared = item.clone();
        writeLockData(prepared, locks);
        ItemStack result = RefreshStatsPolicy.recalculate(player, prepared);
        if (isEmpty(result)) {
            result = prepared;
            writeLockData(result, locks);
        } else {
            Map<String, String> resultLocks = readLockData(result);
            restoreRepairLocks(rule, locks, resultLocks, false);
            writeLockData(result, resultLocks);
            restoreOverflowAffixLore(player, result, rule, resultLocks);
        }
        return result;
    }

    public static ItemStack repairFoundationItem(Player player, ItemStack item) {
        if (player == null || isEmpty(item)) {
            return null;
        }
        Map<String, String> locks = readLockData(item);
        captureFoundationLocks(item, locks);
        boolean found = false;
        for (String key : FOUNDATION_RANDOM_GROUPS) {
            if (hasLockedValue(locks, key)) {
                found = true;
                break;
            }
        }
        if (!found) {
            return null;
        }
        ItemStack prepared = item.clone();
        writeLockData(prepared, locks);
        ItemStack result = RefreshStatsPolicy.recalculate(player, prepared);
        return isEmpty(result) ? prepared : result;
    }

    private static ItemStack repairUniqueItem(Player player, ItemStack item,
            ConfigurationSection section, Rule rule, Map<String, String> locks) {
        captureStableRandomLocks(item, locks);
        Rule existingRule = Rule.from(new org.bukkit.configuration.file.YamlConfiguration(), locks, item);
        existingRule.normalizeLegacyAffixLocks(locks);
        if (hasAffixTemplate(item, existingRule)) {
            preserveExistingAffixLore(item, existingRule, locks);
        }
        if (!isAlreadyUnique(item, locks, rule)) {
            player.sendMessage(lang("condition-failed", "该装备不是暗金装备，无法修复"));
            return null;
        }
        String uniqueValue = section.getString("value", "StatTrak*");
        if (isBlank(uniqueValue)) {
            uniqueValue = "StatTrak*";
        }
        locks.put(rule.uniqueKey, uniqueValue);
        locks.put(UNIQUE_GRANTED_KEY, "true");

        ItemStack prepared = item.clone();
        writeLockData(prepared, locks);
        ItemStack result = RefreshStatsPolicy.recalculate(player, prepared);
        if (isEmpty(result)) {
            return null;
        }

        Map<String, String> resultLocks = readLockData(result);
        restoreRepairLocks(rule, locks, resultLocks, true);
        resultLocks.put(rule.uniqueKey, uniqueValue);
        resultLocks.put(UNIQUE_GRANTED_KEY, "true");
        writeLockData(result, resultLocks);
        restoreOverflowAffixLore(player, result, rule, resultLocks);
        return result;
    }

    private static void restoreRepairLocks(Rule rule, Map<String, String> source,
            Map<String, String> target, boolean keepAugments) {
        for (String type : new String[] {"prefix", "suffix"}) {
            if (rule.usesMultiSlot(type)) {
                copyLockIfPresent(rule.key(type, 1), source, target);
            } else {
                int max = "prefix".equals(type) ? rule.maxPrefix : rule.maxSuffix;
                for (int index = 1; index <= max; index++) {
                    copyLockIfPresent(rule.key(type, index), source, target);
                }
            }
        }
        copyLockIfPresent(rule.corruptKey, source, target);
        if (keepAugments) {
            copyLockIfPresent(AUGMENT_USE_KEY, source, target);
            copyLockIfPresent(AUGMENT_PREFIX_KEY, source, target);
            copyLockIfPresent(AUGMENT_SUFFIX_KEY, source, target);
        }
    }

    private static void copyLockIfPresent(String key, Map<String, String> source,
            Map<String, String> target) {
        if (source.containsKey(key)) {
            target.put(key, source.get(key));
        }
    }

    public static ItemStack applySafely(Player player, ItemStack equip, Reforge reforge) {
        if (player == null || isEmpty(equip) || reforge == null) {
            return null;
        }
        ItemStack original = equip.clone();
        ItemStack result;
        if (hasAction(reforge, "repair-item")) {
            result = repairHeldItem(player, original.clone());
        } else if (hasAction(reforge, "refresh-item") || RefreshStatsPolicy.hasAction(reforge)) {
            result = RefreshStatsPolicy.apply(player, original.clone(), reforge);
        } else if (AffixAugmentPolicy.hasAction(reforge)) {
            result = AffixAugmentPolicy.apply(player, original.clone(), reforge);
        } else {
            result = reforge(player, original.clone(), reforge);
            if (isEmpty(result)) {
                return null;
            }
            if (!skipPostRefresh(reforge)) {
                ItemStack refreshed = RefreshStatsPolicy.recalculate(player, result);
                if (!isEmpty(refreshed)) {
                    result = refreshed;
                }
            }
        }
        if (isEmpty(result)) {
            return null;
        }
        if (!skipPostRefresh(reforge)) {
            AffixAugmentPolicy.refreshDynamicLore(player, result);
            restoreAffixLore(player, result);
        }
        return isEmpty(result) ? null : result;
    }

    /** Condition evaluator used by the unified forge service and regression checks. */
    public static boolean conditionAllows(ConfigurationSection section, Map<String, String> locks) {
        Map<String, String> values = locks == null ? new LinkedHashMap<String, String>() : new LinkedHashMap<String, String>(locks);
        return Rule.from(section, values, null).check(null, values);
    }

    /** Preserve ChaReforge quality progression while rendering once through KrForge. */
    public static Map<String,String> corruptionState(Player player, ItemStack equip, Reforge reforge) {
        ConfigurationSection section=config().getConfigurationSection("reforge."+reforge.getId());
        if(section==null)throw new IllegalArgumentException("缺少染噬道具配置");
        String action=section.getString("action","").toLowerCase(java.util.Locale.ROOT);
        Map<String,String> locks=new LinkedHashMap<>(readLockData(equip));
        Rule rule=Rule.from(section,locks,equip);
        if(!rule.check(player,locks))throw new IllegalArgumentException("该装备不满足「"+reforge.getId()+"」的品质条件，未消耗材料");
        if("corrupt".equals(action)) {
            Rule previous=rule;
            applyQualityUp(rule,locks);
            rule=Rule.from(section,locks,equip);
            prepareQualityAffixLocks(previous,rule,locks);
            prepareQualityBaseLock(player,equip,rule,locks);
        } else if(!"reroll-corrupt".equals(action)&&!"reroll-corrupt-suffix".equals(action)) {
            throw new IllegalArgumentException("不是染噬操作");
        }
        String pool=stripPoolSyntax(rule.corruptPool);
        // Use the equipment's local Random first, as SX-Item itself does.
        Map<String,github.saukiya.sxitem.data.random.INode> local=cn.krforge.StableRenderer.randoms(SXItem.getItemManager().getGenerator(equip));
        if(!local.containsKey(pool)&&!SXItem.getRandomManager().getMap().containsKey(pool))
            throw new IllegalArgumentException("染噬词条池不存在："+pool+"，未消耗材料");
        String current=locks.get(rule.corruptKey),replacement=null;
        for(int attempt=0;attempt<60;attempt++){
            String value=github.saukiya.sxitem.data.random.RandomManager.random(pool,local);
            if(value==null)value=SXItem.getRandomManager().random(pool);
            if(!isBlank(value)&&!"\u7a7a".equals(normalize(value))&&(!value.equals(current)||"corrupt".equals(action))) {replacement=value;break;}
        }
        if(replacement==null&&cn.krstrengthen.service.LockedExpressionHandler.hasSlotRandomness(locks,rule.corruptKey,0))replacement=current;
        if(replacement==null)throw new IllegalArgumentException("染噬词条池没有其他可用结果："+pool+"，未消耗材料");
        cn.krstrengthen.service.LockedExpressionHandler.forgetSlot(locks,rule.corruptKey,0);
        locks.put(rule.corruptKey,replacement);
        return locks;
    }

    public static ItemStack reforge(Player player, ItemStack equip, Reforge reforge) {
        if (player == null || isEmpty(equip) || reforge == null || isBlank(reforge.getId())) {
            return equip;
        }
        ConfigurationSection section = config().getConfigurationSection("reforge." + reforge.getId());
        if (section == null) {
            return equip;
        }

        Map<String, String> locks = readLockData(equip);
        captureFoundationLocks(equip, locks);
        captureFixedRandomLock(equip, locks);
        captureAllSOnlyRandomLocks(equip, locks);
        captureGodForgeRandomLocks(player, equip, locks);
        Rule rule = Rule.from(section, locks, equip);
        rule.normalizeLegacyAffixLocks(locks);
        normalizeDynamicBaseLock(player, equip, locks);
        if (!rule.check(player, locks)) {
            return null;
        }

        boolean changed = false;
        String action = section.getString("action", "legacy");
        Map<String, String> previousLocks = new LinkedHashMap<String, String>(locks);
        boolean fixedRandomItem = isFixedRandomItem(equip, locks);
        boolean captureGeneratedAffixes = "quality-up".equalsIgnoreCase(action) || "corrupt".equalsIgnoreCase(action);
        if ("augment-affix".equalsIgnoreCase(action)) {
            return applyAugmentAffix(player, equip, section, rule, locks);
        }
        if ("repair-unique".equalsIgnoreCase(action)) {
            return repairUniqueItem(player, equip, section, rule, locks);
        }
        if ("chance-unique".equalsIgnoreCase(action) && isAlreadyUnique(equip, locks, rule)) {
            player.sendMessage(lang("no-result", "装备已经是暗金，不能再次使用富豪石"));
            return null;
        }
        if ("quality-up".equalsIgnoreCase(action)) {
            Rule previousRule = rule;
            preserveExistingAffixLore(equip, rule, locks);
            changed = applyQualityUp(rule, locks);
            if (changed) {
                rule = Rule.from(section, locks, equip);
                prepareQualityAffixLocks(previousRule, rule, locks);
                prepareQualityBaseLock(player, equip, rule, locks);
            }
        } else if ("corrupt".equalsIgnoreCase(action)) {
            Rule previousRule = rule;
            preserveExistingAffixLore(equip, rule, locks);
            changed = applyCorrupt(rule, locks);
            if (changed) {
                rule = Rule.from(section, locks, equip);
                prepareQualityAffixLocks(previousRule, rule, locks);
                prepareQualityBaseLock(player, equip, rule, locks);
            }
        } else if ("purify".equalsIgnoreCase(action)) {
            changed = applyPurify(rule, locks);
            if (changed) {
                rule = Rule.from(section, locks, equip);
                prepareQualityBaseLock(player, equip, rule, locks);
            }
        } else if ("reroll-any-affix".equalsIgnoreCase(action)) {
            // 点金石追加词缀不依赖固定词条组，所有装备都必须把它们纳入余烬候选。
            changed = rerollOneSlot(rerollableAffixKeys(equip, rule, locks), rule, locks);
            if (!changed && !fixedRandomItem) {
                changed = rerollAnyByQuality(rule, locks);
            }
            if (!changed && fixedRandomItem && hasAffixTemplate(equip, rule)) {
                changed = rerollAnyByQuality(rule, locks);
            }
        } else if ("reroll-prefix".equalsIgnoreCase(action)) {
            changed = rerollOneSlot(rerollableAffixKeys(equip, "prefix", rule, locks), rule, locks);
            if (!changed && !fixedRandomItem) {
                changed = rerollRandomByQuality("prefix", rule, locks);
            }
            if (!changed && fixedRandomItem && hasAffixTemplate(equip, rule, "prefix")) {
                changed = rerollRandomByQuality("prefix", rule, locks);
            }
        } else if ("reroll-suffix".equalsIgnoreCase(action)) {
            changed = rerollOneSlot(rerollableAffixKeys(equip, "suffix", rule, locks), rule, locks);
            if (!changed && !fixedRandomItem) {
                changed = rerollRandomByQuality("suffix", rule, locks);
            }
            if (!changed && fixedRandomItem && hasAffixTemplate(equip, rule, "suffix")) {
                changed = rerollRandomByQuality("suffix", rule, locks);
            }
        } else if ("reroll-prefix-index".equalsIgnoreCase(action)) {
            changed = fixedRandomItem
                    ? rerollFixedRandomIndex(equip, "prefix", section.getInt("index", 1), rule, locks)
                    : rerollOrFillSlot("prefix", section.getInt("index", 1), rule, locks);
            if (!changed && fixedRandomItem && hasAffixTemplate(equip, rule, "prefix")) {
                changed = rerollOrFillSlot("prefix", section.getInt("index", 1), rule, locks);
            }
        } else if ("reroll-suffix-index".equalsIgnoreCase(action)) {
            changed = fixedRandomItem
                    ? rerollFixedRandomIndex(equip, "suffix", section.getInt("index", 1), rule, locks)
                    : rerollOrFillSlot("suffix", section.getInt("index", 1), rule, locks);
            if (!changed && fixedRandomItem && hasAffixTemplate(equip, rule, "suffix")) {
                changed = rerollOrFillSlot("suffix", section.getInt("index", 1), rule, locks);
            }
        } else if ("reroll-corrupt".equalsIgnoreCase(action)
                || "reroll-corrupt-suffix".equalsIgnoreCase(action)) {
            changed = setRandomFromPool(rule.corruptKey, rule.corruptPool, locks);
        } else if ("chance-unique".equalsIgnoreCase(action)) {
            if (RANDOM.nextDouble() > section.getDouble("chance", 0.01D)) {
                return equip.clone();
            }
            preserveExistingAffixLore(equip, rule, locks);
            boolean uniqueChanged = section.contains("value")
                    ? setLock(locks, rule.uniqueKey, section.getString("value", ""))
                    : setRandomFromPool(rule.uniqueKey, rule.uniquePool, locks);
            changed = setLock(locks, UNIQUE_GRANTED_KEY, "true") || uniqueChanged;
        } else if ("set-unique".equalsIgnoreCase(action)) {
            preserveExistingAffixLore(equip, rule, locks);
            boolean uniqueChanged = section.contains("value")
                    ? setLock(locks, rule.uniqueKey, section.getString("value", ""))
                    : setRandomFromPool(rule.uniqueKey, rule.uniquePool, locks);
            changed = setLock(locks, UNIQUE_GRANTED_KEY, "true") || uniqueChanged;
        } else if ("reroll-unique".equalsIgnoreCase(action)) {
            preserveExistingAffixLore(equip, rule, locks);
            changed = rerollOne(Collections.singletonList(rule.uniqueKey), rule, locks);
        } else if ("reroll-base".equalsIgnoreCase(action)) {
            changed = rerollBase(player, equip, rule, locks);
        } else if ("reroll-random-group".equalsIgnoreCase(action)
                || "reroll-fixed-roll".equalsIgnoreCase(action)) {
            changed = rerollRandomGroup(player, equip, section, locks);
        } else if ("reroll-foundation".equalsIgnoreCase(action)) {
            changed = rerollFoundationGroups(player, equip, section, locks);
        } else if ("reroll-divine".equalsIgnoreCase(action)) {
            changed = rerollRandomGroup(player, equip, section, locks);
        } else if (GodForgeDustPolicy.ACTION.equalsIgnoreCase(action)) {
            changed = rerollGodForgeExtra(player, equip, section, locks);
        } else {
            changed = applyLegacy(reforge, locks);
        }

        if (!changed) {
            player.sendMessage(lang("no-result", "没有可采用的重铸结果"));
            return null;
        }

        if (isAffixRerollAction(action)) {
            if (augmentLocksChanged(previousLocks, locks)) {
                return applyFixedRandomAffixChanges(player, equip, rule, previousLocks, locks);
            }
            return applyAffixLockChanges(player, equip, rule, previousLocks, locks);
        }

        ItemStack result = regenerate(player, equip, locks, captureGeneratedAffixes ? rule : null);
        if (isEmpty(result)) {
            return null;
        } else {
            if ("chance-unique".equalsIgnoreCase(action)
                    || "set-unique".equalsIgnoreCase(action)
                    || "reroll-unique".equalsIgnoreCase(action)) {
                restoreExistingAffixLore(equip, result);
                // Keep the complete pre-existing affix lock set as well as its Lore.
                // The unique operation changes only the unique switch/value.
                writeLockData(result, locks);
            }
            restoreOverflowAffixLore(player, result, rule, locks);
        }
        return result;
    }

    private static boolean applyQualityUp(Rule rule, Map<String, String> locks) {
        boolean changed = false;
        if (!isBlank(rule.targetQuality)) {
            changed = setLock(locks, rule.qualityKey, rule.targetQuality) || changed;
        }
        return changed;
    }

    private static boolean applyCorrupt(Rule rule, Map<String, String> locks) {
        boolean changed = applyQualityUp(rule, locks);
        changed = setRandomFromPool(rule.corruptKey, rule.corruptPool, locks) || changed;
        return changed;
    }

    private static void prepareQualityAffixLocks(Rule previousRule, Rule targetRule,
            Map<String, String> locks) {
        if (previousRule == null || targetRule == null || locks == null) {
            return;
        }
        if (previousRule.currentAffixLimit("prefix") <= 0) {
            clearAffixLocks(targetRule, "prefix", locks);
        }
        if (previousRule.currentAffixLimit("suffix") <= 0) {
            clearAffixLocks(targetRule, "suffix", locks);
        }
        fillTo("prefix", targetRule.currentAffixLimit("prefix", locks), targetRule, locks);
        fillTo("suffix", targetRule.currentAffixLimit("suffix", locks), targetRule, locks);
    }

    private static void prepareQualityBaseLock(Player player, ItemStack item, Rule rule,
            Map<String, String> locks) {
        if (rule == null || isBlank(rule.baseKey) || isBlank(rule.basePool)) {
            return;
        }
        String current = locks.get(rule.baseKey);
        if (!isBlank(current) && !isDecimalExpression(current)) {
            return;
        }
        for (int attempt = 0; attempt < 40; attempt++) {
            String candidate = randomValue(player, item, rule.basePool, Collections.<String>emptyList());
            String fixedValue = resolveBaseValue(player, item, locks, candidate);
            if (!isBlank(fixedValue) && !isDecimalExpression(fixedValue)) {
                locks.put(rule.baseKey, fixedValue);
                return;
            }
        }
    }

    private static void clearAffixLocks(Rule rule, String type, Map<String, String> locks) {
        if (rule.usesMultiSlot(type)) {
            locks.remove(rule.key(type, 1));
            return;
        }
        int max = "prefix".equals(type) ? rule.maxPrefix : rule.maxSuffix;
        for (int index = 1; index <= max; index++) {
            locks.remove(rule.key(type, index));
        }
    }

    private static boolean applyPurify(Rule rule, Map<String, String> locks) {
        boolean changed = false;
        if (!isBlank(rule.purifyQuality)) {
            changed = setLock(locks, rule.qualityKey, rule.purifyQuality) || changed;
        }
        changed = removeLock(locks, rule.corruptKey) || changed;
        return changed;
    }

    private static boolean isAffixRerollAction(String action) {
        return "reroll-any-affix".equalsIgnoreCase(action)
                || "reroll-prefix".equalsIgnoreCase(action)
                || "reroll-suffix".equalsIgnoreCase(action)
                || "reroll-prefix-index".equalsIgnoreCase(action)
                || "reroll-suffix-index".equalsIgnoreCase(action);
    }

    private static boolean isFixedRandomItem(ItemStack item, Map<String, String> locks) {
        return (locks != null && locks.containsKey(FIXED_RANDOM_GROUP_KEY))
                || itemTemplateReferencesRandomGroup(item, FIXED_RANDOM_GROUP_KEY);
    }

    private static boolean itemTemplateReferencesRandomGroup(ItemStack item, String key) {
        if (isEmpty(item) || isBlank(key)) {
            return false;
        }
        try {
            Class<?> sxItem = Class.forName("github.saukiya.sxitem.SXItem");
            Object itemManager = sxItem.getMethod("getItemManager").invoke(null);
            Object generator = itemManager.getClass().getMethod("getGenerator", ItemStack.class)
                    .invoke(itemManager, item);
            if (generator == null) {
                return false;
            }
            Object value = generator.getClass().getMethod("getConfig").invoke(generator);
            if (!(value instanceof ConfigurationSection)) {
                return false;
            }
            String token = "<s:" + key + ">";
            String onlyToken = "<s_only:" + key + ">";
            for (Object configured : ((ConfigurationSection) value).getValues(true).values()) {
                if (configuredValueContains(configured, token)
                        || configuredValueContains(configured, onlyToken)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean hasAffixTemplate(ItemStack item, Rule rule) {
        return hasAffixTemplate(item, rule, "prefix")
                || hasAffixTemplate(item, rule, "suffix");
    }

    private static boolean hasAffixTemplate(ItemStack item, Rule rule, String type) {
        return itemTemplateReferencesRandomGroup(item, rule.pool(type));
    }

    private static boolean configuredValueContains(Object value, String token) {
        if (value instanceof String) {
            return ((String) value).contains(token);
        }
        if (value instanceof Iterable) {
            for (Object child : (Iterable<?>) value) {
                if (configuredValueContains(child, token)) {
                    return true;
                }
            }
        }
        if (value instanceof Map) {
            for (Object child : ((Map<?, ?>) value).values()) {
                if (configuredValueContains(child, token)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasLockedValue(Map<String, String> locks, String key) {
        if (locks == null || isBlank(key)) {
            return false;
        }
        String value = locks.get(key);
        return !isBlank(value) && !"空".equals(normalize(value));
    }

    private static boolean isAlreadyUnique(ItemStack item, Map<String, String> locks, Rule rule) {
        if ("true".equalsIgnoreCase(locks.get(UNIQUE_GRANTED_KEY))
                || isUniqueSwitchValue(locks.get(rule.uniqueKey))
                || isUniqueSwitchValue(locks.get("暗金判断"))) {
            return true;
        }
        for (Map.Entry<String, String> entry : locks.entrySet()) {
            if (normalize(entry.getKey()).contains("暗金判断")
                    && isUniqueSwitchValue(entry.getValue())) {
                return true;
            }
        }
        return Rule.itemText(item).toLowerCase(java.util.Locale.ROOT).contains("stattrak*");
    }

    private static boolean isUniqueSwitchValue(String value) {
        String normalized = normalize(value).toLowerCase(java.util.Locale.ROOT);
        return normalized.contains("stattrak*") || "暗金".equals(normalized);
    }

    private static List<String> fixedRandomAffixKeys(Map<String, String> locks) {
        List<String> result = new ArrayList<String>();
        result.addAll(fixedRandomAffixKeys("prefix", locks));
        result.addAll(fixedRandomAffixKeys("suffix", locks));
        return result;
    }

    private static List<String> combinedAffixKeys(Rule rule, Map<String, String> locks) {
        List<String> result = new ArrayList<String>(rule.allAffixKeys(locks));
        result.addAll(fixedRandomAffixKeys(locks));
        return result;
    }

    private static List<String> combinedAffixKeys(String type, Rule rule, Map<String, String> locks) {
        List<String> result = new ArrayList<String>(rule.filledKeys(type, locks));
        result.addAll(fixedRandomAffixKeys(type, locks));
        return result;
    }

    private static List<String> rerollableAffixKeys(ItemStack item, Rule rule, Map<String, String> locks) {
        List<String> result = new ArrayList<String>();
        result.addAll(rerollableAffixKeys(item, "prefix", rule, locks));
        result.addAll(rerollableAffixKeys(item, "suffix", rule, locks));
        return result;
    }

    private static List<String> rerollableAffixKeys(ItemStack item, String type,
            Rule rule, Map<String, String> locks) {
        if (isFixedRandomItem(item, locks) && !hasAffixTemplate(item, rule, type)) {
            return fixedRandomAffixKeys(type, locks);
        }
        return combinedAffixKeys(type, rule, locks);
    }

    private static boolean augmentLocksChanged(Map<String, String> previousLocks, Map<String, String> locks) {
        return !java.util.Objects.equals(previousLocks.get(AUGMENT_PREFIX_KEY), locks.get(AUGMENT_PREFIX_KEY))
                || !java.util.Objects.equals(previousLocks.get(AUGMENT_SUFFIX_KEY), locks.get(AUGMENT_SUFFIX_KEY));
    }

    private static List<String> fixedRandomAffixKeys(String type, Map<String, String> locks) {
        List<String> result = new ArrayList<String>();
        String key = augmentKey(type);
        List<String> values = splitValues(locks.get(key));
        for (int index = 0; index < values.size(); index++) {
            if (!isBlank(values.get(index)) && !"空".equals(normalize(values.get(index)))) {
                result.add(slotKey(key, index));
            }
        }
        return result;
    }

    private static boolean rerollFixedRandomIndex(ItemStack item, String type, int index,
            Rule rule, Map<String, String> locks) {
        if (!hasAffixTemplate(item, rule, type)) {
            return index == 1
                    && rerollOneSlot(fixedRandomAffixKeys(type, locks), rule, locks);
        }
        String ordinary = rule.slotReference(type, index);
        SlotRef ordinaryRef = SlotRef.from(ordinary);
        String ordinaryValue = ordinaryRef.index >= 0
                ? valueAt(locks.get(ordinaryRef.key), ordinaryRef.index)
                : locks.get(ordinaryRef.key);
        if (!isBlank(ordinaryValue) && !"空".equals(normalize(ordinaryValue))) {
            return rerollOneSlot(Collections.singletonList(ordinary), rule, locks);
        }
        return index == 1
                && rerollOneSlot(fixedRandomAffixKeys(type, locks), rule, locks);
    }

    private static ItemStack applyFixedRandomAffixChanges(Player player, ItemStack equip, Rule rule,
            Map<String, String> previousLocks, Map<String, String> locks) {
        ItemStack result = equip.clone();
        ItemMeta meta = result.getItemMeta();
        if (meta == null) {
            return null;
        }
        List<String> lore = meta.hasLore() && meta.getLore() != null
                ? new ArrayList<String>(meta.getLore()) : new ArrayList<String>();
        boolean changed = replaceFixedRandomAugmentLore(player, result, rule, previousLocks, locks,
                "prefix", lore);
        changed = replaceFixedRandomAugmentLore(player, result, rule, previousLocks, locks,
                "suffix", lore) || changed;
        if (!changed) {
            return null;
        }
        meta.setLore(lore);
        result.setItemMeta(meta);
        writeLockData(result, locks);
        return result;
    }

    private static boolean replaceFixedRandomAugmentLore(Player player, ItemStack item, Rule rule,
            Map<String, String> previousLocks, Map<String, String> locks, String type,
            List<String> lore) {
        String key = augmentKey(type);
        List<String> before = splitValues(previousLocks.get(key));
        List<String> after = splitValues(locks.get(key));
        int size = Math.max(before.size(), after.size());
        boolean changed = false;
        for (int index = 0; index < size; index++) {
            String oldValue = index < before.size() ? before.get(index) : null;
            String newValue = index < after.size() ? after.get(index) : null;
            if (isBlank(newValue) || java.util.Objects.equals(oldValue, newValue)) {
                continue;
            }
            String oldLine = renderAffixLore(player, item, previousLocks, oldValue);
            String newLine = renderAffixLore(player, item, locks, newValue);
            int start = findAffixBlockStart(lore);
            int end = findAffixBlockEnd(lore, start);
            int loreIndex = findNormalizedLoreIndex(lore, start, end, oldLine);
            if (loreIndex < 0) {
                loreIndex = findNormalizedLoreIndex(lore, 0, lore.size(), oldLine);
            }
            if (loreIndex < 0) {
                int insert = findAugmentInsertIndex(lore, type, rule, locks);
                lore.add(Math.max(0, Math.min(insert, lore.size())), newLine);
            } else {
                lore.set(loreIndex, newLine);
            }
            changed = true;
        }
        return changed;
    }

    private static int findNormalizedLoreIndex(List<String> lore, int start, int end, String target) {
        String normalizedTarget = normalize(target);
        for (int index = Math.max(0, start); index < Math.min(end, lore.size()); index++) {
            if (normalize(lore.get(index)).equals(normalizedTarget)) {
                return index;
            }
        }
        return -1;
    }

    private static ItemStack applyAffixLockChanges(Player player, ItemStack equip, Rule rule,
            Map<String, String> previousLocks, Map<String, String> locks) {
        ItemStack result = equip.clone();
        ItemMeta meta = result.getItemMeta();
        if (meta == null || !meta.hasLore() || meta.getLore() == null) {
            return null;
        }
        List<String> lore = new ArrayList<String>(meta.getLore());
        int start = findAffixBlockStart(lore);
        int end = findAffixBlockEnd(lore, start);
        if (start < 0 || end <= start) {
            start = 0;
            end = lore.size();
        }

        boolean changed = replaceChangedAffixSlots(player, result, rule, previousLocks, locks,
                "prefix", lore, start, end);
        changed = replaceChangedAffixSlots(player, result, rule, previousLocks, locks,
                "suffix", lore, start, end) || changed;
        if (!changed) {
            return null;
        }
        meta.setLore(lore);
        result.setItemMeta(meta);
        writeLockData(result, locks);
        return result;
    }

    private static boolean replaceChangedAffixSlots(Player player, ItemStack item, Rule rule,
            Map<String, String> previousLocks, Map<String, String> locks, String type,
            List<String> lore, int start, int end) {
        String key = rule.key(type, 1);
        List<String> before = splitValues(previousLocks.get(key));
        List<String> after = splitValues(locks.get(key));
        int size = Math.max(before.size(), after.size());
        boolean changed = false;
        for (int index = 0; index < size; index++) {
            String oldValue = index < before.size() ? before.get(index) : null;
            String newValue = index < after.size() ? after.get(index) : null;
            if (isBlank(newValue) || java.util.Objects.equals(oldValue, newValue)) {
                continue;
            }
            String line = renderAffixLore(player, item, locks, newValue);
            int loreIndex = -1;
            if (!isBlank(oldValue)) {
                String oldLine = renderAffixLore(player, item, previousLocks, oldValue);
                loreIndex = findNormalizedLoreIndex(lore, start, end, oldLine);
                if (loreIndex < 0) {
                    loreIndex = findNormalizedLoreIndex(lore, 0, lore.size(), oldLine);
                }
            }
            if (loreIndex < 0) {
                loreIndex = expectedAffixLoreIndex(rule, type, index, locks, start, end);
            }
            if (loreIndex < 0 || loreIndex >= lore.size()) {
                return false;
            }
            lore.set(loreIndex, line);
            changed = true;
        }
        return changed;
    }

    private static int expectedAffixLoreIndex(Rule rule, String type, int slotIndex,
            Map<String, String> locks, int start, int end) {
        int offset = slotIndex;
        if ("suffix".equals(type)) {
            offset += rule.currentAffixLimit("prefix", locks);
            offset += countValues(locks.get(AUGMENT_PREFIX_KEY));
        }
        int index = start + offset;
        return index < end ? index : -1;
    }

    private static void preserveExistingAffixLore(ItemStack item, Rule rule, Map<String, String> locks) {
        if (isEmpty(item) || !item.hasItemMeta()) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasLore() || meta.getLore() == null) {
            return;
        }
        List<String> lore = meta.getLore();
        int start = findAffixBlockStart(lore);
        int end = findAffixBlockEnd(lore, start);
        if (start < 0 || end <= start) {
            return;
        }
        List<String> affixes = new ArrayList<String>();
        for (int i = start; i < end; i++) {
            String value = cleanAffixLoreValue(lore.get(i));
            if (!isBlank(value)) {
                affixes.add(value);
            }
        }
        if (affixes.isEmpty()) {
            return;
        }
        int prefixLimit = Math.min(rule.currentAffixLimit("prefix", locks), affixes.size());
        int suffixLimit = Math.min(rule.currentAffixLimit("suffix", locks), Math.max(0, affixes.size() - prefixLimit));
        mergeExistingAffixValues(rule.key("prefix", 1), affixes.subList(0, prefixLimit), locks);
        mergeExistingAffixValues(rule.key("suffix", 1), affixes.subList(prefixLimit, prefixLimit + suffixLimit), locks);
    }

    private static void restoreExistingAffixLore(ItemStack source, ItemStack result) {
        if (isEmpty(source) || isEmpty(result) || !source.hasItemMeta() || !result.hasItemMeta()) {
            return;
        }
        ItemMeta sourceMeta = source.getItemMeta();
        ItemMeta resultMeta = result.getItemMeta();
        if (sourceMeta == null || resultMeta == null || !sourceMeta.hasLore() || !resultMeta.hasLore()) {
            return;
        }
        List<String> sourceLore = sourceMeta.getLore();
        List<String> resultLore = resultMeta.getLore();
        if (sourceLore == null || resultLore == null) {
            return;
        }
        int sourceStart = findAffixBlockStart(sourceLore);
        int sourceEnd = findAffixBlockEnd(sourceLore, sourceStart);
        int resultStart = findAffixBlockStart(resultLore);
        int resultEnd = findAffixBlockEnd(resultLore, resultStart);
        if (sourceStart < 0 || sourceEnd <= sourceStart || resultStart < 0 || resultEnd < resultStart) {
            return;
        }
        List<String> originalAffixes = new ArrayList<String>(sourceLore.subList(sourceStart, sourceEnd));
        resultLore.subList(resultStart, resultEnd).clear();
        resultLore.addAll(resultStart, originalAffixes);
        resultMeta.setLore(resultLore);
        result.setItemMeta(resultMeta);
    }

    private static void mergeExistingAffixValues(String key, List<String> existingLoreValues, Map<String, String> locks) {
        if (isBlank(key) || existingLoreValues == null || existingLoreValues.isEmpty()) {
            return;
        }
        List<String> values = splitValues(locks.get(key));
        for (int i = 0; i < existingLoreValues.size(); i++) {
            String value = existingLoreValues.get(i);
            if (isBlank(value)) {
                continue;
            }
            if (i < values.size()) {
                if (isBlank(values.get(i)) || "\u7a7a".equals(normalize(values.get(i)))) {
                    values.set(i, value);
                }
            } else if (!values.contains(value)) {
                values.add(value);
            }
        }
        if (!values.isEmpty()) {
            locks.put(key, joinValues(values));
        }
    }

    private static ItemStack applyAugmentAffix(Player player, ItemStack equip, ConfigurationSection section, Rule rule, Map<String, String> locks) {
        int maxUses = section.getInt("max-uses", 2);
        int prefixCount = countValues(locks.get(AUGMENT_PREFIX_KEY));
        int suffixCount = countValues(locks.get(AUGMENT_SUFFIX_KEY));
        int actualUses = prefixCount + suffixCount;
        if (actualUses >= maxUses) {
            player.sendMessage(lang("no-result", "没有可采用的重铸结果"));
            return null;
        }

        String type;
        if (prefixCount == 0) {
            type = "prefix";
        } else if (suffixCount == 0) {
            type = "suffix";
        } else {
            player.sendMessage(lang("no-result", "该装备的点金石前缀和后缀都已存在"));
            return null;
        }
        String key = augmentKey(type);
        String value = appendAugmentRandomValue(rule, type, key, rule.pool(type), locks);
        if (isBlank(value)) {
            player.sendMessage(lang("no-result", "没有可采用的重铸结果"));
            return null;
        }
        // Reconcile stale counters from older versions with the actual saved values.
        locks.put(AUGMENT_USE_KEY, String.valueOf(Math.min(maxUses, actualUses + 1)));

        ItemStack result = equip.clone();
        writeLockData(result, locks);
        insertAugmentLore(player, result, type, value, rule, locks);
        restoreOverflowAffixLore(player, result, rule, locks);
        return result;
    }

    private static boolean addRandomAffix(Rule rule, Map<String, String> locks) {
        List<String> candidates = new ArrayList<String>();
        if (rule.firstEmptyIndex("prefix", locks) > 0) {
            candidates.add("prefix");
        }
        if (rule.firstEmptyIndex("suffix", locks) > 0) {
            candidates.add("suffix");
        }
        if (candidates.isEmpty()) {
            return false;
        }
        String type = candidates.get(RANDOM.nextInt(candidates.size()));
        int index = rule.firstEmptyIndex(type, locks);
        if (rule.usesMultiSlot(type)) {
            return appendRandomFromPool(rule.key(type, 1), rule.pool(type), locks);
        }
        return setRandomFromPool(rule.key(type, index), rule.pool(type), locks);
    }

    private static boolean fillTo(String type, int target, Rule rule, Map<String, String> locks) {
        boolean changed = false;
        if (rule.usesMultiSlot(type)) {
            String key = rule.key(type, 1);
            while (countValues(locks.get(key)) < target) {
                if (!appendRandomFromPool(key, rule.pool(type), locks)) {
                    break;
                }
                changed = true;
            }
            return changed;
        }
        for (int i = 1; i <= target; i++) {
            String key = rule.key(type, i);
            if (isBlank(locks.get(key)) || "空".equals(locks.get(key))) {
                changed = setRandomFromPool(key, rule.pool(type), locks) || changed;
            }
        }
        return changed;
    }

    private static boolean rerollOne(List<String> keys, Rule rule, Map<String, String> locks) {
        List<String> filled = new ArrayList<String>();
        for (String key : keys) {
            if (!isBlank(key) && !isBlank(locks.get(key)) && !"空".equals(locks.get(key))) {
                filled.add(key);
            }
        }
        if (filled.isEmpty()) {
            return false;
        }
        Collections.shuffle(filled, RANDOM);
        for (String key : filled) {
            SlotRef ref = SlotRef.from(key);
            if (setRandomFromPool(ref.key, rule.poolForKey(ref.key), locks, ref.index)) {
                return true;
            }
        }
        return false;
    }

    private static boolean rerollOneSlot(List<String> keys, Rule rule, Map<String, String> locks) {
        List<String> filled = new ArrayList<String>();
        for (String key : keys) {
            SlotRef ref = SlotRef.from(key);
            String value = ref.index >= 0 ? valueAt(locks.get(ref.key), ref.index) : locks.get(ref.key);
            if (!isBlank(ref.key) && !isBlank(value)) {
                filled.add(key);
            }
        }
        if (filled.isEmpty()) {
            return false;
        }
        Collections.shuffle(filled, RANDOM);
        for (String key : filled) {
            SlotRef ref = SlotRef.from(key);
            if (setRandomFromPool(ref.key, rule.poolForKey(ref.key), locks, ref.index)) {
                return true;
            }
        }
        return false;
    }

    private static boolean rerollBase(Player player, ItemStack equip, Rule rule, Map<String, String> locks) {
        if (isBlank(rule.baseKey) || isBlank(rule.basePool)) {
            return false;
        }
        String oldValue = locks.get(rule.baseKey);
        for (int attempt = 0; attempt < 20; attempt++) {
            String candidate = randomValue(rule.basePool);
            String fixedValue = resolveBaseValue(player, equip, locks, candidate);
            if (isBlank(fixedValue) || isDecimalExpression(fixedValue)) {
                continue;
            }
            if (!fixedValue.equals(oldValue)) {
                return setLock(locks, rule.baseKey, fixedValue);
            }
        }
        return false;
    }

    private static boolean rerollRandomGroup(Player player, ItemStack equip,
            ConfigurationSection section, Map<String, String> locks) {
        String key = section.getString("key", "固定词条roll值").trim();
        String pool = section.getString("pool", key).trim();
        if (isBlank(key) || isBlank(pool) || isBlank(locks.get(key))) {
            if (isBlank(key) || isBlank(pool) || !hasRandomGroup(equip, pool)) {
                return false;
            }
        }
        String oldValue = locks.get(key);
        for (int attempt = 0; attempt < 20; attempt++) {
            String candidate = randomValue(player, equip, pool, Collections.<String>emptyList());
            String fixedValue = resolveBaseValue(player, equip, locks, candidate);
            if (isBlank(fixedValue) || isDecimalExpression(fixedValue)) {
                continue;
            }
            if (isBlank(oldValue) || !fixedValue.equals(oldValue)) {
                return setLock(locks, key, fixedValue);
            }
        }
        return false;
    }

    private static boolean rerollGodForgeExtra(Player player, ItemStack equip,
            ConfigurationSection section, Map<String, String> locks) {
        String type = GodForgeDustPolicy.detectWeaponType(Rule.itemText(equip));
        if (isBlank(type)) {
            return false;
        }
        String pool = section.getString("pools." + type,
                "神铸" + type + "额外词条池").trim();
        if (isBlank(pool)) {
            return false;
        }
        String key = stripPoolSyntax(pool);
        captureGodForgeCompletionLock(player, equip, locks);
        captureRandomGroupLocks(player, equip, key, locks, true);
        String existing = locks.get(key);
        String replacement = GodForgeDustPolicy.replaceOne(existing,
                excluded -> randomValue(player, equip, pool, excluded), RANDOM);
        if (isBlank(replacement) || replacement.equals(existing)) {
            return false;
        }
        locks.put(key, replacement);
        return true;
    }

    private static void captureGodForgeCompletionLock(Player player, ItemStack item,
            Map<String, String> locks) {
        final String key = "神铸完整度";
        if (hasLockedValue(locks, key)) {
            return;
        }
        List<String> configuredLore = readConfiguredLore(item);
        if (configuredLore.isEmpty() || !item.hasItemMeta() || item.getItemMeta() == null
                || !item.getItemMeta().hasLore() || item.getItemMeta().getLore() == null) {
            return;
        }
        List<String> currentLore = item.getItemMeta().getLore();
        List<String> candidates = readRandomCandidates(item, key);
        String token = "<l:<l:" + key + ">显示>";
        for (String template : configuredLore) {
            if (!template.contains(token)) {
                continue;
            }
            String displayed = findLoreByPrefix(currentLore, stableLorePrefix(template));
            if (displayed == null) {
                continue;
            }
            for (String candidate : candidates) {
                String matched = matchDisplayedRandomValue(player, item, locks, key,
                        candidate, template, displayed);
                if (!isBlank(matched)) {
                    locks.put(key, matched);
                    return;
                }
            }
        }
        // Older items may not retain the completion random group in SX-Item's
        // Lock compound. The rendered level is still authoritative.
        String completionPrefix = normalize("神铸完整度:");
        for (String line : currentLore) {
            String normalized = normalize(line);
            if (normalized.startsWith(completionPrefix)
                    && normalized.length() > completionPrefix.length()) {
                locks.put(key, normalized.substring(completionPrefix.length()));
                return;
            }
        }
    }

    private static void captureRandomGroupLocks(Player player, ItemStack item,
            String key, Map<String, String> locks) {
        captureRandomGroupLocks(player, item, key, locks, false);
    }

    private static void captureRandomGroupLocks(Player player, ItemStack item,
            String key, Map<String, String> locks, boolean useVisibleSectionFallback) {
        if (isEmpty(item) || isBlank(key) || locks == null) {
            return;
        }
        List<String> configuredLore = readConfiguredLore(item);
        if (configuredLore.isEmpty() || !item.hasItemMeta() || item.getItemMeta() == null
                || !item.getItemMeta().hasLore() || item.getItemMeta().getLore() == null) {
            return;
        }
        List<String> currentLore = item.getItemMeta().getLore();
        List<String> values = GodForgeDustPolicy.split(locks.get(key));
        List<String> candidates = readRandomCandidates(item, key);
        Set<Integer> usedLoreLines = new java.util.HashSet<Integer>();
        int matchedCount = 0;
        for (String template : configuredLore) {
            if (!GodForgeDustPolicy.hasPoolToken(template, key)) {
                continue;
            }
            for (int index = 0; index < currentLore.size(); index++) {
                if (usedLoreLines.contains(Integer.valueOf(index))) {
                    continue;
                }
                String displayed = currentLore.get(index);
                String matched = null;
                for (String candidate : candidates) {
                    matched = matchDisplayedRandomValue(player, item, locks, key,
                            candidate, template, displayed);
                    if (!isBlank(matched)) {
                        break;
                    }
                }
                if (!isBlank(matched)) {
                    usedLoreLines.add(Integer.valueOf(index));
                    matchedCount++;
                    if (matchedCount > values.size()) {
                        values.add(matched);
                    }
                    break;
                }
            }
        }
        // Some older SX-Item items have no readable random node in the item
        // generator. When the four visible lines still align with the source
        // Lore, preserve their rendered values instead of losing the group.
        if (values.isEmpty() && currentLore.size() == configuredLore.size()) {
            for (int index = 0; index < configuredLore.size(); index++) {
                if (GodForgeDustPolicy.hasPoolToken(configuredLore.get(index), key)
                        && !isBlank(currentLore.get(index))) {
                    values.add(currentLore.get(index));
                }
            }
        }
        List<String> visibleSection = useVisibleSectionFallback
                ? findVisibleGodForgeSection(currentLore) : Collections.<String>emptyList();
        if (!visibleSection.isEmpty() && visibleSection.size() > values.size()) {
            // Conditional b: lines disappear from the rendered Lore, so the
            // source and result lists are not always index-aligned. Preserve
            // the visible section as the ordered s_only replay list.
            values = new ArrayList<String>(visibleSection);
        }
        if (!values.isEmpty()) {
            locks.put(key, GodForgeDustPolicy.join(values));
        }
    }

    private static void captureGodForgeRandomLocks(Player player, ItemStack item,
            Map<String, String> locks) {
        String type = GodForgeDustPolicy.detectWeaponType(Rule.itemText(item));
        if (isBlank(type)) {
            return;
        }
        ConfigurationSection dust = config().getConfigurationSection("reforge.神铸置换粉尘");
        String pool = dust == null ? "神铸" + type + "额外词条池"
                : dust.getString("pools." + type, "神铸" + type + "额外词条池");
        if (isBlank(pool)) {
            return;
        }
        captureGodForgeCompletionLock(player, item, locks);
        captureRandomGroupLocks(player, item, stripPoolSyntax(pool), locks);
    }

    private static List<String> findVisibleGodForgeSection(List<String> lore) {
        if (lore == null || lore.isEmpty()) {
            return Collections.emptyList();
        }
        List<List<String>> sections = new ArrayList<List<String>>();
        List<String> current = new ArrayList<String>();
        for (String line : lore) {
            if (isBlank(normalize(line))) {
                if (!current.isEmpty()) {
                    sections.add(current);
                    current = new ArrayList<String>();
                }
            } else {
                current.add(line);
            }
        }
        if (!current.isEmpty()) {
            sections.add(current);
        }
        for (int index = 0; index + 1 < sections.size(); index++) {
            List<String> section = sections.get(index);
            List<String> next = sections.get(index + 1);
            if (section.size() >= 1 && section.size() <= 4
                    && normalize(next.get(0)).contains("获得技能")) {
                return section;
            }
        }
        return Collections.emptyList();
    }


    private static boolean rerollFoundationGroups(Player player, ItemStack equip,
            ConfigurationSection section, Map<String, String> locks) {
        List<String> keys = section.getStringList("keys");
        List<String> pools = section.getStringList("pools");
        if (keys.isEmpty()) {
            keys = Arrays.asList(FOUNDATION_RANDOM_GROUPS);
        }
        boolean changed = false;
        for (int index = 0; index < keys.size(); index++) {
            String key = keys.get(index);
            String pool = index < pools.size() ? pools.get(index) : key;
            if (isBlank(key) || isBlank(pool)) {
                continue;
            }
            String oldValue = locks.get(key);
            for (int attempt = 0; attempt < 20; attempt++) {
                List<String> excluded = isBlank(oldValue)
                        ? Collections.<String>emptyList()
                        : Collections.singletonList(oldValue);
                String candidate = randomValue(player, equip, pool, excluded);
                if (isBlank(candidate) || candidate.equals(oldValue)) {
                    continue;
                }
                locks.put(key, candidate);
                changed = true;
                break;
            }
        }
        return changed;
    }

    private static boolean rerollOrFillSlot(String type, int index, Rule rule, Map<String, String> locks) {
        int limit = rule.currentAffixLimit(type);
        if (index < 1 || index > limit) {
            return false;
        }
        if (rule.usesMultiSlot(type)) {
            return setRandomFromPool(rule.key(type, 1), rule.pool(type), locks, index - 1);
        }
        return setRandomFromPool(rule.key(type, index), rule.pool(type), locks);
    }

    private static boolean rerollAnyByQuality(Rule rule, Map<String, String> locks) {
        List<String> types = new ArrayList<String>();
        if (rule.currentAffixLimit("prefix") > 0) {
            types.add("prefix");
        }
        if (rule.currentAffixLimit("suffix") > 0) {
            types.add("suffix");
        }
        if (types.isEmpty()) {
            return false;
        }
        Collections.shuffle(types, RANDOM);
        for (String type : types) {
            if (rerollRandomByQuality(type, rule, locks)) {
                return true;
            }
        }
        return false;
    }

    private static boolean rerollRandomByQuality(String type, Rule rule, Map<String, String> locks) {
        int limit = rule.currentAffixLimit(type);
        if (limit <= 0) {
            return false;
        }
        List<Integer> indices = new ArrayList<Integer>();
        for (int index = 1; index <= limit; index++) {
            indices.add(Integer.valueOf(index));
        }
        Collections.shuffle(indices, RANDOM);
        for (Integer index : indices) {
            if (rerollOrFillSlot(type, index.intValue(), rule, locks)) {
                return true;
            }
        }
        return false;
    }

    private static boolean applyLegacy(Reforge reforge, Map<String, String> locks) {
        boolean changed = false;
        if (reforge.getFixed() != null) {
            for (Map.Entry<String, String> entry : reforge.getFixed().entrySet()) {
                changed = setLock(locks, entry.getKey(), entry.getValue()) || changed;
            }
        }
        changed = rerollConfigured(reforge.getRandom(), locks) || changed;
        changed = rerollConfigured(reforge.getRandomOne(), locks) || changed;
        return changed;
    }

    private static boolean rerollConfigured(List<String> keys, Map<String, String> locks) {
        if (keys == null || keys.isEmpty()) {
            return false;
        }
        boolean changed = false;
        for (String key : keys) {
            changed = setRandomFromPool(key, key + "池", locks) || changed;
        }
        return changed;
    }

    private static boolean setRandomFromPool(String key, String pool, Map<String, String> locks) {
        return setRandomFromPool(key, pool, locks, -1);
    }

    private static boolean setRandomFromPool(String key, String pool, Map<String, String> locks, int slotIndex) {
        if (isBlank(key) || isBlank(pool)) {
            return false;
        }
        if (slotIndex >= 0) {
            List<String> values = splitValues(locks.get(key));
            while (slotIndex >= values.size()) {
                String padding = randomValue(pool, values);
                if (isBlank(padding)) {
                    return false;
                }
                values.add(padding);
            }
            List<String> excluded = new ArrayList<String>(values);
            excluded.remove(slotIndex);
            excluded.add(values.get(slotIndex));
            String value = randomValue(pool, excluded);
            if (isBlank(value) || value.equals(values.get(slotIndex))) {
                return false;
            }
            values.set(slotIndex, value);
            return setLock(locks, key, joinValues(values));
        }
        String current = locks.get(key);
        List<String> excluded = isBlank(current)
                ? Collections.<String>emptyList()
                : Collections.singletonList(current);
        String value = randomValue(pool, excluded);
        if (isBlank(value) || "空".equals(value)) {
            return false;
        }
        return setLock(locks, key, value);
    }

    private static boolean appendRandomFromPool(String key, String pool, Map<String, String> locks) {
        return !isBlank(appendRandomValue(key, pool, locks));
    }

    private static String appendRandomValue(String key, String pool, Map<String, String> locks) {
        if (isBlank(key) || isBlank(pool)) {
            return null;
        }
        List<String> values = splitValues(locks.get(key));
        String value = randomValue(pool, values);
        if (isBlank(value)) {
            return null;
        }
        values.add(value);
        setLock(locks, key, joinValues(values));
        return value;
    }

    private static String appendAugmentRandomValue(Rule rule, String type, String key, String pool, Map<String, String> locks) {
        if (isBlank(key) || isBlank(pool)) {
            return null;
        }
        List<String> excluded = new ArrayList<String>();
        excluded.addAll(splitValues(locks.get(rule.key(type, 1))));
        excluded.addAll(splitValues(locks.get(key)));
        String value = randomValue(pool, excluded);
        if (isBlank(value) || "空".equals(normalize(value))) {
            return null;
        }
        List<String> values = splitValues(locks.get(key));
        values.add(value);
        locks.put(key, joinValues(values));
        return value;
    }

    private static String augmentKey(String type) {
        return "prefix".equals(type) ? AUGMENT_PREFIX_KEY : AUGMENT_SUFFIX_KEY;
    }

    private static void removeAugmentData(Rule rule, Map<String, String> locks) {
        locks.remove(AUGMENT_USE_KEY);
        locks.remove(AUGMENT_PREFIX_KEY);
        locks.remove(AUGMENT_SUFFIX_KEY);
        trimAffixLock(rule, "prefix", locks);
        trimAffixLock(rule, "suffix", locks);
    }

    private static void trimAffixLock(Rule rule, String type, Map<String, String> locks) {
        int limit = rule.currentAffixLimit(type, locks);
        if (rule.usesMultiSlot(type)) {
            String key = rule.key(type, 1);
            List<String> values = splitValues(locks.get(key));
            if (values.size() > limit) {
                values = new ArrayList<String>(values.subList(0, Math.max(0, limit)));
            }
            if (values.isEmpty()) {
                locks.remove(key);
            } else {
                locks.put(key, joinValues(values));
            }
            return;
        }
        int max = "prefix".equals(type) ? rule.maxPrefix : rule.maxSuffix;
        for (int index = limit + 1; index <= max; index++) {
            locks.remove(rule.key(type, index));
        }
    }

    private static boolean setLock(Map<String, String> locks, String key, String value) {
        if (isBlank(key) || value == null || value.equals(locks.get(key))) {
            return false;
        }
        locks.put(key, value);
        return true;
    }

    private static boolean removeLock(Map<String, String> locks, String key) {
        return !isBlank(key) && locks.remove(key) != null;
    }

    private static ItemStack regenerate(Player player, ItemStack source, Map<String, String> locks) {
        return regenerate(player, source, locks, null);
    }

    private static ItemStack regenerate(Player player, ItemStack source, Map<String, String> locks, Rule generatedAffixRule) {
        try {
            IGenerator generator = SXItem.getItemManager().getGenerator(source);
            if (generator == null) {
                return null;
            }
            Map<?, ?> randomMap = readRandomMap(generator);
            Map<String, String> renderLocks = new LinkedHashMap<String, String>(locks);
            // A quality/corruption operation may add a newly visible s_only slot.
            // Existing slots still replay from Lock, while only missing slots are
            // allowed to be generated once and then copied back into the Lock map.
            // All ordinary rerolls keep strict replay and fail closed on incomplete data.
            boolean allowNewAffixSlots = generatedAffixRule != null;
            LockedExpressionHandler handler = new LockedExpressionHandler(player, (Map) randomMap, renderLocks, allowNewAffixSlots);
            ItemStack result = SXItem.getItemManager().getItem(generator, player, handler);
            if (isEmpty(result)) {
                return null;
            }
            if (generatedAffixRule != null) {
                copyGeneratedAffixLocks(generatedAffixRule, renderLocks, locks);
            }
            result.setAmount(source.getAmount());
            keepRuneLoreLines(source, result);
            writeLockData(result, renderLocks);
            return result;
        } catch (Throwable throwable) {
            Bukkit.getLogger().warning("[ChaReforge] Failed to regenerate SX-Item: " + throwable.getClass().getName() + ": " + throwable.getMessage());
            return null;
        }
    }

    private static void copyGeneratedAffixLocks(Rule rule, Map<String, String> generated, Map<String, String> locks) {
        copyGeneratedLock(rule.key("prefix", 1), generated, locks);
        copyGeneratedLock(rule.key("suffix", 1), generated, locks);
        copyGeneratedLock(rule.corruptKey, generated, locks);
    }

    private static void copyGeneratedLock(String key, Map<String, String> generated, Map<String, String> locks) {
        if (isBlank(key)) {
            return;
        }
        String value = generated.get(key);
        if (!isBlank(value) && !"空".equals(normalize(value))) {
            locks.put(key, value);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<?, ?> readRandomMap(Object generator) {
        try {
            Object value = generator.getClass().getMethod("getRandomMap").invoke(generator);
            if (value instanceof Map) {
                return (Map<?, ?>) value;
            }
        } catch (Throwable ignored) {
        }
        return Collections.emptyMap();
    }

    private static String randomValue(String pool) {
        return randomValue(pool, Collections.<String>emptyList());
    }

    private static String randomValue(String pool, List<String> excluded) {
        String randomKey = stripPoolSyntax(pool);
        try {
            Class<?> sxItem = Class.forName("github.saukiya.sxitem.SXItem");
            Object randomManager = sxItem.getMethod("getRandomManager").invoke(null);
            Method random = randomManager.getClass().getMethod("random", String.class);
            for (int i = 0; i < 60; i++) {
                Object value = random.invoke(randomManager, randomKey);
                String text = value == null ? null : String.valueOf(value);
                if (!isBlank(text) && !"\u7a7a".equals(text) && (excluded == null || !excluded.contains(text))) {
                    return text;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String randomValue(Player player, ItemStack source, String pool, List<String> excluded) {
        String randomKey = stripPoolSyntax(pool);
        Map<?, ?> localMap = readItemRandomMap(source);
        if (!localMap.isEmpty()) {
            try {
                for (int attempt = 0; attempt < 60; attempt++) {
                    LockedExpressionHandler handler = new LockedExpressionHandler(player,
                            (Map) localMap, new LinkedHashMap<String, String>());
                    String value = handler.random(randomKey);
                    if (!isBlank(value) && !"空".equals(value)
                            && (excluded == null || !excluded.contains(value))) {
                        return value;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return randomValue(pool, excluded);
    }

    private static boolean hasRandomGroup(ItemStack source, String pool) {
        String randomKey = stripPoolSyntax(pool);
        if (isBlank(randomKey)) {
            return false;
        }
        if (readItemRandomMap(source).containsKey(randomKey)) {
            return true;
        }
        try {
            Class<?> sxItem = Class.forName("github.saukiya.sxitem.SXItem");
            Object randomManager = sxItem.getMethod("getRandomManager").invoke(null);
            Object map = randomManager.getClass().getMethod("getMap").invoke(randomManager);
            return map instanceof Map && ((Map<?, ?>) map).containsKey(randomKey);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean captureFoundationLocks(ItemStack item, Map<String, String> locks) {
        if (isEmpty(item) || locks == null || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasLore() || meta.getLore() == null) {
            return false;
        }
        List<String> configuredLore = readConfiguredLore(item);
        if (configuredLore.isEmpty()) {
            return false;
        }
        List<String> currentLore = meta.getLore();
        boolean changed = false;
        for (String key : FOUNDATION_RANDOM_GROUPS) {
            List<String> candidates = readRandomCandidates(item, key);
            String existing = locks.get(key);
            if (containsExact(candidates, existing)) {
                continue;
            }
            String displayed = findConfiguredRandomValue(configuredLore, currentLore, key);
            String expression = matchRandomExpression(candidates,
                    isBlank(displayed) ? existing : displayed);
            if (!isBlank(expression) && !expression.equals(existing)) {
                locks.put(key, expression);
                changed = true;
            }
        }
        return changed;
    }

    private static boolean containsExact(List<String> values, String target) {
        if (values == null || isBlank(target)) {
            return false;
        }
        for (String value : values) {
            if (target.equals(value)) {
                return true;
            }
        }
        return false;
    }

    private static String matchRandomExpression(List<String> candidates, String displayed) {
        if (candidates == null || candidates.isEmpty() || isBlank(displayed)) {
            return null;
        }
        String current = normalize(displayed).trim();
        for (String candidate : candidates) {
            String template = normalize(candidate).trim();
            int expression = template.indexOf('<');
            String prefix = (expression < 0 ? template : template.substring(0, expression)).trim();
            if (!isBlank(prefix) && current.startsWith(prefix)) {
                return candidate;
            }
        }
        return null;
    }

    static List<String> readRandomCandidates(ItemStack item, String key) {
        Map<?, ?> randomMap = readItemRandomMap(item);
        Object node = randomMap.get(key);
        if (node == null) {
            try {
                Class<?> sxItem = Class.forName("github.saukiya.sxitem.SXItem");
                Object manager = sxItem.getMethod("getRandomManager").invoke(null);
                Object map = manager.getClass().getMethod("getMap").invoke(manager);
                if (map instanceof Map) {
                    node = ((Map<?, ?>) map).get(key);
                }
            } catch (Throwable ignored) {
            }
        }
        if (node == null) {
            return Collections.emptyList();
        }
        List<String> result = new ArrayList<String>();
        try {
            java.lang.reflect.Field listField = findField(node.getClass(), "list");
            if (listField != null) {
                listField.setAccessible(true);
                Object list = listField.get(node);
                if (list instanceof Iterable) {
                    for (Object tuple : (Iterable<?>) list) {
                        Object value = tuple.getClass().getMethod("b").invoke(tuple);
                        if (value != null) {
                            result.add(String.valueOf(value));
                        }
                    }
                }
            }
            if (result.isEmpty()) {
                java.lang.reflect.Field valueField = findField(node.getClass(), "value");
                if (valueField != null) {
                    valueField.setAccessible(true);
                    Object value = valueField.get(node);
                    if (value != null) {
                        result.add(String.valueOf(value));
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return result;
    }

    private static java.lang.reflect.Field findField(Class<?> type, String name) {
        Class<?> current = type;
        while (current != null) {
            try {
                return current.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            }
        }
        return null;
    }

    static List<String> readConfiguredLore(ItemStack item) {
        try {
            Class<?> sxItem = Class.forName("github.saukiya.sxitem.SXItem");
            Object itemManager = sxItem.getMethod("getItemManager").invoke(null);
            Object generator = itemManager.getClass().getMethod("getGenerator", ItemStack.class)
                    .invoke(itemManager, item);
            if (generator == null) {
                return Collections.emptyList();
            }
            Object config = generator.getClass().getMethod("getConfig").invoke(generator);
            if (!(config instanceof ConfigurationSection)) {
                return Collections.emptyList();
            }
            ConfigurationSection section = (ConfigurationSection) config;
            List<String> lore = section.getStringList("Lore");
            if (lore.isEmpty()) {
                lore = section.getStringList("lore");
            }
            return lore == null ? Collections.<String>emptyList() : lore;
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    private static String findConfiguredRandomValue(List<String> configuredLore,
            List<String> currentLore, String key) {
        String[] tokens = new String[] {"<s:" + key + ">", "<s_only:" + key + ">"};
        int size = Math.min(configuredLore.size(), currentLore.size());
        for (int index = 0; index < size; index++) {
            String template = normalize(configuredLore.get(index));
            String current = normalize(currentLore.get(index));
            for (String token : tokens) {
                int tokenIndex = template.indexOf(token);
                if (tokenIndex < 0) {
                    continue;
                }
                String prefix = template.substring(0, tokenIndex);
                String suffix = template.substring(tokenIndex + token.length());
                if (!current.startsWith(prefix) || !current.endsWith(suffix)) {
                    continue;
                }
                int valueStart = prefix.length();
                int valueEnd = current.length() - suffix.length();
                if (valueEnd <= valueStart) {
                    continue;
                }
                String value = current.substring(valueStart, valueEnd).trim();
                if (!isBlank(value) && !value.contains("<")) {
                    return value;
                }
            }
        }
        return null;
    }

    private static Map<?, ?> readItemRandomMap(ItemStack source) {
        if (isEmpty(source)) {
            return Collections.emptyMap();
        }
        try {
            Class<?> sxItem = Class.forName("github.saukiya.sxitem.SXItem");
            Object itemManager = sxItem.getMethod("getItemManager").invoke(null);
            Object generator = itemManager.getClass().getMethod("getGenerator", ItemStack.class).invoke(itemManager, source);
            return generator == null ? Collections.emptyMap() : readRandomMap(generator);
        } catch (Throwable ignored) {
            return Collections.emptyMap();
        }
    }

    static void normalizeDynamicBaseLock(Player player, ItemStack item, Map<String, String> locks) {
        if (player == null || isEmpty(item) || locks == null || locks.isEmpty()) {
            return;
        }
        Rule rule = Rule.from(new org.bukkit.configuration.file.YamlConfiguration(), locks, item);
        String current = locks.get(rule.baseKey);
        if (!isDecimalExpression(current)) {
            return;
        }
        String fixedValue = inferDisplayedBaseValue(player, item, locks, rule.baseKey, current);
        if (isBlank(fixedValue) || isDecimalExpression(fixedValue)) {
            fixedValue = resolveBaseValue(player, item, locks, current);
        }
        if (!isBlank(fixedValue) && !isDecimalExpression(fixedValue)) {
            locks.put(rule.baseKey, fixedValue);
        }
    }

    private static String inferDisplayedBaseValue(Player player, ItemStack item,
            Map<String, String> locks, String baseKey, String expression) {
        if (isEmpty(item) || !item.hasItemMeta() || item.getItemMeta() == null
                || !item.getItemMeta().hasLore() || item.getItemMeta().getLore() == null) {
            return null;
        }
        List<String> configuredLore = readConfiguredLore(item);
        List<String> currentLore = item.getItemMeta().getLore();
        String token = "<l:<l:品质>基数>";
        String range = expression.trim().substring(3, expression.trim().length() - 1);
        int separator = range.indexOf('_');
        if (separator <= 0 || separator >= range.length() - 1) {
            return null;
        }
        try {
            double minimum = Double.parseDouble(range.substring(0, separator).trim());
            double maximum = Double.parseDouble(range.substring(separator + 1).trim());
            for (String template : configuredLore) {
                if (!template.contains(token)) {
                    continue;
                }
                String prefix = stableLorePrefix(template);
                String displayed = findLoreByPrefix(currentLore, prefix);
                if (displayed == null) {
                    continue;
                }
                for (double value = minimum; value <= maximum + 0.0001D; value += 0.01D) {
                    String candidate = formatDecimal(value);
                    Map<String, String> testLocks = new LinkedHashMap<String, String>(locks);
                    testLocks.put(baseKey, candidate);
                    String rendered = renderExpression(player, item, testLocks, template);
                    if (normalize(rendered).equals(normalize(displayed))) {
                        return candidate;
                    }
                }
            }
        } catch (NumberFormatException ignored) {
        }
        return null;
    }

    private static String formatDecimal(double value) {
        double rounded = Math.round(value * 100.0D) / 100.0D;
        if (Math.rint(rounded) == rounded) {
            return String.format(java.util.Locale.ROOT, "%.1f", rounded);
        }
        return String.valueOf(rounded);
    }

    static String stableLorePrefix(String template) {
        String value = normalize(template);
        int expression = value.indexOf('<');
        return (expression < 0 ? value : value.substring(0, expression)).trim();
    }

    static String findLoreByPrefix(List<String> lore, String prefix) {
        if (lore == null || isBlank(prefix)) {
            return null;
        }
        for (String line : lore) {
            if (normalize(line).startsWith(prefix)) {
                return line;
            }
        }
        return null;
    }

    public static void captureStableRandomLocks(ItemStack item, Map<String, String> locks) {
        captureFoundationLocks(item, locks);
        captureFixedRandomLock(item, locks);
        captureAllSOnlyRandomLocks(item, locks);
    }

    private static void captureAllSOnlyRandomLocks(ItemStack item, Map<String, String> locks) {
        if (isEmpty(item) || locks == null) {
            return;
        }
        java.util.regex.Pattern token = java.util.regex.Pattern.compile("<s_only:([^<>]+)>");
        for (String line : readConfiguredLore(item)) {
            java.util.regex.Matcher matcher = token.matcher(line);
            while (matcher.find()) {
                String key = matcher.group(1).trim();
                if (!isBlank(key)) {
                    captureRandomGroupLocks(null, item, key, locks, false);
                }
            }
        }
    }

    private static void captureFixedRandomLock(ItemStack item, Map<String, String> locks) {
        if (isEmpty(item) || locks == null || hasLockedValue(locks, FIXED_RANDOM_GROUP_KEY)) {
            return;
        }
        List<String> configuredLore = readConfiguredLore(item);
        if (configuredLore.isEmpty() || !item.hasItemMeta() || item.getItemMeta() == null
                || !item.getItemMeta().hasLore() || item.getItemMeta().getLore() == null) {
            return;
        }
        List<String> currentLore = item.getItemMeta().getLore();
        List<String> candidates = readRandomCandidates(item, FIXED_RANDOM_GROUP_KEY);
        for (String template : configuredLore) {
            if (!template.contains("<s:" + FIXED_RANDOM_GROUP_KEY + ">")) {
                continue;
            }
            String displayed = findLoreByPrefix(currentLore, stableLorePrefix(template));
            if (displayed == null) {
                continue;
            }
            for (String candidate : candidates) {
                String matched = matchDisplayedRandomValue(null, item, locks,
                        FIXED_RANDOM_GROUP_KEY, candidate, template, displayed);
                if (!isBlank(matched)) {
                    locks.put(FIXED_RANDOM_GROUP_KEY, matched);
                    return;
                }
            }
        }
    }

    static String matchDisplayedRandomValue(Player player, ItemStack item,
            Map<String, String> locks, String key, String candidate,
            String template, String displayed) {
        if (!isDecimalExpression(candidate)) {
            Map<String, String> testLocks = new LinkedHashMap<String, String>(locks);
            testLocks.put(key, candidate);
            String rendered = renderExpression(player, item, testLocks, template);
            return normalize(rendered).equals(normalize(displayed)) ? candidate : null;
        }
        String range = candidate.trim().substring(3, candidate.trim().length() - 1);
        int separator = range.indexOf('_');
        try {
            double minimum = Double.parseDouble(range.substring(0, separator).trim());
            double maximum = Double.parseDouble(range.substring(separator + 1).trim());
            for (double value = minimum; value <= maximum + 0.0001D; value += 0.01D) {
                String fixed = formatDecimal(value);
                Map<String, String> testLocks = new LinkedHashMap<String, String>(locks);
                testLocks.put(key, fixed);
                String rendered = renderExpression(player, item, testLocks, template);
                if (normalize(rendered).equals(normalize(displayed))) {
                    return fixed;
                }
            }
        } catch (RuntimeException ignored) {
        }
        return null;
    }

    private static String resolveBaseValue(Player player, ItemStack item, Map<String, String> locks, String value) {
        if (isBlank(value)) {
            return null;
        }
        String resolved = renderExpression(player, item, locks, value);
        if (isDecimalExpression(resolved)) {
            resolved = resolveDecimalExpression(resolved);
        }
        return resolved;
    }

    private static boolean isDecimalExpression(String value) {
        if (isBlank(value)) {
            return false;
        }
        String text = value.trim();
        if (!text.startsWith("<d:") || !text.endsWith(">")) {
            return false;
        }
        String range = text.substring(3, text.length() - 1);
        int separator = range.indexOf('_');
        if (separator <= 0 || separator >= range.length() - 1) {
            return false;
        }
        try {
            Double.parseDouble(range.substring(0, separator).trim());
            Double.parseDouble(range.substring(separator + 1).trim());
            return true;
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    private static String resolveDecimalExpression(String expression) {
        String range = expression.trim().substring(3, expression.trim().length() - 1);
        int separator = range.indexOf('_');
        try {
            double minimum = Double.parseDouble(range.substring(0, separator).trim());
            double maximum = Double.parseDouble(range.substring(separator + 1).trim());
            double value = minimum + RANDOM.nextDouble() * (maximum - minimum);
            double rounded = Math.round(value * 100.0D) / 100.0D;
            return String.valueOf(rounded);
        } catch (NumberFormatException ignored) {
            return expression;
        }
    }

    private static String stripPoolSyntax(String pool) {
        String text = pool == null ? "" : pool.trim();
        if (text.startsWith("<s:") && text.endsWith(">")) {
            return text.substring(3, text.length() - 1);
        }
        return text;
    }

    private static List<String> splitValues(String value) {
        List<String> values = new ArrayList<String>();
        if (isBlank(value)) {
            return values;
        }
        int start = 0;
        int next;
        while ((next = value.indexOf(LockedExpressionHandler.MULTI_VALUE_SEPARATOR, start)) >= 0) {
            addValue(values, value.substring(start, next));
            start = next + LockedExpressionHandler.MULTI_VALUE_SEPARATOR.length();
        }
        addValue(values, value.substring(start));
        return values;
    }

    private static void addValue(List<String> values, String value) {
        if (!isBlank(value) && !"\u7a7a".equals(value)) {
            values.add(value);
        }
    }

    private static int countValues(String value) {
        return splitValues(value).size();
    }

    private static String valueAt(String value, int index) {
        List<String> values = splitValues(value);
        return index >= 0 && index < values.size() ? values.get(index) : null;
    }

    private static String joinValues(List<String> values) {
        StringBuilder builder = new StringBuilder();
        for (String value : values) {
            if (isBlank(value)) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(LockedExpressionHandler.MULTI_VALUE_SEPARATOR);
            }
            builder.append(value);
        }
        return builder.toString();
    }

    private static String slotKey(String key, int index) {
        return key + SLOT_SEPARATOR + index;
    }

    private static void keepRuneLoreLines(ItemStack oldItem, ItemStack result) {
        if (isEmpty(oldItem) || isEmpty(result) || !oldItem.hasItemMeta() || !result.hasItemMeta()) {
            return;
        }
        ItemMeta oldMeta = oldItem.getItemMeta();
        ItemMeta resultMeta = result.getItemMeta();
        if (oldMeta == null || resultMeta == null || !oldMeta.hasLore() || !resultMeta.hasLore()) {
            return;
        }
        List<String> oldLore = oldMeta.getLore();
        List<String> resultLore = resultMeta.getLore();
        if (oldLore == null || resultLore == null) {
            return;
        }
        List<String> runeLines = new ArrayList<String>();
        for (String line : oldLore) {
            if (isRuneLine(line)) {
                runeLines.add(line);
            }
        }
        if (runeLines.isEmpty()) {
            return;
        }
        List<String> merged = new ArrayList<String>(resultLore);
        int runeIndex = 0;
        boolean changed = false;
        for (int i = 0; i < merged.size() && runeIndex < runeLines.size(); i++) {
            if (isRuneLine(merged.get(i))) {
                String replacement = runeLines.get(runeIndex++);
                if (!replacement.equals(merged.get(i))) {
                    merged.set(i, replacement);
                    changed = true;
                }
            }
        }
        if (runeIndex < runeLines.size()) {
            int insert = findRuneInsertIndex(merged);
            merged.addAll(insert, runeLines.subList(runeIndex, runeLines.size()));
            changed = true;
        }
        if (changed) {
            resultMeta.setLore(merged);
            result.setItemMeta(resultMeta);
        }
    }

    private static boolean isRuneLine(String line) {
        return normalize(line).contains("符文");
    }

    private static int findRuneInsertIndex(List<String> lore) {
        for (int i = lore.size() - 1; i >= 0; i--) {
            String text = normalize(lore.get(i));
            if ("平凡".equals(text) || "奥术".equals(text) || "以太".equals(text) || "染噬".equals(text) || "极品".equals(text)) {
                return i;
            }
        }
        return lore.size();
    }

    private static void insertAugmentLore(Player player, ItemStack item, String type, String value, Rule rule, Map<String, String> locks) {
        if (isEmpty(item) || isBlank(value)) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }
        List<String> lore = meta.hasLore() && meta.getLore() != null ? new ArrayList<String>(meta.getLore()) : new ArrayList<String>();
        String line = renderAffixLore(player, item, locks, value);
        // Prefix and suffix pools may intentionally render the same text.
        // They are separate augment slots, so text-based deduplication would
        // make the second Point Gold use appear to be swallowed.
        int insert = findAugmentInsertIndex(lore, type, rule, locks);
        lore.add(insert, line);
        meta.setLore(lore);
        item.setItemMeta(meta);
    }

    private static String renderExpression(Player player, ItemStack item, Map<String, String> locks, String value) {
        if (isBlank(value)) {
            return value;
        }
        try {
            Class<?> sxItem = Class.forName("github.saukiya.sxitem.SXItem");
            Object itemManager = sxItem.getMethod("getItemManager").invoke(null);
            Method getGenerator = itemManager.getClass().getMethod("getGenerator", ItemStack.class);
            Object generator = getGenerator.invoke(itemManager, item);
            Map<?, ?> randomMap = generator == null ? Collections.emptyMap() : readRandomMap(generator);
            Map<String, String> renderLocks = new LinkedHashMap<String, String>(locks);
            LockedExpressionHandler handler = new LockedExpressionHandler(player, (Map) randomMap, renderLocks);
            return handler.replace(value);
        } catch (Throwable ignored) {
            return value;
        }
    }

    private static boolean containsNormalizedLine(List<String> lore, String line) {
        String target = normalize(line);
        for (String current : lore) {
            if (normalize(current).equals(target)) {
                return true;
            }
        }
        return false;
    }

    private static void restoreOverflowAffixLore(Player player, ItemStack item, Rule rule, Map<String, String> locks) {
        if (isEmpty(item) || !item.hasItemMeta()) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasLore() || meta.getLore() == null) {
            return;
        }
        List<String> lore = new ArrayList<String>(meta.getLore());
        int start = findAffixBlockStart(lore);
        int end = findAffixBlockEnd(lore, start);
        if (start < 0 || end <= start) {
            return;
        }

        List<String> prefixMissing = missingAffixLoreValues(player, item, rule, locks, "prefix", lore, start, end);
        List<String> suffixMissing = missingAffixLoreValues(player, item, rule, locks, "suffix", lore, start, end);
        if (prefixMissing.isEmpty() && suffixMissing.isEmpty()) {
            return;
        }

        int insert = findOverflowInsertIndex(player, item, rule, locks, "prefix", lore, start, end);
        for (String value : prefixMissing) {
            lore.add(insert++, renderAffixLore(player, item, locks, value));
            end++;
        }

        insert = findOverflowInsertIndex(player, item, rule, locks, "suffix", lore, start, end);
        for (String value : suffixMissing) {
            lore.add(insert++, renderAffixLore(player, item, locks, value));
            end++;
        }
        meta.setLore(lore);
        item.setItemMeta(meta);
    }

    private static List<String> missingAffixLoreValues(Player player, ItemStack item, Rule rule,
            Map<String, String> locks, String type, List<String> lore, int start, int end) {
        List<String> missing = new ArrayList<String>();
        for (String value : splitValues(locks.get(augmentKey(type)))) {
            if (isBlank(value) || "空".equals(normalize(value))) {
                continue;
            }
            String rendered = renderAffixLore(player, item, locks, value);
            if (!containsNormalizedLoreValue(lore, start, end, rendered)) {
                missing.add(value);
            }
        }
        return missing;
    }

    private static boolean containsNormalizedLoreValue(List<String> lore, int start, int end, String candidate) {
        String target = normalize(candidate);
        for (int i = Math.max(0, start); i < Math.min(end, lore.size()); i++) {
            if (normalize(lore.get(i)).equals(target)) {
                return true;
            }
        }
        return false;
    }

    private static String renderAffixLore(Player player, ItemStack item, Map<String, String> locks, String value) {
        return ChatColor.translateAlternateColorCodes('&', "&7" + renderExpression(player, item, locks, value));
    }

    private static int findOverflowInsertIndex(Player player, ItemStack item, Rule rule, Map<String, String> locks,
            String type, List<String> lore, int start, int end) {
        if ("prefix".equals(type)) {
            List<String> suffixValues = renderedAffixValues(player, item, locks, affixValues(rule, "suffix", locks));
            for (int i = start; i < end && i < lore.size(); i++) {
                if (containsNormalizedValue(suffixValues, lore.get(i))) {
                    return i;
                }
            }
            return end;
        }

        List<String> corruptValues = renderedAffixValues(player, item, locks, splitValues(locks.get(rule.corruptKey)));
        for (int i = start; i < end && i < lore.size(); i++) {
            if (containsNormalizedValue(corruptValues, lore.get(i))) {
                return i;
            }
        }
        return end;
    }

    private static List<String> renderedAffixValues(Player player, ItemStack item, Map<String, String> locks, List<String> values) {
        List<String> result = new ArrayList<String>();
        for (String value : values) {
            if (!isBlank(value) && !"空".equals(normalize(value))) {
                result.add(renderAffixLore(player, item, locks, value));
            }
        }
        return result;
    }

    private static List<String> affixValues(Rule rule, String type, Map<String, String> locks) {
        List<String> result = new ArrayList<String>();
        addUniqueValues(result, splitValues(locks.get(rule.key(type, 1))));
        addUniqueValues(result, splitValues(locks.get(augmentKey(type))));
        return result;
    }

    private static void addUniqueValues(List<String> target, List<String> values) {
        for (String value : values) {
            if (!isBlank(value) && !"空".equals(normalize(value)) && !containsNormalizedValue(target, value)) {
                target.add(value);
            }
        }
    }

    private static boolean containsNormalizedValue(List<String> values, String candidate) {
        String target = normalize(candidate);
        for (String value : values) {
            if (normalize(value).equals(target)) {
                return true;
            }
        }
        return false;
    }

    private static String cleanAffixLoreValue(String line) {
        String value = line == null ? "" : line.trim();
        while (value.length() >= 2 && (value.charAt(0) == '\u00a7' || value.charAt(0) == '&')) {
            value = value.substring(2).trim();
        }
        String normalized = normalize(value);
        if (isBlank(normalized)
                || normalized.contains("空符文槽")
                || normalized.contains("符文")
                || "平凡".equals(normalized)
                || "奥术".equals(normalized)
                || "以太".equals(normalized)
                || "染噬".equals(normalized)
                || "极品".equals(normalized)) {
            return "";
        }
        return value;
    }

    private static int findAugmentInsertIndex(List<String> lore, String type, Rule rule, Map<String, String> locks) {
        int start = findAffixBlockStart(lore);
        int end = findAffixBlockEnd(lore, start);
        if (start >= 0) {
            int prefixCount = countValues(locks.get(rule.key("prefix", 1)))
                    + countValues(locks.get(AUGMENT_PREFIX_KEY));
            int suffixCount = countValues(locks.get(rule.key("suffix", 1)))
                    + countValues(locks.get(AUGMENT_SUFFIX_KEY));
            int offset = "prefix".equals(type) ? Math.max(0, prefixCount - 1) : prefixCount + Math.max(0, suffixCount - 1);
            return Math.max(start, Math.min(end, start + offset));
        }
        for (int i = lore.size() - 1; i >= 0; i--) {
            String text = normalize(lore.get(i));
            if ("平凡".equals(text) || "奥术".equals(text) || "以太".equals(text) || "染噬".equals(text) || "极品".equals(text)) {
                return i;
            }
        }
        return Math.max(0, lore.size() - 1);
    }

    private static int findAffixBlockStart(List<String> lore) {
        for (int i = 0; i + 1 < lore.size(); i++) {
            String text = normalize(lore.get(i));
            if (text.contains("暗金") && isBlank(normalize(lore.get(i + 1)))) {
                return i + 2;
            }
        }
        int blanks = 0;
        for (int i = 0; i < lore.size(); i++) {
            if (isBlank(normalize(lore.get(i)))) {
                blanks++;
                if (blanks >= 2) {
                    return i + 1;
                }
            }
        }
        return -1;
    }

    private static int findAffixBlockEnd(List<String> lore, int start) {
        if (start < 0) {
            return lore.size();
        }
        for (int i = start; i < lore.size(); i++) {
            String text = normalize(lore.get(i));
            if (isBlank(text) || text.contains("空符文槽") || "平凡".equals(text) || "奥术".equals(text) || "以太".equals(text) || "染噬".equals(text) || "极品".equals(text)) {
                return i;
            }
        }
        return lore.size();
    }

    private static final class SlotRef {
        private final String key;
        private final int index;

        private SlotRef(String key, int index) {
            this.key = key;
            this.index = index;
        }

        private static SlotRef from(String value) {
            int separator = value == null ? -1 : value.lastIndexOf(SLOT_SEPARATOR);
            if (separator < 0) {
                return new SlotRef(value, -1);
            }
            try {
                return new SlotRef(value.substring(0, separator), Integer.parseInt(value.substring(separator + SLOT_SEPARATOR.length())));
            } catch (NumberFormatException ignored) {
                return new SlotRef(value, -1);
            }
        }
    }

    public static Map<String, String> readLockData(ItemStack item) {
        if (isEmpty(item)) {
            return new LinkedHashMap<String, String>();
        }
        return NBT.get(item, new Function<com.github.ginirohikocha.nbtapi.forge.iface.ReadableItemNBT, Map<String, String>>() {
            @Override
            public Map<String, String> apply(com.github.ginirohikocha.nbtapi.forge.iface.ReadableItemNBT nbt) {
                Map<String, String> data = new LinkedHashMap<String, String>();
                ReadableNBT sxItem = nbt.getCompound("SX-Item");
                if (sxItem == null) {
                    return data;
                }
                ReadableNBT lock = sxItem.getCompound("Lock");
                if (lock == null) {
                    return data;
                }
                Set<String> keys = lock.getKeys();
                for (String key : keys) {
                    data.put(key, lock.getString(key));
                }
                return data;
            }
        });
    }

    public static void writeLockData(ItemStack item, final Map<String, String> locks) {
        NBT.modify(item, new Consumer<com.github.ginirohikocha.nbtapi.forge.iface.ReadWriteItemNBT>() {
            @Override
            public void accept(com.github.ginirohikocha.nbtapi.forge.iface.ReadWriteItemNBT nbt) {
                ReadWriteNBT sxItem = nbt.getOrCreateCompound("SX-Item");
                ReadWriteNBT lock = sxItem.getOrCreateCompound("Lock");
                lock.clearNBT();
                for (Map.Entry<String, String> entry : locks.entrySet()) {
                    lock.setString(entry.getKey(), entry.getValue());
                }
            }
        });
    }

    private static FileConfiguration config() {
        try {
            Class<?> main = Class.forName("com.github.ginirohikocha.reforge.ChaReforge");
            Object configYaml = main.getMethod("getConfigYaml").invoke(null);
            Object config = configYaml.getClass().getMethod("getConfig").invoke(configYaml);
            if (config instanceof FileConfiguration) {
                return (FileConfiguration) config;
            }
        } catch (Throwable ignored) {
        }
        try {
            org.bukkit.plugin.Plugin plugin = Bukkit.getPluginManager().getPlugin("ChaReforge");
            return plugin == null ? new org.bukkit.configuration.file.YamlConfiguration() : plugin.getConfig();
        } catch (Throwable ignored) {
            return new org.bukkit.configuration.file.YamlConfiguration();
        }
    }

    private static String lang(String key, String fallback) {
        try {
            Class<?> main = Class.forName("com.github.ginirohikocha.reforge.ChaReforge");
            Object langYaml = main.getMethod("getLangYaml").invoke(null);
            Object value = langYaml.getClass().getMethod("getLang", String.class).invoke(langYaml, key);
            if (value != null && !String.valueOf(value).startsWith("缺少")) {
                return String.valueOf(value);
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    private static String displayName(ItemStack item) {
        if (isEmpty(item) || !item.hasItemMeta()) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasDisplayName()) {
            return null;
        }
        return meta.getDisplayName();
    }

    private static String normalize(String text) {
        return ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&', text == null ? "" : text))
                .replace(" ", "")
                .trim();
    }

    private static boolean isEmpty(ItemStack item) {
        return item == null || item.getType() == Material.AIR || item.getAmount() <= 0;
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static int parseInt(String value, int fallback) {
        if (isBlank(value)) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static boolean containsNormalized(List<String> values, String target) {
        if (values == null || values.isEmpty() || isBlank(target)) {
            return false;
        }
        String normalizedTarget = normalize(target);
        for (String value : values) {
            if (normalize(value).equals(normalizedTarget)) {
                return true;
            }
        }
        return false;
    }

    private static final class Rule {
        private final String qualityKey;
        private final String currentQuality;
        private final String targetQuality;
        private final String purifyQuality;
        private final int targetPrefix;
        private final int targetSuffix;
        private final int maxPrefix;
        private final int maxSuffix;
        private final String prefixKeyFormat;
        private final String suffixKeyFormat;
        private final String prefixPool;
        private final String suffixPool;
        private final String corruptKey;
        private final String corruptPool;
        private final String uniqueKey;
        private final String uniquePool;
        private final String baseKey;
        private final String basePool;
        private final String mirrorKey;
        private final String mirrorPool;
        private final List<String> allowedQualities;
        private final List<String> deniedQualities;
        private final List<String> corruptedQualities;
        private final boolean denyCorrupted;

        private Rule(ConfigurationSection section, String group, Map<String, String> locks) {
            ConfigurationSection common = config().getConfigurationSection("reforge-settings");
            this.qualityKey = getString(section, common, "quality-key", "品质");
            this.currentQuality = locks.get(this.qualityKey);
            this.targetQuality = section.getString("target-quality", "");
            this.purifyQuality = section.getString("purify-quality", "以太");
            this.targetPrefix = section.getInt("target-prefix", 0);
            this.targetSuffix = section.getInt("target-suffix", 0);
            this.maxPrefix = section.getInt("max-prefix", getInt(common, "max-prefix", 3));
            this.maxSuffix = section.getInt("max-suffix", getInt(common, "max-suffix", 3));
            this.prefixKeyFormat = format(getString(section, common, "prefix-key-format", "PoE2_{group}_前缀{index}"), group);
            this.suffixKeyFormat = format(getString(section, common, "suffix-key-format", "PoE2_{group}_后缀{index}"), group);
            this.prefixPool = format(getString(section, common, "prefix-pool", "PoE2_{group}_前缀池"), group);
            this.suffixPool = format(getString(section, common, "suffix-pool", "PoE2_{group}_后缀池"), group);
            this.corruptKey = format(getString(section, common, "corrupt-key", "PoE2_{group}_染噬后缀"), group);
            this.corruptPool = format(getString(section, common, "corrupt-pool", "PoE2_{group}_染噬后缀池"), group);
            this.uniqueKey = format(getString(section, common, "unique-key", "PoE2_{group}_暗金词条"), group);
            this.uniquePool = format(getString(section, common, "unique-pool", "PoE2_{group}_暗金词条池"), group);
            this.baseKey = format(getString(section, common, "base-key", "{quality}基数"), group).replace("{quality}", safeQuality(this.currentQuality));
            this.basePool = format(getString(section, common, "base-pool", "{quality}基数"), group).replace("{quality}", safeQuality(this.currentQuality));
            this.mirrorKey = format(getString(section, common, "mirror-key", "PoE2_{group}_极品后缀"), group);
            this.mirrorPool = format(getString(section, common, "mirror-pool", "PoE2_{group}_极品后缀池"), group);
            this.allowedQualities = section.getStringList("condition.allowed-qualities");
            this.deniedQualities = section.getStringList("condition.denied-qualities");
            this.corruptedQualities = section.getStringList("condition.corrupted-qualities");
            if (this.corruptedQualities.isEmpty()) {
                this.corruptedQualities.add("\u67d3\u566c");
            }
            this.denyCorrupted = section.getBoolean("condition.deny-corrupted", false);
        }

        private static Rule from(ConfigurationSection section, Map<String, String> locks, ItemStack item) {
            return new Rule(section, detectGroup(locks, item), locks);
        }

        private boolean check(Player player, Map<String, String> locks) {
            return checkOnly(locks);
        }

        private void normalizeLegacyAffixLocks(Map<String, String> locks) {
            normalizeLegacyAffixLocks("prefix", locks);
            normalizeLegacyAffixLocks("suffix", locks);
        }

        private void normalizeLegacyAffixLocks(String type, Map<String, String> locks) {
            if (!usesMultiSlot(type)) {
                return;
            }
            int max = "prefix".equals(type) ? maxPrefix : maxSuffix;
            String key = key(type, 1);
            List<String> values = uniqueAffixValues(splitValues(locks.get(key)), Integer.MAX_VALUE);
            for (int i = 2; i <= max; i++) {
                String legacyKey = key + i;
                String value = locks.remove(legacyKey);
                if (values.size() < max && !isBlank(value) && !"\u7a7a".equals(normalize(value)) && !containsNormalizedValue(values, value)) {
                    values.add(value);
                }
            }
            if (!values.isEmpty()) {
                locks.put(key, joinValues(values));
            } else {
                locks.remove(key);
            }
        }

        private static List<String> uniqueAffixValues(List<String> source, int max) {
            List<String> result = new ArrayList<String>();
            if (source == null) {
                return result;
            }
            for (String value : source) {
                if (result.size() >= max) {
                    break;
                }
                if (!isBlank(value) && !"\u7a7a".equals(normalize(value)) && !containsNormalizedValue(result, value)) {
                    result.add(value);
                }
            }
            return result;
        }

        private static boolean containsNormalizedValue(List<String> values, String candidate) {
            String normalizedCandidate = normalize(candidate);
            for (String value : values) {
                if (normalize(value).equals(normalizedCandidate)) {
                    return true;
                }
            }
            return false;
        }

        private boolean checkOnly(Map<String, String> locks) {
            String quality = locks.get(qualityKey);
            if (!allowedQualities.isEmpty() && !containsNormalized(allowedQualities, quality)) {
                return false;
            }
            if (containsNormalized(deniedQualities, quality)) {
                return false;
            }
            return !denyCorrupted || !isCorrupted(locks, quality);
        }

        private boolean isCorrupted(Map<String, String> locks, String quality) {
            // SX evaluates gated random expressions too. A dormant corruption
            // lock is not proof of a corrupted item when quality is known.
            if (!isBlank(quality)) {
                return containsNormalized(corruptedQualities, quality);
            }
            String value = locks.get(corruptKey);
            return !isBlank(value) && !"\u7a7a".equals(normalize(value));
        }

        private List<String> filledKeys(String type, Map<String, String> locks) {
            List<String> result = new ArrayList<String>();
            int visibleLimit = currentAffixLimit(type, locks);
            if (usesMultiSlot(type)) {
                List<String> values = splitValues(locks.get(key(type, 1)));
                for (int i = 0; i < values.size() && i < visibleLimit; i++) {
                    if (!isBlank(values.get(i))) {
                        result.add(slotKey(key(type, 1), i));
                    }
                }
                return result;
            }
            for (int i = 1; i <= visibleLimit; i++) {
                String key = key(type, i);
                if (!isBlank(locks.get(key)) && !"空".equals(locks.get(key))) {
                    result.add(key);
                }
            }
            return result;
        }

        private List<String> allAffixKeys(Map<String, String> locks) {
            List<String> result = new ArrayList<String>();
            result.addAll(filledKeys("prefix", locks));
            result.addAll(filledKeys("suffix", locks));
            return result;
        }

        private int firstEmptyIndex(String type, Map<String, String> locks) {
            int max = "prefix".equals(type) ? maxPrefix : maxSuffix;
            if (usesMultiSlot(type)) {
                int count = countValues(locks.get(key(type, 1)));
                return count < max ? count + 1 : -1;
            }
            for (int i = 1; i <= max; i++) {
                String value = locks.get(key(type, i));
                if (isBlank(value) || "空".equals(value)) {
                    return i;
                }
            }
            return -1;
        }

        private String key(String type, int index) {
            String format = "prefix".equals(type) ? prefixKeyFormat : suffixKeyFormat;
            return format.replace("{index}", index <= 1 ? "" : String.valueOf(index));
        }

        private boolean usesMultiSlot(String type) {
            String format = "prefix".equals(type) ? prefixKeyFormat : suffixKeyFormat;
            return !format.contains("{index}");
        }

        private String slotReference(String type, int index) {
            if (usesMultiSlot(type)) {
                return slotKey(key(type, 1), Math.max(1, index) - 1);
            }
            return key(type, index);
        }

        private int currentAffixLimit(String type) {
            return affixLimit(type, currentQuality);
        }

        private int currentAffixLimit(String type, Map<String, String> locks) {
            String quality = locks == null ? null : locks.get(qualityKey);
            return affixLimit(type, isBlank(quality) ? currentQuality : quality);
        }

        private int affixLimit(String type, String qualityValue) {
            int max = "prefix".equals(type) ? maxPrefix : maxSuffix;
            String quality = normalize(qualityValue);
            if (quality.isEmpty() || "平凡".equals(quality)) {
                return 0;
            }
            if ("奥术".equals(quality)) {
                return Math.min(max, 1);
            }
            if ("以太".equals(quality)) {
                return Math.min(max, 2);
            }
            if ("染噬".equals(quality) || "极品".equals(quality)) {
                return Math.min(max, 3);
            }
            return max;
        }

        private String pool(String type) {
            return "prefix".equals(type) ? prefixPool : suffixPool;
        }

        private String poolForKey(String key) {
            if (key == null) {
                return null;
            }
            if (key.equals(corruptKey)) {
                return corruptPool;
            }
            if (key.equals(uniqueKey)) {
                return uniquePool;
            }
            if (key.equals(baseKey)) {
                return basePool;
            }
            if (key.equals(mirrorKey)) {
                return mirrorPool;
            }
            if (key.equals(key("prefix", 1)) || key.equals(key("prefix", 2)) || key.equals(key("prefix", 3))) {
                return prefixPool;
            }
            if (key.equals(key("suffix", 1)) || key.equals(key("suffix", 2)) || key.equals(key("suffix", 3))) {
                return suffixPool;
            }
            if (key.contains("前缀")) {
                return prefixPool;
            }
            if (key.contains("后缀")) {
                return suffixPool;
            }
            return key + "池";
        }

        private static String detectGroup(Map<String, String> locks, ItemStack item) {
            ConfigurationSection common = config().getConfigurationSection("reforge-settings");
            List<String> groups = common == null ? Arrays.asList("武器", "防具", "饰品") : common.getStringList("groups");
            if (groups.isEmpty()) {
                groups = Arrays.asList("武器", "防具", "饰品");
            }
            String itemText = itemText(item);
            String textGroup = textGroup(itemText, groups);
            if (!isBlank(textGroup)) {
                return textGroup;
            }
            for (String group : groups) {
                for (String key : locks.keySet()) {
                    if (belongsToGroupKey(key, group)) {
                        return group;
                    }
                }
            }
            String randomGroup = randomMapGroup(item, groups);
            if (!isBlank(randomGroup)) {
                return randomGroup;
            }
            String materialGroup = materialGroup(item, groups);
            if (!isBlank(materialGroup)) {
                return materialGroup;
            }
            for (String group : groups) {
                if (itemText.contains(group)) {
                    return group;
                }
            }
            String generatorKey = generatorKey(item);
            for (String group : groups) {
                if (generatorKey.contains(group)) {
                    return group;
                }
            }
            return groups.get(0);
        }

        private static boolean belongsToGroupKey(String key, String group) {
            if (isBlank(key) || isBlank(group)) {
                return false;
            }
            return key.equals(group)
                    || key.startsWith(group + "_")
                    || key.startsWith(group + "*")
                    || key.contains("_" + group + "_")
                    || key.contains("*" + group + "*");
        }

        private static String randomMapGroup(ItemStack item, List<String> groups) {
            try {
                Class<?> sxItem = Class.forName("github.saukiya.sxitem.SXItem");
                Object itemManager = sxItem.getMethod("getItemManager").invoke(null);
                Object generator = itemManager.getClass().getMethod("getGenerator", ItemStack.class).invoke(itemManager, item);
                if (generator == null) {
                    return "";
                }
                Object randomMap = generator.getClass().getMethod("getRandomMap").invoke(generator);
                if (!(randomMap instanceof Map)) {
                    return "";
                }
                for (String group : groups) {
                    for (Object key : ((Map<?, ?>) randomMap).keySet()) {
                        if (belongsToGroupKey(String.valueOf(key), group)) {
                            return group;
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
            return "";
        }

        private static String materialGroup(ItemStack item, List<String> groups) {
            if (item == null || item.getType() == null) {
                return "";
            }
            String material = item.getType().name();
            if (material.endsWith("_HELMET")
                    || material.endsWith("_CHESTPLATE")
                    || material.endsWith("_LEGGINGS")
                    || material.endsWith("_BOOTS")) {
                return firstConfiguredGroup(groups, "盔甲", "防具");
            }
            if (material.endsWith("_SWORD")
                    || material.endsWith("_AXE")
                    || material.endsWith("_BOW")
                    || material.endsWith("_CROSSBOW")
                    || material.endsWith("_TRIDENT")
                    || material.endsWith("_HOE")) {
                return firstConfiguredGroup(groups, "武器");
            }
            if (material.endsWith("_SHIELD")) {
                return firstConfiguredGroup(groups, "副手");
            }
            return "";
        }

        private static String firstConfiguredGroup(List<String> groups, String... candidates) {
            for (String candidate : candidates) {
                for (String group : groups) {
                    if (normalize(group).equals(normalize(candidate))) {
                        return group;
                    }
                }
            }
            return "";
        }

        private static String textGroup(String itemText, List<String> groups) {
            if (isBlank(itemText)) {
                return "";
            }
            if (itemText.contains("主手")) {
                return firstConfiguredGroup(groups, "武器");
            }
            if (itemText.contains("副手")) {
                return firstConfiguredGroup(groups, "副手");
            }
            if (itemText.contains("头盔")
                    || itemText.contains("盔甲")
                    || itemText.contains("胸甲")
                    || itemText.contains("护腿")
                    || itemText.contains("战靴")
                    || itemText.contains("靴")
                    || itemText.contains("护甲")) {
                return firstConfiguredGroup(groups, "盔甲", "防具");
            }
            if (itemText.contains("项链") || itemText.contains("戒指") || itemText.contains("护符")) {
                return firstConfiguredGroup(groups, "饰品");
            }
            return "";
        }

        private static String itemText(ItemStack item) {
            if (item == null || !item.hasItemMeta()) {
                return "";
            }
            ItemMeta meta = item.getItemMeta();
            if (meta == null) {
                return "";
            }
            StringBuilder builder = new StringBuilder();
            if (meta.hasDisplayName()) {
                builder.append(normalize(meta.getDisplayName()));
            }
            if (meta.hasLore() && meta.getLore() != null) {
                for (String line : meta.getLore()) {
                    builder.append(normalize(line));
                }
            }
            return builder.toString();
        }

        private static String generatorKey(ItemStack item) {
            try {
                Class<?> sxItem = Class.forName("github.saukiya.sxitem.SXItem");
                Object itemManager = sxItem.getMethod("getItemManager").invoke(null);
                Object generator = itemManager.getClass().getMethod("getGenerator", ItemStack.class).invoke(itemManager, item);
                if (generator == null) {
                    return "";
                }
                Object key = generator.getClass().getMethod("getKey").invoke(generator);
                return key == null ? "" : String.valueOf(key);
            } catch (Throwable ignored) {
                return "";
            }
        }

        private static String format(String value, String group) {
            return value == null ? "" : value.replace("{group}", group);
        }

        private static String safeQuality(String quality) {
            return isBlank(quality) ? "平凡" : quality;
        }

        private static String getString(ConfigurationSection first, ConfigurationSection second, String key, String fallback) {
            if (first != null && first.contains(key)) {
                return first.getString(key, fallback);
            }
            return second == null ? fallback : second.getString(key, fallback);
        }

        private static int getInt(ConfigurationSection section, String key, int fallback) {
            return section == null ? fallback : section.getInt(key, fallback);
        }
    }
}
