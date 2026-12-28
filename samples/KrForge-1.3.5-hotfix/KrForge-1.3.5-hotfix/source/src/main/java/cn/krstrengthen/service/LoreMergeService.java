package cn.krstrengthen.service;

import cn.krstrengthen.config.LoreSectionRule;
import cn.krstrengthen.config.LoreLineRule;
import org.bukkit.ChatColor;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

public final class LoreMergeService {
    public void keepConfiguredSections(ItemStack oldItem, ItemStack newItem, List<LoreSectionRule> rules) {
        if (oldItem == null || newItem == null || rules == null || rules.isEmpty()) {
            return;
        }
        if (!oldItem.hasItemMeta() || !newItem.hasItemMeta()) {
            return;
        }
        ItemMeta oldMeta = oldItem.getItemMeta();
        ItemMeta newMeta = newItem.getItemMeta();
        if (oldMeta == null || newMeta == null || !oldMeta.hasLore() || !newMeta.hasLore()) {
            return;
        }

        List<String> merged = new ArrayList<>(newMeta.getLore());
        for (LoreSectionRule rule : rules) {
            merged = mergeSection(oldMeta.getLore(), merged, rule);
        }
        newMeta.setLore(merged);
        newItem.setItemMeta(newMeta);
    }

    public void keepConfiguredLines(ItemStack oldItem, ItemStack newItem, List<LoreLineRule> rules) {
        if (oldItem == null || newItem == null || rules == null || rules.isEmpty()) {
            return;
        }
        if (!oldItem.hasItemMeta() || !newItem.hasItemMeta()) {
            return;
        }
        ItemMeta oldMeta = oldItem.getItemMeta();
        ItemMeta newMeta = newItem.getItemMeta();
        if (oldMeta == null || newMeta == null || !oldMeta.hasLore() || !newMeta.hasLore()) {
            return;
        }

        List<String> merged = new ArrayList<>(newMeta.getLore());
        for (LoreLineRule rule : rules) {
            merged = mergeLines(oldMeta.getLore(), merged, rule);
        }
        newMeta.setLore(merged);
        newItem.setItemMeta(newMeta);
    }

    private List<String> mergeSection(List<String> oldLore, List<String> newLore, LoreSectionRule rule) {
        int oldStart = findLineIndex(oldLore, rule.start(), 0);
        if (oldStart < 0) {
            return newLore;
        }
        int oldEnd = findLineIndex(oldLore, rule.end(), oldStart);
        if (oldEnd < 0) {
            oldEnd = findSectionEnd(oldLore, oldStart) - 1;
        }
        oldEnd++;

        int newStart = findLineIndex(newLore, rule.start(), 0);
        if (newStart < 0) {
            List<String> result = new ArrayList<>(newLore);
            result.addAll(oldLore.subList(oldStart, oldEnd));
            return result;
        }
        int newEnd = findLineIndex(newLore, rule.end(), newStart);
        if (newEnd < 0) {
            newEnd = findSectionEnd(newLore, newStart) - 1;
        }
        newEnd++;

        List<String> result = new ArrayList<>();
        result.addAll(newLore.subList(0, newStart));
        result.addAll(oldLore.subList(oldStart, oldEnd));
        result.addAll(newLore.subList(newEnd, newLore.size()));
        return result;
    }

    private List<String> mergeLines(List<String> oldLore, List<String> newLore, LoreLineRule rule) {
        List<String> oldMatches = findMatchingLines(oldLore, rule);
        if (oldMatches.isEmpty()) {
            return newLore;
        }

        List<Integer> newIndexes = findMatchingIndexes(newLore, rule);
        if (newIndexes.isEmpty()) {
            List<String> result = new ArrayList<>(newLore);
            result.addAll(oldMatches);
            return result;
        }

        List<String> result = new ArrayList<>(newLore);
        int replaceCount = Math.min(oldMatches.size(), newIndexes.size());
        for (int i = 0; i < replaceCount; i++) {
            result.set(newIndexes.get(i), oldMatches.get(i));
        }
        if (oldMatches.size() > replaceCount) {
            int insertAt = newIndexes.get(newIndexes.size() - 1) + 1;
            result.addAll(insertAt, oldMatches.subList(replaceCount, oldMatches.size()));
        }
        return result;
    }

    private List<String> findMatchingLines(List<String> lore, LoreLineRule rule) {
        List<String> result = new ArrayList<>();
        for (String line : lore) {
            if (rule.matches(line)) {
                result.add(line);
            }
        }
        return result;
    }

    private List<Integer> findMatchingIndexes(List<String> lore, LoreLineRule rule) {
        List<Integer> result = new ArrayList<>();
        for (int i = 0; i < lore.size(); i++) {
            if (rule.matches(lore.get(i))) {
                result.add(i);
            }
        }
        return result;
    }

    private int findLineIndex(List<String> lore, String line, int from) {
        String expected = normalize(line);
        for (int i = Math.max(0, from); i < lore.size(); i++) {
            if (normalize(lore.get(i)).equals(expected)) {
                return i;
            }
        }
        return -1;
    }

    private int findSectionEnd(List<String> lore, int start) {
        for (int i = start + 1; i < lore.size(); i++) {
            String line = ChatColor.stripColor(lore.get(i));
            if (line == null || line.trim().isEmpty()) {
                return i;
            }
        }
        return lore.size();
    }

    private String normalize(String value) {
        String stripped = ChatColor.stripColor(value == null ? "" : value.replace('&', ChatColor.COLOR_CHAR));
        return stripped == null ? "" : stripped.replace(" ", "").trim();
    }

}
