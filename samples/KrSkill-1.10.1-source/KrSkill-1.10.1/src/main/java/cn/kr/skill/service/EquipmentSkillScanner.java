package cn.kr.skill.service;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.model.SkillMode;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class EquipmentSkillScanner {
    private EquipmentSkillScanner() {
    }

    public static Set<String> scan(KrSkillPlugin plugin, Player player) {
        Set<String> result = new LinkedHashSet<>();
        for (SkillMatch match : scanMatches(plugin, player)) {
            if (match.mode() == SkillMode.ACTIVE) {
                result.add(match.skillId());
            }
        }
        return result;
    }

    public static List<SkillMatch> scanMatches(KrSkillPlugin plugin, Player player) {
        List<SkillMatch> matches = new ArrayList<>();
        PlayerInventory inventory = player.getInventory();
        scanItemMatches(plugin, inventory.getItemInMainHand(), EquipmentSlot.HAND, matches,plugin.data().hasRun(player.getUniqueId()));
        scanItemMatches(plugin, inventory.getItemInOffHand(), EquipmentSlot.OFF_HAND, matches);
        ItemStack[] armor = inventory.getArmorContents();
        EquipmentSlot[] slots = {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};
        for (int i = 0; i < armor.length && i < slots.length; i++) {
            scanItemMatches(plugin, armor[i], slots[i], matches);
        }
        return matches;
    }

    private static void scanItem(KrSkillPlugin plugin, ItemStack item, Set<String> result) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasLore()) {
            return;
        }
        String prefix = ChatColor.stripColor(plugin.color(plugin.getConfig().getString("lore.skill-prefix", "获得技能:"))).trim();
        List<String> lore = meta.getLore();
        if (lore == null) {
            return;
        }
        if (!containsMarker(plugin, lore, plugin.getConfig().getString("lore.main-hand-marker", "主手"))) {
            return;
        }
        for (String line : lore) {
            String stripped = ChatColor.stripColor(plugin.color(line)).trim();
            int index = stripped.indexOf(prefix);
            if (index >= 0) {
                String skill = stripped.substring(index + prefix.length()).trim();
                if (!skill.isEmpty()) {
                    result.add(skill);
                }
            }
        }
    }

    public static void scanItemMatches(KrSkillPlugin plugin, ItemStack item, EquipmentSlot slot, List<SkillMatch> matches) {
        scanItemMatches(plugin,item,slot,matches,false);
    }
    private static void scanItemMatches(KrSkillPlugin plugin, ItemStack item, EquipmentSlot slot, List<SkillMatch> matches,boolean runWeapon) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasLore()) {
            return;
        }
        List<String> lore = meta.getLore();
        if (lore == null) {
            return;
        }
        String activePrefix = ChatColor.stripColor(plugin.color(plugin.getConfig().getString("lore.skill-prefix", "获得技能"))).trim().replaceFirst("[：:]$", "");
        String passivePrefix = ChatColor.stripColor(plugin.color(plugin.getConfig().getString("lore.passive-prefix", "被动技能"))).trim().replaceFirst("[：:]$", "");
        String jewelryMarker = ChatColor.stripColor(plugin.color(plugin.getConfig().getString("lore.jewelry-marker", "珠宝"))).trim();
        boolean jewelry = !jewelryMarker.isEmpty() && containsMarker(plugin, lore, jewelryMarker);
        // Main-hand active skills retain the legacy marker requirement. Armor and
        // off-hand items are equipment slots and can grant active skills directly.
        boolean active = runWeapon || slot != EquipmentSlot.HAND
                || containsMarker(plugin, lore, plugin.getConfig().getString("lore.main-hand-marker", "主手"));
        for (String line : lore) {
            String stripped = ChatColor.stripColor(plugin.color(line)).trim();
            if (active && stripped.startsWith(activePrefix)) {
                String skill = stripped.substring(activePrefix.length()).trim().replaceFirst("^[：:]", "").trim();
                if (!skill.isEmpty()) {
                    matches.add(new SkillMatch(skill, SkillMode.ACTIVE, slot.name()));
                }
            }
            if (stripped.startsWith(passivePrefix)) {
                String skill = stripped.substring(passivePrefix.length()).trim().replaceFirst("^[：:]", "").trim();
                if (!skill.isEmpty()) {
                    matches.add(new SkillMatch(skill, SkillMode.PASSIVE, slot.name() + (jewelry ? ":jewelry" : "")));
                }
            }
        }
    }

    private static boolean containsMarker(KrSkillPlugin plugin, List<String> lore, String marker) {
        String strippedMarker = ChatColor.stripColor(plugin.color(marker)).trim();
        if (strippedMarker.isEmpty()) {
            return true;
        }
        for (String line : lore) {
            if (ChatColor.stripColor(plugin.color(line)).contains(strippedMarker)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isJewelry(KrSkillPlugin plugin, ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta() || item.getItemMeta() == null
                || !item.getItemMeta().hasLore() || item.getItemMeta().getLore() == null) return false;
        return containsMarker(plugin, item.getItemMeta().getLore(),
                plugin.getConfig().getString("lore.jewelry-marker", "珠宝"));
    }

    public static List<String> jewelryAttributeLines(KrSkillPlugin plugin, List<ItemStack> items) {
        List<String> result = new ArrayList<>();
        String activePrefix = ChatColor.stripColor(plugin.color(plugin.getConfig().getString("lore.skill-prefix", "获得技能:"))).trim();
        String passivePrefix = ChatColor.stripColor(plugin.color(plugin.getConfig().getString("lore.passive-prefix", "被动技能:"))).trim();
        String jewelryMarker = ChatColor.stripColor(plugin.color(plugin.getConfig().getString("lore.jewelry-marker", "珠宝"))).trim();
        for (ItemStack item : items) {
            if (!isJewelry(plugin, item)) continue;
            List<String> lore = item.getItemMeta().getLore();
            if (lore == null) continue;
            for (String line : lore) {
                String stripped = ChatColor.stripColor(plugin.color(line)).trim();
                if (stripped.isEmpty() || stripped.contains(jewelryMarker)
                        || stripped.startsWith(activePrefix) || stripped.startsWith(passivePrefix)) continue;
                result.add(stripped);
            }
        }
        return result;
    }
}
