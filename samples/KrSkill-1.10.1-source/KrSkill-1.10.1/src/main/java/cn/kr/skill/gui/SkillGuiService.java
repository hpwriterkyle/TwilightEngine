package cn.kr.skill.gui;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.model.SkillDefinition;
import cn.kr.skill.model.SkillMode;
import cn.kr.skill.model.SkillSource;
import cn.kr.skill.model.SkillTrigger;
import cn.kr.skill.service.EquipmentSkillScanner;
import cn.kr.skill.service.SkillMatch;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class SkillGuiService {
    private static final int PREV_SLOT = 45;
    private static final int BACK_SLOT = 49;
    private static final int NEXT_SLOT = 53;
    private static final int PASSIVE_BACK_SLOT = 44;
    private static final int MESSAGE_TOGGLE_SLOT = 44;

    private final KrSkillPlugin plugin;

    public SkillGuiService(KrSkillPlugin plugin) {
        this.plugin = plugin;
    }

    public void openMain(Player player) {
        plugin.jobs().open(player);
    }

    public void openLegacyMain(Player player) {
        Inventory inventory = plugin.getServer().createInventory(
                new GuiHolder(GuiType.MAIN, null, null, 0, null),
                45,
                plugin.color(plugin.getConfig().getString("gui.title-main", "&0KrSkill"))
        );
        inventory.setItem(4, item(Material.NAME_TAG, "&6职业", List.of("&7选择职业、查看被动与技能")));
        inventory.setItem(20, item(Material.IRON_SWORD, "&e武器技能", List.of("&7查看武器与装备上的主动技能")));
        inventory.setItem(22, item(Material.TOTEM_OF_UNDYING, "&a刻印", List.of("&7装配被动技能、解锁刻印槽")));
        inventory.setItem(24, item(Material.ENCHANTED_BOOK, "&b学习技能", List.of("&7查看指令学习获得的主动技能")));
        inventory.setItem(MESSAGE_TOGGLE_SLOT, messageToggleItem(player));
        player.openInventory(inventory);
    }

    public boolean toggleMessageNotifications(Player player) {
        var data = plugin.data().get(player.getUniqueId());
        boolean enabled = !(data.showCastMessages() && data.showCooldownMessages());
        data.showCastMessages(enabled);
        data.showCooldownMessages(enabled);
        plugin.data().save(player.getUniqueId());
        return enabled;
    }

    public void openDeathSpectatorSettings(Player player) {
        boolean enabled = plugin.data().get(player.getUniqueId()).deathSpectatorEnabled();
        Inventory inventory = plugin.getServer().createInventory(
                new GuiHolder(GuiType.DEATH_SPECTATOR_SETTINGS, null, null, 0, null),
                9,
                plugin.color(plugin.getConfig().getString("gui.title-death-spectator", "&0死亡观察者设置"))
        );
        inventory.setItem(4, item(enabled ? Material.LIME_DYE : Material.GRAY_DYE,
                enabled ? "&a死亡观察者：开启" : "&7死亡观察者：关闭",
                List.of(enabled ? "&7死亡后会暂时进入观察者模式" : "&7死亡后不会进入观察者模式", "&e点击切换")));
        player.openInventory(inventory);
    }

    public boolean toggleDeathSpectator(Player player) {
        var data = plugin.data().get(player.getUniqueId());
        boolean enabled = !data.deathSpectatorEnabled();
        data.deathSpectatorEnabled(enabled);
        plugin.data().save(player.getUniqueId());
        return enabled;
    }

    public void openAutoAttack(Player player) {
        var data = plugin.data().get(player.getUniqueId());
        Inventory inventory = plugin.getServer().createInventory(new GuiHolder(GuiType.AUTO_ATTACK, null, null, 0, null), 27, plugin.color("&0自动攻击设置"));
        inventory.setItem(4, item(data.autoAttackEnabled() ? Material.LIME_DYE : Material.GRAY_DYE, data.autoAttackEnabled() ? "&a自动攻击：开启" : "&7自动攻击：关闭", List.of("&7自动检测半径 6 格内敌人", "&7遵循普攻冷却并自动转向", "&e点击切换")));
        for (int i = 0; i < 2; i++) {
            int itemSlot = i == 0 ? 11 : 15, conditionSlot = i == 0 ? 20 : 24, thresholdSlot = i == 0 ? 22 : 26;
            ItemStack stored = data.autoUseItem(i);
            inventory.setItem(itemSlot, stored == null ? item(Material.CHEST, "&e自动道具槽 " + (i + 1), List.of("&7放入食物或药水", "&e点击放入/取出")) : stored.clone());
            boolean health = "HEALTH".equals(data.autoUseCondition(i));
            inventory.setItem(conditionSlot, item(health ? Material.GOLDEN_APPLE : Material.ENDER_PEARL, health ? "&6条件：生命值" : "&b条件：普攻冷却", List.of(health ? "&7生命值低于阈值时使用" : "&7普攻冷却完成时使用", "&e点击切换")));
            inventory.setItem(thresholdSlot, item(Material.COMPARATOR, "&e生命值阈值：" + String.format(java.util.Locale.ROOT, "%.0f%%", data.autoUseHealthPercent(i)), List.of("&7点击循环 25% / 50% / 75% / 100%")));
        }
        inventory.setItem(18, item(Material.BARRIER, "&c返回", List.of()));
        // Publish only after the vanilla container is open. Non-module players keep the Bukkit GUI.
        if (player.openInventory(inventory) != null && plugin.views() != null && plugin.views().ready(player))
            plugin.views().publish(player, "auto", new com.google.gson.JsonObject());
    }
    public void toggleAutoAttack(Player player) {
        var data = plugin.data().get(player.getUniqueId());
        data.autoAttackEnabled(!data.autoAttackEnabled());
        plugin.data().save(player.getUniqueId());
    }

    public void cycleAutoCondition(Player player, int index) {
        var data = plugin.data().get(player.getUniqueId());
        data.autoUseCondition(index, "HEALTH".equals(data.autoUseCondition(index)) ? "COOLDOWN" : "HEALTH");
        plugin.data().save(player.getUniqueId());
    }

    public void cycleAutoThreshold(Player player, int index) {
        var data = plugin.data().get(player.getUniqueId());
        double current = data.autoUseHealthPercent(index);
        data.autoUseHealthPercent(index, current >= 100.0D ? 25.0D : current + 25.0D);
        plugin.data().save(player.getUniqueId());
    }

    public boolean isAutoItem(ItemStack item) {
        return item != null && !item.getType().isAir()
                && (item.getType().isEdible() || item.getItemMeta() instanceof org.bukkit.inventory.meta.PotionMeta);
    }

    public void setAutoItem(Player player, int index, ItemStack item) {
        plugin.data().get(player.getUniqueId()).autoUseItem(index, item);
        plugin.data().save(player.getUniqueId());
    }

    private ItemStack messageToggleItem(Player player) {
        var data = plugin.data().get(player.getUniqueId());
        boolean enabled = data.showCastMessages() && data.showCooldownMessages();
        return item(enabled ? Material.LIME_DYE : Material.GRAY_DYE,
                enabled ? "&a技能提示：开启" : "&7技能提示：关闭",
                List.of("&7技能释放提示：" + (data.showCastMessages() ? "&a开启" : "&c关闭"),
                        "&7冷却提示：" + (data.showCooldownMessages() ? "&a开启" : "&c关闭"),
                        "&e点击切换全部技能提示"));
    }

    public void openSkills(Player player, SkillSource source, int page) {
        List<SkillDefinition> available = availableSkills(player, source, SkillMode.ACTIVE);
        openSkillList(player, source, page, available, GuiType.SKILLS, "&0%source%技能 第%page%页", "&e点击选择触发器", false);
    }

    public void openPassiveMain(Player player) {
        Inventory inventory = plugin.getServer().createInventory(new GuiHolder(GuiType.PASSIVE_MAIN, null, null, 0, null), 45, plugin.color("&0刻印"));
        var service = new cn.kr.skill.service.InscriptionService(plugin);
        var data = plugin.data().get(player.getUniqueId());
        for (int i = 0; i < 5; i++) {
            String id = data.inscription(i);
            var skill = id == null ? null : plugin.skills().get(id).orElse(null);
            inventory.setItem(11 + i, !data.inscriptionUnlocked(i)
                ? item(Material.IRON_BARS, "&c刻印槽 " + (i + 1) + "（未解锁）", List.of("&7等级要求：" + service.requiredLevel(i), "&7金币：" + service.cost(i), "&e点击购买解锁"))
                : skill == null ? item(Material.AMETHYST_SHARD, "&e刻印槽 " + (i + 1), List.of("&7空槽，点击装配被动技能"))
                : item(skill.material(), skill.customModelData(), skill.display(), List.of("&a已装配", "&e左键更换 / 右键卸下")));
        }
        if (data.jewelryItems().stream().anyMatch(java.util.Objects::nonNull)) inventory.setItem(40, item(Material.CHEST, "&e取回旧珠宝", List.of("&7旧天赋树中的珠宝可在此取回")));
        inventory.setItem(PASSIVE_BACK_SLOT, item(Material.BARRIER, "&c返回", List.of()));
        player.openInventory(inventory);
    }

    public void openPassiveSelect(Player player, String slotKey, int page) {
        var skills = new cn.kr.skill.service.InscriptionService(plugin).available(player);
        int current = Math.max(0, Math.min(page, Math.max(0, (skills.size() - 1) / 45)));
        Inventory inventory = plugin.getServer().createInventory(new GuiHolder(GuiType.PASSIVE_SELECT, null, null, current, slotKey), 54, plugin.color("&0选择刻印 · " + (current + 1)));
        for (int i = current * 45; i < Math.min(skills.size(), current * 45 + 45); i++) {
            var skill = skills.get(i);
            var lore = new ArrayList<>(skill.lore()); lore.add("&e点击装配刻印");
            inventory.setItem(i % 45, item(skill.material(), skill.customModelData(), skill.display(), lore));
        }
        if (current > 0) inventory.setItem(PREV_SLOT, item(Material.ARROW, "&e上一页", List.of()));
        if ((current + 1) * 45 < skills.size()) inventory.setItem(NEXT_SLOT, item(Material.ARROW, "&e下一页", List.of()));
        inventory.setItem(BACK_SLOT, item(Material.BARRIER, "&c返回刻印", List.of()));
        inventory.setItem(47, item(Material.LAVA_BUCKET, "&c卸下刻印", List.of()));
        player.openInventory(inventory);
    }

    public void openPassiveSkills(Player player, SkillSource source, int page) {
        List<SkillDefinition> available = availableSkills(player, source, SkillMode.PASSIVE);
        openSkillList(player, source, page, available, GuiType.PASSIVE_SKILLS, "&0%source%被动 第%page%页", "&e点击查看被动详情", true);
    }

    public void openTriggerCategory(Player player, SkillSource source, String skillId) {
        openTriggerSelect(player, source, skillId, TriggerCategory.CUSTOM);
    }

    public void openTriggerSelect(Player player, SkillSource source, String skillId, TriggerCategory category) {
        SkillDefinition skill = plugin.skills().get(skillId).orElse(null);
        if (skill == null) {
            player.closeInventory();
            return;
        }
        String title = plugin.getConfig().getString("gui.title-triggers", "&0绑定 %skill%")
                .replace("%skill%", stripColor(skill.display()));
        Inventory inventory = plugin.getServer().createInventory(
                new GuiHolder(GuiType.TRIGGER_SELECT, source, skill.id(), 0, category.name()),
                27,
                plugin.color(title)
        );

        if (category == TriggerCategory.VANILLA) {
            SkillTrigger[] triggers = {
                    SkillTrigger.Q,
                    SkillTrigger.F
            };
            int[] slots = {10, 11, 12, 13, 14, 15, 16};
            for (int i = 0; i < triggers.length; i++) {
                SkillTrigger trigger = triggers[i];
                String current = plugin.data().get(player.getUniqueId()).binding(source, trigger).orElse("无");
                inventory.setItem(slots[i], item(Material.OAK_BUTTON, "&e" + trigger.display(),
                        List.of("&7当前绑定: &f" + current, "&a点击绑定此技能", "&cShift 点击解除绑定")));
            }
            inventory.setItem(22, item(Material.BARRIER, "&c返回", List.of("&7回到触发器分类")));
        } else {
            SkillTrigger[] triggers = SkillTrigger.customTriggers().toArray(new SkillTrigger[0]);
            int[] slots = {10, 11, 12, 13, 14, 15, 16};
            for (int i = 0; i < triggers.length; i++) {
                SkillTrigger trigger = triggers[i];
                String current = plugin.data().get(player.getUniqueId()).binding(source, trigger).orElse("无");
                inventory.setItem(slots[i], item(Material.BOOK, "&b" + trigger.display(),
                        List.of("&7当前绑定: &f" + current, "&a点击绑定此技能", "&cShift 点击解除绑定", "&8需要安装群内mod")));
            }
            inventory.setItem(22, item(Material.BARRIER, "&c返回", List.of("&7回到触发器分类")));
        }

        player.openInventory(inventory);
    }

    List<SkillDefinition> availableSkills(Player player, SkillSource source, SkillMode mode) {
        List<SkillDefinition> result = new ArrayList<>();
        if (source == SkillSource.EQUIPMENT) {
            Set<String> ids = new LinkedHashSet<>();
            if (mode == SkillMode.ACTIVE) {
                ids.addAll(EquipmentSkillScanner.scan(plugin, player));
            } else {
                for (SkillMatch match : EquipmentSkillScanner.scanMatches(plugin, player)) {
                    SkillDefinition def = plugin.skills().get(match.skillId()).orElse(null);
                    if (def != null && def.mode() == SkillMode.PASSIVE) {
                        ids.add(def.id());
                    }
                }
            }
            for (String skillId : ids) {
                plugin.skills().get(skillId).filter(skill -> skill.mode() == mode).ifPresent(result::add);
            }
            return result;
        }

        for (String skillId : plugin.data().get(player.getUniqueId()).learnedSkills()) {
            plugin.skills().get(skillId).filter(skill -> skill.mode() == mode).ifPresent(result::add);
        }
        return result;
    }

    static int passiveBackSlot() { return PASSIVE_BACK_SLOT; }

    public boolean canBindMore(Player player, String skillId) {
        Set<String> bound = new LinkedHashSet<>(plugin.data().get(player.getUniqueId()).boundSkillIds());
        int limit = plugin.getConfig().getInt("binding.max-equipped-skills", 5);
        boolean alreadyBound = bound.stream().anyMatch(value -> value.equalsIgnoreCase(skillId));
        return limit < 0 || alreadyBound || bound.size() < limit;
    }

    public int maxEquippedSkills() {
        return plugin.getConfig().getInt("binding.max-equipped-skills", 5);
    }

    private void openSkillList(Player player, SkillSource source, int page, List<SkillDefinition> available,
                               GuiType type, String titleTemplate, String clickText, boolean passive) {
        int maxPage = Math.max(0, (available.size() - 1) / 45);
        int currentPage = Math.max(0, Math.min(page, maxPage));
        String title = plugin.getConfig().getString(
                type == GuiType.PASSIVE_SKILLS ? "gui.title-passive-skills" : "gui.title-skills",
                titleTemplate
        ).replace("%source%", source.display())
                .replace("%page%", String.valueOf(currentPage + 1));
        Inventory inventory = plugin.getServer().createInventory(
                new GuiHolder(type, source, null, currentPage, null),
                54,
                plugin.color(title)
        );

        int start = currentPage * 45;
        int end = Math.min(start + 45, available.size());
        for (int i = start; i < end; i++) {
            SkillDefinition skill = available.get(i);
            List<String> lore = new ArrayList<>();
            lore.addAll(skill.lore());
            lore.add("&8 ");
            if (passive) {
                lore.add("&7被动触发: &f" + passiveDescription(skill));
                if (skill.passiveTrigger() == null
                        || skill.passiveTrigger() == cn.kr.skill.model.PassiveTrigger.ATTRIBUTE) {
                    lore.add("&7类型: &f属性");
                    lore.add("&7属性行数: &f" + skill.attributeLines().size());
                }
                if (!skill.potionEffects().isEmpty()) {
                    lore.add("&7原版状态效果: &f" + skill.potionEffects().size());
                }
            } else {
                lore.add("&7冷却: &f" + skill.cooldownSeconds() + "秒");
                lore.add("&7魔力: &f" + skill.manaCost());
                lore.add("&7释放时间: &f" + skill.castTimeSeconds() + "秒");
            }
            lore.add(clickText);
            inventory.setItem(i - start, item(skill.material(), skill.customModelData(), skill.display(), lore));
        }
        inventory.setItem(BACK_SLOT, item(Material.BARRIER, "&c返回", List.of()));
        if (currentPage > 0) {
            inventory.setItem(PREV_SLOT, item(Material.ARROW, "&e上一页", List.of()));
        }
        if (currentPage < maxPage) {
            inventory.setItem(NEXT_SLOT, item(Material.ARROW, "&e下一页", List.of()));
        }
        player.openInventory(inventory);
    }

    private String passiveDescription(SkillDefinition skill) {
        if (skill.passiveTrigger() == null) {
            if (!skill.attributeLines().isEmpty() && !skill.potionEffects().isEmpty()) {
                return "属性/状态效果";
            }
            if (!skill.potionEffects().isEmpty()) {
                return "状态效果";
            }
            return "属性";
        }
        return switch (skill.passiveTrigger()) {
            case TIMER -> "onTimer";
            case ATTACK -> "onAttack";
            case WEAPONS -> "Weapons 普攻";
            case DAMAGE -> "onDamage";
            case ATTRIBUTE -> "属性";
        };
    }

    ItemStack item(Material material, String name, List<String> lore) { return item(material, -1, name, lore); }

    ItemStack item(Material material, int customModelData, String name, List<String> lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(plugin.color(name));
            meta.setLore(lore.stream().map(plugin::color).toList());
            if (customModelData >= 0) meta.setCustomModelData(customModelData);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    static int previousSlot() {
        return PREV_SLOT;
    }

    static int backSlot() {
        return BACK_SLOT;
    }

    static int nextSlot() {
        return NEXT_SLOT;
    }

    private String stripColor(String text) {
        return org.bukkit.ChatColor.stripColor(plugin.color(text));
    }
}
