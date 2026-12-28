package cn.kr.skill.service;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.KrRogueGuard;
import cn.kr.skill.data.PlayerSkillData;
import cn.kr.skill.model.*;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import cn.kr.skill.job.SkillFormula;
import java.util.*;

/** Five server-authoritative passive slots; purchases are made once, on the server thread. */
public final class InscriptionService {
    private final KrSkillPlugin plugin;
    public InscriptionService(KrSkillPlugin plugin) { this.plugin = plugin; }
    public List<SkillDefinition> available(Player player) {
        if (plugin.skills() == null) return List.of();
        Set<String> ids = new LinkedHashSet<>(plugin.data().get(player.getUniqueId()).learnedSkills());
        EquipmentSkillScanner.scanMatches(plugin, player).stream().filter(match -> match.mode() == SkillMode.PASSIVE)
                .map(SkillMatch::skillId).forEach(ids::add);
        if (plugin.jobs() != null) ids.addAll(plugin.jobs().soulSkills(player));
        return ids.stream().map(id -> plugin.skills().get(id).orElse(null)).filter(Objects::nonNull)
                .filter(skill -> skill.mode() == SkillMode.PASSIVE).distinct()
                .sorted(Comparator.comparing(SkillDefinition::id)).toList();
    }
    public int requiredLevel(int slot) { return plugin.getConfig().getInt("inscriptions.slots." + (slot + 1) + ".level", (slot - 1) * 10); }
    public double cost(int slot) { return plugin.getConfig().getDouble("inscriptions.slots." + (slot + 1) + ".coins", (slot - 1) * 1000.0); }
    public double level(Player player) {
        String token = plugin.getConfig().getString("inscriptions.player-level-placeholder", "").trim();
        if (token.isEmpty()) return player.getLevel();
        return cn.kr.skill.job.JobProgression.number(plugin.jobs().resolvePlaceholder(player, token)).orElse(-1);
    }
    public int maximumLevel() {
        return Math.max(1, plugin.getConfig().getInt("inscriptions.leveling.max-level", 10));
    }
    public int level(Player player, SkillDefinition skill) {
        if (skill == null) return 1;
        return Math.min(maximumLevel(), plugin.data().get(player.getUniqueId()).inscriptionLevel(skill.id(), skill.level()));
    }
    public UpgradeCost upgradeCost(SkillDefinition skill, int currentLevel) {
        if (skill == null || currentLevel >= maximumLevel()) return UpgradeCost.none();
        var tiers = plugin.getConfig().getConfigurationSection("inscriptions.leveling.tiers");
        if (tiers == null) return UpgradeCost.none();
        for (String key : tiers.getKeys(false)) {
            int[] range = parseRange(key);
            if (range == null || currentLevel < range[0] || currentLevel > range[1]) continue;
            var section = tiers.getConfigurationSection(key);
            if (section == null) continue;
            String item = section.getString("mythic-item", section.getString("material", "")).trim();
            String expression = section.getString("formula", "").trim();
            if (item.isBlank() || expression.isBlank()) return UpgradeCost.none();
            try {
                int amount = (int) Math.ceil(SkillFormula.compile(expression).evaluate(currentLevel, token -> null));
                return new UpgradeCost(item, Math.max(1, amount));
            } catch (RuntimeException error) {
                plugin.getLogger().warning("Invalid inscription leveling tier " + key + ": " + error.getMessage());
                return UpgradeCost.none();
            }
        }
        return UpgradeCost.none();
    }
    public String upgrade(Player player, String id) {
        if (!allowed(player, 0)) return "当前无法升级刻印";
        SkillDefinition skill = available(player).stream().filter(value -> value.id().equalsIgnoreCase(id)).findFirst().orElse(null);
        if (skill == null) return "尚未获得该刻印";
        var data = plugin.data().get(player.getUniqueId());
        int current = level(player, skill);
        if (current >= maximumLevel()) return "该刻印已达到最高等级";
        UpgradeCost cost = upgradeCost(skill, current);
        if (cost.amount() <= 0 || cost.itemId().isBlank()) return "未配置该等级段的刻印升级材料";
        int available = countMythicItem(player, cost.itemId());
        if (available < cost.amount()) return "刻印升级材料不足，需要 " + cost.itemId() + " x" + cost.amount();
        consumeMythicItem(player, cost.itemId(), cost.amount());
        data.setInscriptionLevel(skill.id(), current + 1);
        plugin.data().save(player.getUniqueId());
        return "刻印「" + org.bukkit.ChatColor.stripColor(plugin.color(skill.display())) + "」已升至 " + (current + 1) + " 级";
    }
    public record UpgradeCost(String itemId, int amount) {
        static UpgradeCost none() { return new UpgradeCost("", 0); }
    }
    private int[] parseRange(String key) {
        try {
            String[] values = key.trim().split("-", 2);
            if (values.length == 1) { int value = Integer.parseInt(values[0]); return new int[]{value, value}; }
            int start = Integer.parseInt(values[0].trim()), end = Integer.parseInt(values[1].trim());
            return start <= end && start > 0 ? new int[]{start, end} : null;
        } catch (NumberFormatException ignored) { return null; }
    }
    private String mythicItem(ItemStack item) {
        if (item == null || item.getType().isAir()) return "";
        try { return io.lumine.mythic.bukkit.MythicBukkit.inst().getItemManager().getMythicTypeFromItem(item); }
        catch (RuntimeException ignored) { return ""; }
    }
    private int countMythicItem(Player player, String id) {
        int count = 0;
        for (ItemStack item : player.getInventory().getContents()) if (id.equalsIgnoreCase(mythicItem(item))) count += item.getAmount();
        return count;
    }
    private void consumeMythicItem(Player player, String id, int amount) {
        for (int slot = 0; slot < player.getInventory().getSize() && amount > 0; slot++) {
            ItemStack item = player.getInventory().getItem(slot);
            if (!id.equalsIgnoreCase(mythicItem(item))) continue;
            int taken = Math.min(amount, item.getAmount());
            if (taken == item.getAmount()) player.getInventory().setItem(slot, null); else item.setAmount(item.getAmount() - taken);
            amount -= taken;
        }
    }
    private boolean allowed(Player player, int slot) {
        return slot >= 0 && slot < PlayerSkillData.INSCRIPTION_SLOTS && player.hasPermission("krskill.use")
                && !player.isDead() && !KrRogueGuard.blocked(player);
    }
    public String unlock(Player player, int slot) {
        if (!allowed(player, slot)) return "当前无法解锁刻印槽";
        var data = plugin.data().get(player.getUniqueId());
        if (data.inscriptionUnlocked(slot)) return "该刻印槽已解锁";
        int required = requiredLevel(slot); double price = cost(slot);
        if (required < 0 || !Double.isFinite(price) || price < 0) return "刻印解锁配置无效";
        double own = level(player);
        if (own < 0) return "玩家等级读取失败";
        if (own < required) return "需要玩家等级 " + required;
        if (price > 0 && !withdraw(player, price)) return "金币不足或 Vault 经济服务不可用";
        data.unlockedInscriptions().add(slot);
        plugin.data().save(player.getUniqueId());
        return "";
    }
    public String equip(Player player, int slot, String id) {
        if (!allowed(player, slot)) return "当前无法装配刻印";
        var data = plugin.data().get(player.getUniqueId());
        if (!data.inscriptionUnlocked(slot)) return "请先解锁刻印槽";
        var skill = available(player).stream().filter(s -> s.id().equalsIgnoreCase(id)).findFirst().orElse(null);
        if (skill == null) return "尚未获得该被动技能，或所需装备已卸下";
        String type = type(skill);
        int limit = typeLimit(type);
        if (limit >= 0) {
            int equipped = 0;
            for (int i = 0; i < PlayerSkillData.INSCRIPTION_SLOTS; i++) {
                String equippedId = data.inscription(i);
                if (equippedId == null || equippedId.equalsIgnoreCase(skill.id())) continue;
                SkillDefinition equippedSkill = plugin.skills().get(equippedId).orElse(null);
                if (equippedSkill != null && type.equalsIgnoreCase(type(equippedSkill))) equipped++;
            }
            if (equipped >= limit) return "刻印种类「" + type + "」最多装配 " + limit + " 个";
        }
        data.inscription(slot, skill.id()); plugin.data().save(player.getUniqueId()); return "";
    }
    public String type(SkillDefinition skill) {
        return skill == null || skill.inscriptionType() == null || skill.inscriptionType().isBlank()
                ? "associate" : skill.inscriptionType().trim();
    }
    public int typeLimit(String type) {
        if (type == null || type.isBlank()) return -1;
        if (plugin.getConfig() == null) return -1;
        var limits = plugin.getConfig().getConfigurationSection("inscriptions.type-limits");
        if (limits == null) return -1;
        for (String key : limits.getKeys(false)) if (key.equalsIgnoreCase(type)) return limits.getInt(key, -1);
        return -1;
    }
    public boolean effective(Player player, SkillDefinition skill) {
        if (skill == null) return false;
        int limit = typeLimit(type(skill));
        if (limit < 0) return true;
        var data = plugin.data().get(player.getUniqueId());
        int count = 0;
        boolean found = false;
        for (int i = 0; i < PlayerSkillData.INSCRIPTION_SLOTS; i++) {
            String id = data.inscription(i);
            if (id == null) continue;
            SkillDefinition equipped = plugin.skills().get(id).orElse(null);
            if (equipped != null && type(skill).equalsIgnoreCase(type(equipped))) {
                if (equipped.id().equalsIgnoreCase(skill.id())) found = true;
                count++;
            }
        }
        return found && count <= limit;
    }
    public String unequip(Player player, int slot) {
        if (!allowed(player, slot)) return "当前无法卸下刻印";
        plugin.data().get(player.getUniqueId()).inscription(slot, null);
        plugin.data().save(player.getUniqueId()); return "";
    }
    public String recoverJewelry(Player player) {
        if (!allowed(player, 0)) return "当前无法取回旧珠宝";
        var data = plugin.data().get(player.getUniqueId());
        for (int i = 0; i < 3; i++) {
            var item = data.jewelryItem(i); if (item == null) continue;
            var leftovers = player.getInventory().addItem(item);
            data.jewelryItem(i, leftovers.isEmpty() ? null : leftovers.values().iterator().next());
            plugin.data().save(player.getUniqueId());
            if (!leftovers.isEmpty()) return "背包空间不足，未取回的珠宝仍保存在原数据中";
        }
        return "旧珠宝已取回";
    }
    boolean withdraw(Player player, double amount) {
        try {
            Class<?> economy = Class.forName("net.milkbowl.vault.economy.Economy");
            var registration = plugin.getServer().getServicesManager().getRegistration(economy);
            if (registration == null) return false;
            Object response = economy.getMethod("withdrawPlayer", OfflinePlayer.class, double.class).invoke(registration.getProvider(), player, amount);
            return (boolean) response.getClass().getMethod("transactionSuccess").invoke(response);
        } catch (ReflectiveOperationException | RuntimeException error) { return false; }
    }
}
