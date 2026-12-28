package cn.kr.skill.listener;

import cn.kr.skill.KrSkillPlugin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;

public final class SkillBookListener implements Listener {
    private final KrSkillPlugin plugin;

    public SkillBookListener(KrSkillPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (event.getHand() != EquipmentSlot.HAND && event.getHand() != EquipmentSlot.OFF_HAND) {
            return;
        }
        if (plugin.book().isSkillBook(event.getItem())) {
            plugin.book().markInteractionHandled(event);
            event.setCancelled(true);
            plugin.book().tryLearn(event.getPlayer(), event.getItem());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND && event.getHand() != EquipmentSlot.OFF_HAND) {
            return;
        }
        if (plugin.book().isSkillBook(event.getPlayer().getInventory().getItem(event.getHand()))) {
            plugin.book().markInteractionHandled(event);
            event.setCancelled(true);
            plugin.book().tryLearn(event.getPlayer(), event.getPlayer().getInventory().getItem(event.getHand()));
        }
    }
}
