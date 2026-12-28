package cn.kr.skill.gui;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.model.SkillSource;
import cn.kr.skill.model.SkillTrigger;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import java.util.Map;

public final class SkillGuiListener implements Listener {
    private final KrSkillPlugin plugin;

    public SkillGuiListener(KrSkillPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        Inventory clicked = event.getClickedInventory();
        if (clicked == null) {
            return;
        }
        InventoryHolder holder = event.getView().getTopInventory().getHolder();
        if (!(holder instanceof GuiHolder gui)) {
            return;
        }
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (event.getClickedInventory() != event.getView().getTopInventory()) {
            if (gui.type() == GuiType.AUTO_ATTACK && event.isShiftClick()) {
                event.setCancelled(true);
                handleAutoAttackInventoryShift(player, event);
            }
            return;
        }

        event.setCancelled(true);
        int slot = event.getRawSlot();
        switch (gui.type()) {
            case MAIN -> handleMain(player, slot);
            case SKILLS -> handleSkills(player, gui, slot);
            case PASSIVE_MAIN -> handlePassiveMain(player, slot, event);
            case PASSIVE_SKILLS -> handlePassiveSkills(player, gui, slot);
            case PASSIVE_SELECT -> handlePassiveSelect(player, gui, slot);
            case TRIGGER_CATEGORY -> handleTriggerCategory(player, gui, slot);
            case TRIGGER_SELECT -> handleTriggerSelect(player, gui, slot, event.getClick());
            case AUTO_ATTACK -> handleAutoAttack(player, slot, event);
            case DEATH_SPECTATOR_SETTINGS -> handleDeathSpectatorSettings(player, slot);
        }
    }

