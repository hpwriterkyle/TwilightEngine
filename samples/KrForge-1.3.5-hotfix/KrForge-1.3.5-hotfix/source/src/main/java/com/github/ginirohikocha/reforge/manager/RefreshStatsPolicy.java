package com.github.ginirohikocha.reforge.manager;

import com.github.ginirohikocha.nbtapi.forge.NBT;
import com.github.ginirohikocha.nbtapi.forge.iface.ReadWriteNBT;
import com.github.ginirohikocha.reforge.ChaReforge;
import com.github.ginirohikocha.reforge.cache.ConfigCache;
import com.github.ginirohikocha.reforge.entity.LoreSectionRule;
import com.github.ginirohikocha.reforge.entity.Reforge;
import github.saukiya.sxitem.SXItem;
import github.saukiya.sxitem.data.item.IGenerator;
import github.saukiya.sxitem.data.random.INode;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

public final class RefreshStatsPolicy {
    private static final String ACTION = "refresh-stats";

    private RefreshStatsPolicy() {
    }

    public static boolean hasAction(Reforge reforge) {
        return reforge != null
                && !isBlank(reforge.getId())
                && ChaReforge.getConfigYaml().getConfig().contains("reforge." + reforge.getId() + "." + ACTION);
    }

    public static ItemStack apply(Player player, ItemStack equip, Reforge reforge) {
        return refresh(player, equip);
    }

    public static ItemStack refresh(Player player, ItemStack equip) {
        if (player == null || isEmpty(equip)) {
            return null;
        }
        IGenerator generator = SXItem.getItemManager().getGenerator(equip);
        if (generator == null || isBlank(generator.getKey())) {
            player.sendMessage(lang("refresh-no-generator", "§c该装备无法重新计算数值"));
            return null;
        }

        Map<String, String> locks = ReforgeMessagePolicy.readLockData(equip);
        ReforgeManager.captureStableRandomLocks(equip, locks);
        ReforgeManager.normalizeDynamicBaseLock(player, equip, locks);

        ItemStack result = regenerate(player, equip, generator, locks);
        if (isEmpty(result)) {
            player.sendMessage(lang("refresh-failed", "§c重新计算数值失败"));
            return null;
        }

        return result;
    }

    public static ItemStack recalculate(Player player, ItemStack item) {
        if (player == null || isEmpty(item)) {
            return item;
        }
        IGenerator generator = SXItem.getItemManager().getGenerator(item);
        if (generator == null || isBlank(generator.getKey())) {
            return item;
        }
        Map<String, String> locks = ReforgeMessagePolicy.readLockData(item);
        ReforgeManager.captureStableRandomLocks(item, locks);
        ReforgeManager.normalizeDynamicBaseLock(player, item, locks);
        ItemStack result = regenerate(player, item, generator, locks);
        return isEmpty(result) ? item : result;
    }

    private static ItemStack regenerate(Player player, ItemStack source, IGenerator generator, Map<String, String> locks) {
        Map<String, String> renderLocks = new java.util.LinkedHashMap<String, String>(locks);
        Map<String, INode> randomMap = readRandomMap(generator);
        FormulaCoefficientPolicy.refresh(randomMap, SXItem.getRandomManager().getMap(), renderLocks);
        ItemStack result = SXItem.getItemManager().getItem(generator, player,
                new LockedExpressionHandler(player, randomMap, renderLocks, false));
        if (isEmpty(result)) {
            return null;
        }
        result.setAmount(source.getAmount());
        keepConfiguredLoreSections(source, result);
        keepRuneLoreLines(source, result);
        copyNonSxItemNbt(source, result);
        writeLockData(result, renderLocks);
        refreshAffixLore(player, result, generator, renderLocks);
        ReforgeManager.restoreAffixLore(player, result);
        return result;
    }

    private static void refreshAffixLore(Player player, ItemStack item, IGenerator generator, Map<String, String> locks) {
        if (isEmpty(item) || !item.hasItemMeta()) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasLore() || meta.getLore() == null) {
            return;
        }
        List<String> lore = new ArrayList<String>(meta.getLore());
        boolean changed = false;
        changed = replaceAffixBody(lore, "「前缀」", buildAffixLines(player, generator, locks, "前缀")) || changed;
        changed = replaceAffixBody(lore, "「后缀」", buildAffixLines(player, generator, locks, "后缀")) || changed;
        if (changed) {
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
    }

    private static List<String> buildAffixLines(Player player, IGenerator generator, Map<String, String> locks, String affixType) {
        List<String> lines = new ArrayList<String>();
        LockedExpressionHandler handler = new LockedExpressionHandler(player, readRandomMap(generator), locks, false);
        String[] groups = new String[] {"武器", "防具", "饰品"};
        for (String group : groups) {
            for (int index = 1; index <= 4; index++) {
                String value = firstLockValue(locks, group, affixType, index);
                if (isBlank(value) || "空".equals(value)) {
                    continue;
                }
                lines.add(renderAffixLine(handler, group, affixType, value));
            }
            String vaalType = "染噬" + affixType;
            String vaalValue = firstLockValue(locks, group, vaalType, 0);
            if (!isBlank(vaalValue) && !"空".equals(vaalValue)) {
                lines.add(renderAffixLine(handler, group, vaalType, vaalValue));
            }
        }
        return lines;
    }

