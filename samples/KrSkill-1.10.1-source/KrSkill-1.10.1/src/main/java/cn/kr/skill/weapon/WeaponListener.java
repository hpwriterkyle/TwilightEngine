package cn.kr.skill.weapon;

import cn.kr.skill.KrSkillPlugin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;

public final class WeaponListener implements Listener {
    private final KrSkillPlugin plugin;
    public WeaponListener(KrSkillPlugin plugin) { this.plugin = plugin; }

    /**
     * Suppress all vanilla player left-click attacks before other plugins can
     * apply damage. MythicMobs skill damage carries skill-damage metadata and
     * is deliberately allowed through, including delayed melee hits.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (isMythicDamage(event.getEntity())) return;
        if (event.getCause() != DamageCause.ENTITY_ATTACK
                && event.getCause() != DamageCause.ENTITY_SWEEP_ATTACK) return;
        if (!(event.getDamager() instanceof Player player)) return;
        // Weapon matching only chooses a replacement skill; vanilla melee is globally disabled.
        event.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() == EquipmentSlot.HAND && event.getAction() == Action.LEFT_CLICK_BLOCK
                && plugin.weapons().match(event.getPlayer()).isPresent()) event.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMine(BlockDamageEvent event) {
        if (plugin.weapons().match(event.getPlayer()).isPresent()) event.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player player) || plugin.weapons().isCasting(player)) return;
        if (plugin.jobs() != null && plugin.jobs().isCasting(player)) {
            event.setConsumeItem(false);
            event.setCancelled(true);
            return;
        }
        var weapon = plugin.weapons().match(player).orElse(null);
        if (weapon == null) return;
        event.setConsumeItem(false);
        event.setCancelled(true);
        if (event.getHand() == EquipmentSlot.HAND && event.getBow() != null
                && event.getBow().getType() == org.bukkit.Material.BOW
                && event.getBow().isSimilar(player.getInventory().getItemInMainHand())) {
            plugin.weapons().releaseBow(player, weapon);
        }
    }
    public static boolean isMythicDamage(org.bukkit.entity.Entity victim) {
        return victim.getMetadata("skill-damage").stream()
                .anyMatch(value -> value.value() instanceof io.lumine.mythic.api.skills.damage.DamageMetadata);
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) { plugin.weapons().forget(event.getPlayer().getUniqueId()); }
}
