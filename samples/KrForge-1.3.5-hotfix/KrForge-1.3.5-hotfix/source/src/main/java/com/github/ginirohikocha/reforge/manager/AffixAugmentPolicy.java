package com.github.ginirohikocha.reforge.manager;

import com.github.ginirohikocha.nbtapi.forge.NBT;
import com.github.ginirohikocha.nbtapi.forge.iface.ReadWriteNBT;
import com.github.ginirohikocha.reforge.ChaReforge;
import com.github.ginirohikocha.reforge.entity.Reforge;
import github.saukiya.sxitem.SXItem;
import github.saukiya.sxitem.data.item.IGenerator;
import org.bukkit.ChatColor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public final class AffixAugmentPolicy {
    private static final String ACTION = "affix-augment";
    private static final Random RANDOM = new Random();

    private AffixAugmentPolicy() {
    }

    public static boolean hasAction(Reforge reforge) {
        return section(reforge) != null;
    }

    public static ItemStack apply(Player player, ItemStack equip, Reforge reforge) {
        ConfigurationSection section = section(reforge);
        if (section == null || equip == null) {
            return null;
        }

        Map<String, String> locks = ReforgeMessagePolicy.readLockData(equip);
        String qualityKey = section.getString("quality-key", "品质");
        String quality = locks.get(qualityKey);
        if (isBlank(quality)) {
            player.sendMessage(lang("affix-no-quality", "§c该装备没有品质，无法增加词缀"));
            return null;
        }

        ConfigurationSection affixes = section.getConfigurationSection("affixes");
        ConfigurationSection qualities = section.getConfigurationSection("qualities." + quality);
        if (affixes == null || qualities == null) {
            player.sendMessage(lang("affix-no-limit", "§c当前品质无法继续增加词缀"));
            return null;
        }

        Map<String, AffixType> types = new LinkedHashMap<String, AffixType>();
        for (String type : affixes.getKeys(false)) {
            ConfigurationSection typeSection = affixes.getConfigurationSection(type);
            if (typeSection == null) {
                continue;
            }
            int max = qualities.getInt(type, 0);
            if (max <= 0) {
                continue;
            }
            AffixType affixType = new AffixType(type, typeSection, max);
            types.put(type, affixType);
        }
        for (AffixType affixType : types.values()) {
            affixType.siblings.putAll(types);
        }

        List<AffixType> candidates = new ArrayList<AffixType>();
        for (AffixType affixType : types.values()) {
            if (affixType.firstEmptyIndex(locks) > 0) {
                candidates.add(affixType);
            }
        }

        if (candidates.isEmpty()) {
            player.sendMessage(lang("affix-limit-reached", "§c当前品质的词缀数量已达上限"));
            return null;
        }

        AffixType selected = candidates.get(RANDOM.nextInt(candidates.size()));
        int index = selected.firstEmptyIndex(locks);
        String value = randomValue(selected.pool, locks, selected.repeat);
        if (isBlank(value)) {
            player.sendMessage(lang("affix-random-failed", "§c没有可用的随机词缀"));
            return null;
        }

        ItemStack result = equip.clone();
        String key = selected.key(index);
        writeLock(result, key, value);
        locks.put(key, value);
        if (!refreshDynamicLoreSections(player, result)) {
            insertLore(result, selected, index, value, locks);
        }
        return result;
    }

    public static ItemStack refreshDynamicLore(Player player, ItemStack item) {
        refreshDynamicLoreSections(player, item);
        return item;
    }

    private static boolean refreshDynamicLoreSections(Player player, ItemStack item) {
        if (player == null || item == null || !item.hasItemMeta()) {
            return false;
        }
        ItemStack generated = generateWithCurrentLocks(player, item);
        if (generated == null || !generated.hasItemMeta()) {
            return false;
        }
        ItemMeta currentMeta = item.getItemMeta();
        ItemMeta generatedMeta = generated.getItemMeta();
        if (currentMeta == null || generatedMeta == null || !currentMeta.hasLore() || !generatedMeta.hasLore()) {
            return false;
        }
        List<String> currentLore = currentMeta.getLore();
        List<String> generatedLore = generatedMeta.getLore();
        if (currentLore == null || generatedLore == null) {
            return false;
        }

        List<String> merged = new ArrayList<String>(currentLore);
        boolean changed = false;
        changed = replaceSection(merged, generatedLore, "「前缀」") || changed;
        changed = replaceSection(merged, generatedLore, "「后缀」") || changed;
        changed = replaceSection(merged, generatedLore, "「附魔」") || changed;
        if (!changed) {
            return false;
        }
        currentMeta.setLore(merged);
        item.setItemMeta(currentMeta);
        return true;
    }

    private static ItemStack generateWithCurrentLocks(Player player, ItemStack item) {
        IGenerator generator = SXItem.getItemManager().getGenerator(item);
        if (generator == null) {
            return null;
        }
        if (isBlank(generator.getKey())) {
            return null;
        }
        Map<String, String> locks = ReforgeMessagePolicy.readLockData(item);
        if (locks.isEmpty()) {
            return null;
        }
        return SXItem.getItemManager().getItem(generator, player,
                new LockedExpressionHandler(player, RefreshStatsPolicy.readRandomMap(generator), locks, false));
    }

    private static boolean replaceSection(List<String> target, List<String> source, String marker) {
        int targetStart = findLine(target, marker);
        int sourceStart = findLine(source, marker);
        if (targetStart < 0 || sourceStart < 0) {
            return false;
        }
        int targetEnd = findSectionEnd(target, targetStart);
        int sourceEnd = findSectionEnd(source, sourceStart);
        List<String> replacement = new ArrayList<String>(source.subList(sourceStart, sourceEnd));
        if (replacement.equals(target.subList(targetStart, targetEnd))) {
            return false;
        }
        target.subList(targetStart, targetEnd).clear();
        target.addAll(targetStart, replacement);
        return true;
    }

    private static int findSectionEnd(List<String> lore, int start) {
        for (int i = start + 1; i < lore.size(); i++) {
            String line = lore.get(i);
            if (isBlank(ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&', line)))) {
                return i;
            }
            String normalized = normalize(line);
            if (normalized.contains("「前缀」")
                    || normalized.contains("「后缀」")
                    || normalized.contains("「附魔」")
                    || normalized.contains("「宝石」")) {
                return i;
            }
        }
        return lore.size();
    }

    private static ConfigurationSection section(Reforge reforge) {
        if (reforge == null || isBlank(reforge.getId())) {
            return null;
        }
        return ChaReforge.getConfigYaml().getConfig().getConfigurationSection("reforge." + reforge.getId() + "." + ACTION);
    }

    private static String randomValue(String pool, Map<String, String> locks, boolean repeat) {
        if (isBlank(pool)) {
            return null;
        }
        List<String> existing = new ArrayList<String>(locks.values());
        for (int i = 0; i < 40; i++) {
            String value = SXItem.getRandomManager().random(stripPoolSyntax(pool));
            if (isBlank(value) || "空".equals(value)) {
                continue;
            }
            if (repeat || !existing.contains(value)) {
                return value;
            }
        }
        return null;
    }

    private static String stripPoolSyntax(String value) {
        String text = value.trim();
        if (text.startsWith("<s:") && text.endsWith(">")) {
            return text.substring(3, text.length() - 1);
        }
        return text;
    }

    private static void writeLock(ItemStack item, final String key, final String value) {
        NBT.modify(item, new java.util.function.Consumer<com.github.ginirohikocha.nbtapi.forge.iface.ReadWriteItemNBT>() {
            @Override
            public void accept(com.github.ginirohikocha.nbtapi.forge.iface.ReadWriteItemNBT nbt) {
                ReadWriteNBT sxItem = nbt.getOrCreateCompound("SX-Item");
                sxItem.getOrCreateCompound("Lock").setString(key, value);
            }
        });
    }

    private static void insertLore(ItemStack item, AffixType selected, int index, String value, Map<String, String> locks) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }
        List<String> lore = meta.hasLore() && meta.getLore() != null ? new ArrayList<String>(meta.getLore()) : new ArrayList<String>();
        String line = renderLore(selected.loreFormat, value);
        int insert = findInsertIndex(lore, selected, index, locks);
        lore.add(insert, line);
        meta.setLore(lore);
        item.setItemMeta(meta);
    }

    private static int findInsertIndex(List<String> lore, AffixType selected, int index, Map<String, String> locks) {
        int anchor = findLine(lore, selected.anchor);
        if (anchor < 0) {
            return lore.size();
        }
        int insert = anchor + Math.max(1, selected.baseOffset);
        for (int i = 2; i < index; i++) {
            if (!isBlank(locks.get(selected.key(i)))) {
                insert++;
            }
        }
        if (selected.afterTypes != null) {
            for (String type : selected.afterTypes) {
                AffixType previous = selected.siblings.get(type);
                if (previous == null) {
                    continue;
                }
                insert += previous.extraFilledCount(locks);
            }
        }
        return Math.max(0, Math.min(insert, lore.size()));
    }

    private static int findLine(List<String> lore, String anchor) {
        if (isBlank(anchor)) {
            return -1;
        }
        String normalizedAnchor = normalize(anchor);
        for (int i = 0; i < lore.size(); i++) {
            if (normalize(lore.get(i)).contains(normalizedAnchor)) {
                return i;
            }
        }
        return -1;
    }

    private static String renderLore(String format, String value) {
        String line = isBlank(format) ? "{value}" : format;
        line = line.replace("{value}", value);
        line = resolveLookupExpressions(line);
        return ChatColor.translateAlternateColorCodes('&', line);
    }

    private static String resolveLookupExpressions(String input) {
        String result = input;
        for (int i = 0; i < 8; i++) {
            int start = result.indexOf("<l:");
            if (start < 0) {
                return result;
            }
            int end = result.indexOf(">", start);
            if (end < 0) {
                return result;
            }
            String key = result.substring(start + 3, end);
            String value = SXItem.getRandomManager().random(key);
            if (isBlank(value)) {
                value = key;
            }
            result = result.substring(0, start) + value + result.substring(end + 1);
        }
        return result;
    }

    private static String normalize(String text) {
        return ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&', text == null ? "" : text)).replace(" ", "");
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static String lang(String key, String fallback) {
        String message = ChaReforge.getLangYaml().getLang(key);
        return message == null || message.startsWith("缺少") ? fallback : message;
    }

    private static final class AffixType {
        private final String name;
        private final String baseKey;
        private final String keyFormat;
        private final String pool;
        private final String loreFormat;
        private final String anchor;
        private final int baseOffset;
        private final int max;
        private final boolean repeat;
        private final List<String> afterTypes;
        private final Map<String, AffixType> siblings;

        private AffixType(String name, ConfigurationSection section, int max) {
            this.name = name;
            this.baseKey = section.getString("base-key");
            this.keyFormat = section.getString("key-format", this.baseKey + "{index}");
            this.pool = section.getString("pool");
            this.loreFormat = section.getString("lore-format", "{value}");
            this.anchor = section.getString("anchor", "§f「§e附魔」");
            this.baseOffset = section.getInt("base-offset", 1);
            this.max = max;
            this.repeat = section.getBoolean("repeat", false);
            this.afterTypes = section.getStringList("after-types");
            this.siblings = new LinkedHashMap<String, AffixType>();
        }

        private int firstEmptyIndex(Map<String, String> locks) {
            for (int i = 1; i <= max; i++) {
                String value = locks.get(key(i));
                if (isBlank(value) || "空".equals(value)) {
                    return i;
                }
            }
            return -1;
        }

        private int filledCount(Map<String, String> locks) {
            int count = 0;
            for (int i = 1; i <= max; i++) {
                String value = locks.get(key(i));
                if (!isBlank(value) && !"空".equals(value)) {
                    count++;
                }
            }
            return count;
        }

        private int extraFilledCount(Map<String, String> locks) {
            int count = 0;
            for (int i = 2; i <= max; i++) {
                String value = locks.get(key(i));
                if (!isBlank(value) && !"空".equals(value)) {
                    count++;
                }
            }
            return count;
        }

        private String key(int index) {
            if (index <= 1) {
                return baseKey;
            }
            return keyFormat.replace("{index}", String.valueOf(index));
        }
    }
}