    private static String firstLockValue(Map<String, String> locks, String group, String affixType, int index) {
        List<String> keys = new ArrayList<String>();
        if (index <= 1 && !affixType.startsWith("染噬")) {
            keys.add("PoE2_" + group + "_" + affixType);
        }
        if (index > 0) {
            keys.add("PoE2_" + group + "_" + affixType + index);
            keys.add("PoE2_" + group + "*" + affixType + index);
            keys.add("PoE2*" + group + "*" + affixType + index);
        } else {
            keys.add("PoE2_" + group + "_" + affixType);
            keys.add("PoE2_" + group + "*" + affixType);
            keys.add("PoE2*" + group + "*" + affixType);
        }
        for (String key : keys) {
            String value = locks.get(key);
            if (!isBlank(value)) {
                return value;
            }
        }
        return null;
    }

    private static String renderAffixLine(LockedExpressionHandler handler, String group, String affixType, String value) {
        String expression = "&f <l:PoE2_" + group + "*" + affixType + "*" + value + ">";
        return ChatColor.translateAlternateColorCodes('&', handler.replace(expression));
    }

    private static boolean replaceAffixBody(List<String> lore, String marker, List<String> lines) {
        int start = findLine(lore, marker);
        if (start < 0) {
            return false;
        }
        int bodyStart = start + 1;
        int end = findSectionEnd(lore, start);
        List<String> current = new ArrayList<String>(lore.subList(bodyStart, end));
        if (current.equals(lines)) {
            return false;
        }
        lore.subList(bodyStart, end).clear();
        lore.addAll(bodyStart, lines);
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
                    || normalized.contains("「基础」")
                    || normalized.contains("「宝石」")) {
                return i;
            }
        }
        return lore.size();
    }

    @SuppressWarnings("unchecked")
    static Map<String, INode> readRandomMap(IGenerator generator) {
        if (generator == null) {
            return Collections.emptyMap();
        }
        try {
            Object value = generator.getClass().getMethod("getRandomMap").invoke(generator);
            if (value instanceof Map) {
                return (Map<String, INode>) value;
            }
        } catch (ReflectiveOperationException ignored) {
        }
        return Collections.emptyMap();
    }

    private static void copyNonSxItemNbt(ItemStack oldItem, ItemStack result) {
        final ReforgeNbtPolicy.NbtCompound source = NBT.get(oldItem, new java.util.function.Function<com.github.ginirohikocha.nbtapi.forge.iface.ReadableItemNBT, ReforgeNbtPolicy.NbtCompound>() {
            @Override
            public ReforgeNbtPolicy.NbtCompound apply(com.github.ginirohikocha.nbtapi.forge.iface.ReadableItemNBT nbt) {
                return ReforgeNbtPolicy.copyOf(nbt);
            }
        });
        NBT.modify(result, new java.util.function.Consumer<com.github.ginirohikocha.nbtapi.forge.iface.ReadWriteItemNBT>() {
            @Override
            public void accept(com.github.ginirohikocha.nbtapi.forge.iface.ReadWriteItemNBT nbt) {
                ReforgeNbtPolicy.copyNonSxItemNbt(source, ReforgeNbtPolicy.writable(nbt));
            }
        });
    }

    private static void writeLockData(ItemStack item, final Map<String, String> locks) {
        NBT.modify(item, new java.util.function.Consumer<com.github.ginirohikocha.nbtapi.forge.iface.ReadWriteItemNBT>() {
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

    private static void keepConfiguredLoreSections(ItemStack oldItem, ItemStack result) {
        if (!oldItem.hasItemMeta() || !result.hasItemMeta()) {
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

        List<String> merged = new ArrayList<String>(resultLore);
        boolean changed = false;
        for (LoreSectionRule rule : ConfigCache.getKeepLoreSections()) {
            changed = replaceSection(merged, oldLore, rule.getStart(), rule.getEnd()) || changed;
        }
        if (changed) {
            resultMeta.setLore(merged);
            result.setItemMeta(resultMeta);
        }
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

    private static boolean replaceSection(List<String> target, List<String> source, String startMarker, String endMarker) {
        int targetStart = findLine(target, startMarker);
        int targetEnd = findLine(target, endMarker);
        int sourceStart = findLine(source, startMarker);
        int sourceEnd = findLine(source, endMarker);
        if (targetStart < 0 || targetEnd <= targetStart || sourceStart < 0 || sourceEnd <= sourceStart) {
            return false;
        }
        List<String> replacement = new ArrayList<String>(source.subList(sourceStart, sourceEnd));
        if (replacement.equals(target.subList(targetStart, targetEnd))) {
            return false;
        }
        target.subList(targetStart, targetEnd).clear();
        target.addAll(targetStart, replacement);
        return true;
    }

    private static int findLine(List<String> lore, String marker) {
        if (isBlank(marker)) {
            return -1;
        }
        String normalizedMarker = normalize(marker);
        for (int i = 0; i < lore.size(); i++) {
            if (normalize(lore.get(i)).contains(normalizedMarker)) {
                return i;
            }
        }
        return -1;
    }

    private static String normalize(String text) {
        return ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&', text == null ? "" : text)).replace(" ", "");
    }

    private static boolean isEmpty(ItemStack item) {
        return item == null || item.getType() == Material.AIR || item.getAmount() <= 0;
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static String lang(String key, String fallback) {
        String message = ChaReforge.getLangYaml().getLang(key);
        return message == null || message.startsWith("缺少") ? fallback : message;
    }
}