    @EventHandler
    public void onDrag(org.bukkit.event.inventory.InventoryDragEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof GuiHolder gui)) return;
        if (gui.type() != GuiType.AUTO_ATTACK) { event.setCancelled(true); return; }
        int target = -1;
        for (int slot : event.getRawSlots()) {
            if (slot == 11 || slot == 15) { target = slot; break; }
        }
        if (target < 0) return; // Dragging inside the player's inventory remains vanilla.
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ItemStack cursor = event.getOldCursor();
        if (!plugin.gui().isAutoItem(cursor)) return;
        int index = target == 11 ? 0 : 1;
        ItemStack old = plugin.data().get(player.getUniqueId()).autoUseItem(index);
        if (old != null && !player.getInventory().addItem(old).isEmpty()) {
            player.sendMessage(plugin.color("&c背包没有空间取出原自动道具。"));
            return;
        }
        plugin.gui().setAutoItem(player, index, cursor.clone());
        event.setCursor(new ItemStack(org.bukkit.Material.AIR));
        plugin.getServer().getScheduler().runTask(plugin, () -> plugin.gui().openAutoAttack(player));
    }

    private void handleAutoAttackInventoryShift(Player player, InventoryClickEvent event) {
        ItemStack current = event.getCurrentItem();
        if (!plugin.gui().isAutoItem(current)) return;
        var data = plugin.data().get(player.getUniqueId());
        int index = data.autoUseItem(0) == null ? 0 : data.autoUseItem(1) == null ? 1 : -1;
        if (index < 0) { player.sendMessage(plugin.color("&c自动道具槽已满。")); return; }
        plugin.gui().setAutoItem(player, index, current.clone());
        event.setCurrentItem(null);
        plugin.gui().openAutoAttack(player);
    }

    private void handleDeathSpectatorSettings(Player player, int slot) {
        if (slot != 4) {
            return;
        }
        boolean enabled = plugin.gui().toggleDeathSpectator(player);
        player.sendMessage(plugin.prefixed(enabled
                ? "death-spectator-setting-enabled"
                : "death-spectator-setting-disabled"));
        plugin.gui().openDeathSpectatorSettings(player);
    }

    private void handleAutoAttack(Player player, int slot, InventoryClickEvent event) {
        if (slot == 18) {
            plugin.gui().openMain(player);
            return;
        }
        if (slot == 4) {
            plugin.gui().toggleAutoAttack(player);
            plugin.gui().openAutoAttack(player);
            return;
        }
        int index = slot == 11 || slot == 20 || slot == 22 ? 0 : slot == 15 || slot == 24 || slot == 26 ? 1 : -1;
        if (index < 0) return;
        if (slot == (index == 0 ? 20 : 24)) {
            plugin.gui().cycleAutoCondition(player, index);
            plugin.gui().openAutoAttack(player);
            return;
        }
        if (slot == (index == 0 ? 22 : 26)) {
            plugin.gui().cycleAutoThreshold(player, index);
            plugin.gui().openAutoAttack(player);
            return;
        }
        ItemStack cursor = event.getCursor();
        if (cursor != null && !cursor.getType().isAir()) {
            if (!plugin.gui().isAutoItem(cursor)) {
                player.sendMessage(plugin.color("&c只能放入食物或药水。"));
                return;
            }
            ItemStack old = plugin.data().get(player.getUniqueId()).autoUseItem(index);
            if (old != null && !player.getInventory().addItem(old).isEmpty()) return;
            plugin.gui().setAutoItem(player, index, cursor.clone());
            event.setCursor(new ItemStack(org.bukkit.Material.AIR));
            plugin.gui().openAutoAttack(player);
            return;
        }
        ItemStack old = plugin.data().get(player.getUniqueId()).autoUseItem(index);
        if (old != null && player.getInventory().addItem(old).isEmpty()) {
            plugin.gui().setAutoItem(player, index, null);
            plugin.gui().openAutoAttack(player);
        }
    }

    private void handleMain(Player player, int slot) {
        if (slot == 4) {
            plugin.jobs().open(player);
        } else if (slot == 20) {
            plugin.gui().openSkills(player, SkillSource.EQUIPMENT, 0);
        } else if (slot == 22) {
            plugin.gui().openPassiveMain(player);
        } else if (slot == 24) {
            plugin.gui().openSkills(player, SkillSource.LEARNED, 0);
        } else if (slot == 44) {
            boolean enabled = plugin.gui().toggleMessageNotifications(player);
            player.sendMessage(plugin.prefixed("message-toggle-result")
                    .replace("%type%", plugin.msg("message-toggle-all"))
                    .replace("%state%", plugin.msg(enabled ? "message-on" : "message-off")));
            plugin.gui().openMain(player);
        }
    }

    private void handlePassiveMain(Player player, int slot, InventoryClickEvent event) {
        var service = new cn.kr.skill.service.InscriptionService(plugin);
        if (slot == 40) { player.sendMessage(service.recoverJewelry(player)); plugin.gui().openPassiveMain(player); return; }
        if (slot == SkillGuiService.passiveBackSlot()) { plugin.gui().openMain(player); return; }
        int index = slot - 11;
        if (index < 0 || index >= 5) return;
        if (!plugin.data().get(player.getUniqueId()).inscriptionUnlocked(index)) {
            String problem = service.unlock(player, index); player.sendMessage(problem.isEmpty() ? "§a刻印槽已解锁" : "§c" + problem);
            plugin.gui().openPassiveMain(player);
        } else if (event.isRightClick()) {
            service.unequip(player, index); plugin.gui().openPassiveMain(player);
        } else plugin.gui().openPassiveSelect(player, Integer.toString(index), 0);
    }

    private void handleSkills(Player player, GuiHolder gui, int slot) {
        if (slot == SkillGuiService.previousSlot()) {
            plugin.gui().openSkills(player, gui.source(), Math.max(0, gui.page() - 1));
            return;
        }
        if (slot == SkillGuiService.nextSlot()) {
            plugin.gui().openSkills(player, gui.source(), gui.page() + 1);
            return;
        }
        if (slot == SkillGuiService.backSlot()) {
            plugin.gui().openMain(player);
            return;
        }
        int index = gui.page() * 45 + slot;
        ItemStack item = eventItem(player.getOpenInventory().getTopInventory(), slot);
        if (item == null || !item.hasItemMeta() || index < 0) {
            return;
        }
        var skills = plugin.gui().availableSkills(player, gui.source(), cn.kr.skill.model.SkillMode.ACTIVE);
        if (index >= skills.size()) {
            return;
        }
        plugin.gui().openTriggerCategory(player, gui.source(), skills.get(index).id());
    }

    private void handlePassiveSkills(Player player, GuiHolder gui, int slot) {
        if (slot == SkillGuiService.previousSlot()) {
            plugin.gui().openPassiveSkills(player, gui.source(), Math.max(0, gui.page() - 1));
            return;
        }
        if (slot == SkillGuiService.nextSlot()) {
            plugin.gui().openPassiveSkills(player, gui.source(), gui.page() + 1);
            return;
        }
        if (slot == SkillGuiService.backSlot()) {
            plugin.gui().openPassiveMain(player);
            return;
        }
        int index = gui.page() * 45 + slot;
        ItemStack item = eventItem(player.getOpenInventory().getTopInventory(), slot);
        if (item == null || !item.hasItemMeta() || index < 0) {
            return;
        }
        var skills = plugin.gui().availableSkills(player, gui.source(), cn.kr.skill.model.SkillMode.PASSIVE);
        if (index >= skills.size()) {
            return;
        }
        player.sendMessage(plugin.color("&e被动技能仅供查看，实际触发由系统自动处理"));
    }

    private void handlePassiveSelect(Player player, GuiHolder gui, int slot) {
        if (slot == SkillGuiService.previousSlot()) {
            plugin.gui().openPassiveSelect(player, gui.mode(), Math.max(0, gui.page() - 1));
            return;
        }
        if (slot == SkillGuiService.nextSlot()) {
            plugin.gui().openPassiveSelect(player, gui.mode(), gui.page() + 1);
            return;
        }
        if (slot == SkillGuiService.backSlot()) {
            plugin.gui().openPassiveMain(player);
            return;
        }
        if (slot == 47) {
            new cn.kr.skill.service.InscriptionService(plugin).unequip(player, Integer.parseInt(gui.mode()));
            player.sendMessage(plugin.color("&e当前被动槽已卸下。"));
            plugin.gui().openPassiveMain(player);
            return;
        }
        int index = gui.page() * 45 + slot;
        ItemStack clicked = eventItem(player.getOpenInventory().getTopInventory(), slot);
        if (clicked == null || !clicked.hasItemMeta() || index < 0) {
            return;
        }
        if (slot >= 45) return;
        var service = new cn.kr.skill.service.InscriptionService(plugin);
        var skills = service.available(player);
        if (index >= skills.size()) return;
        var skill = skills.get(index);
        String problem = service.equip(player, Integer.parseInt(gui.mode()), skill.id());
        if (!problem.isEmpty()) { player.sendMessage("§c" + problem); return; }
        player.sendMessage(plugin.color("&a已安装被动技能 &f" + plugin.color(skill.display())));
        plugin.gui().openPassiveMain(player);
    }

    private void handleTriggerCategory(Player player, GuiHolder gui, int slot) {
        if (slot == 22) {
            plugin.gui().openSkills(player, gui.source(), 0);
            return;
        }
        if (slot == 11) {
            plugin.gui().openTriggerSelect(player, gui.source(), gui.skillId(), TriggerCategory.VANILLA);
        } else if (slot == 15) {
            plugin.gui().openTriggerSelect(player, gui.source(), gui.skillId(), TriggerCategory.CUSTOM);
        }
    }

    private void handleTriggerSelect(Player player, GuiHolder gui, int slot, ClickType click) {
        if (slot == 22) {
            plugin.gui().openTriggerCategory(player, gui.source(), gui.skillId());
            return;
        }

        TriggerCategory category;
        try {
            category = TriggerCategory.valueOf(gui.mode());
        } catch (IllegalArgumentException ex) {
            plugin.gui().openTriggerCategory(player, gui.source(), gui.skillId());
            return;
        }

        SkillTrigger trigger = triggerAt(category, slot);
        if (trigger == null) {
            return;
        }

        if (click == ClickType.SHIFT_LEFT || click == ClickType.SHIFT_RIGHT) {
            plugin.data().get(player.getUniqueId()).unbind(gui.source(), trigger);
            plugin.data().save(player.getUniqueId());
            player.sendMessage(plugin.prefixed("unbound")
                    .replace("%source%", gui.source().display())
                    .replace("%trigger%", trigger.display()));
            plugin.gui().openTriggerSelect(player, gui.source(), gui.skillId(), category);
            return;
        }

        if (!new cn.kr.skill.service.SkillLoadoutService(plugin).bind(player, gui.source(), gui.skillId(), trigger)) {
            player.sendMessage(plugin.color("&c该技能当前不可装配。")); return;
        }
        player.sendMessage(plugin.prefixed("bound")
                .replace("%skill%", gui.skillId())
                .replace("%trigger%", trigger.display()));
        plugin.gui().openTriggerSelect(player, gui.source(), gui.skillId(), category);
    }

    private SkillTrigger triggerAt(TriggerCategory category, int slot) {
        return switch (category) {
            case VANILLA -> switch (slot) {
                case 10 -> SkillTrigger.Q;
                case 11 -> SkillTrigger.F;
                default -> null;
            };
            case CUSTOM -> switch (slot) {
                case 10 -> SkillTrigger.R;
                case 11 -> SkillTrigger.T;
                case 12 -> SkillTrigger.G;
                case 13 -> SkillTrigger.H;
                case 14 -> SkillTrigger.V;
                case 15 -> SkillTrigger.Q;
                case 16 -> SkillTrigger.F;
                default -> null;
            };
        };
    }

    private ItemStack eventItem(Inventory inventory, int slot) {
        return inventory.getItem(slot);
    }
}
