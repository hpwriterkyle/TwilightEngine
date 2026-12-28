package cn.kr.skill.scroll;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.gui.GuiHolder;
import cn.kr.skill.gui.GuiType;
import io.lumine.mythic.bukkit.events.MythicMobDeathEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerLevelChangeEvent;

public final class SkillScrollListener implements Listener {
    private final KrSkillPlugin plugin;
    public SkillScrollListener(KrSkillPlugin plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!(event.getView().getTopInventory().getHolder() instanceof GuiHolder holder)) return;
        if (holder.type() != GuiType.SCROLL_LIST && holder.type() != GuiType.SCROLL_TREE) return;
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;
        event.setCancelled(true);
        if (holder.type() == GuiType.SCROLL_LIST) {
            int slot = event.getRawSlot();
            if (slot == 45) { plugin.scrolls().openScrollList(player, holder.page() - 1); return; }
            if (slot == 53) { plugin.scrolls().openScrollList(player, holder.page() + 1); return; }
            if (slot == 49) { player.closeInventory(); return; }
            int index = holder.page() * 45 + slot;
            if (slot < 0 || slot >= 45 || index >= plugin.scrolls().registry().all().size()) return;
            plugin.scrolls().openScroll(player, plugin.scrolls().registry().all().get(index).id(), 0);
        } else {
            plugin.scrolls().clickTask(player, holder.skillId(), holder.page(), event.getRawSlot());
        }
    }

    @EventHandler
    public void onBossDeath(MythicMobDeathEvent event) {
        if (event.getKiller() instanceof Player killer && event.getMobType() != null) {
            plugin.scrolls().recordBossKill(killer, event.getMobType().getInternalName());
        }
    }

    @EventHandler
    public void onLevelChange(PlayerLevelChangeEvent event) {
        // Level tasks are checked when the player clicks their active node; this event only refreshes open GUIs.
        if (event.getPlayer().getOpenInventory().getTopInventory().getHolder() instanceof GuiHolder holder
                && holder.type() == GuiType.SCROLL_TREE) {
            plugin.getServer().getScheduler().runTask(plugin, () -> plugin.scrolls().openScroll(event.getPlayer(), holder.skillId(), holder.page()));
        }
    }
}
