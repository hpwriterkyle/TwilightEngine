package cn.kr.skill.listener;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.model.SkillTrigger;
import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class SkillTriggerListener implements Listener {
    private static final long DEDUP_WINDOW_MS = 250L;
    private static final long DROP_SUPPRESSION_MS = 300L;

    private final KrSkillPlugin plugin;
    private final Map<UUID, Map<SkillTrigger, Long>> lastFire = new HashMap<>();
    private final Map<UUID, Long> leftSuppressedUntil = new HashMap<>();
    private final Map<UUID, Long> inventoryDropAllowedUntil = new HashMap<>();

    public SkillTriggerListener(KrSkillPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onSwing(PlayerAnimationEvent event) {
        if (event.getAnimationType() != org.bukkit.event.player.PlayerAnimationType.ARM_SWING || isLeftSuppressed(event.getPlayer())) {
            return;
        }
        if (plugin.weapons().match(event.getPlayer()).isPresent()) {
            plugin.caster().trigger(event.getPlayer(), SkillTrigger.LEFT);
            return;
        }
        fire(event.getPlayer(), SkillTrigger.LEFT);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onAttackEntity(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof org.bukkit.entity.Player player) {
            if ((event.getCause() == org.bukkit.event.entity.EntityDamageEvent.DamageCause.ENTITY_ATTACK
                    || event.getCause() == org.bukkit.event.entity.EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK)
                    && !cn.kr.skill.weapon.WeaponListener.isMythicDamage(event.getEntity())
                    && !plugin.weapons().isCasting(player) && isHoldingBow(player)) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInteract(PlayerInteractEvent event) {
        if (!acceptsRightClick(event, plugin.book().wasInteractionHandled(event))) {
            return;
        }
        if (plugin.book().isSkillBook(event.getItem())) {
            return;
        }
        if (event.getHand() == EquipmentSlot.HAND) {
            fire(event.getPlayer(), SkillTrigger.RIGHT);
            return;
        }
        if (event.getHand() == EquipmentSlot.OFF_HAND) {
            ItemStack main = event.getPlayer().getInventory().getItemInMainHand();
            if (main == null || main.getType() == Material.AIR) {
                fire(event.getPlayer(), SkillTrigger.RIGHT);
            }
        }
    }

    static boolean acceptsRightClick(PlayerInteractEvent event, boolean handledSkillBook) {
        if (handledSkillBook) return false;
        Action action = event.getAction();
        // Bukkit marks air clicks cancelled because there is no block to use.
        // That result must not suppress custom RIGHT bindings.
        if (action == Action.RIGHT_CLICK_AIR) return true;
        return action == Action.RIGHT_CLICK_BLOCK && !event.isCancelled();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (event.isCancelled() || plugin.book().wasInteractionHandled(event)) {
            return;
        }
        if (event.getHand() == EquipmentSlot.HAND || event.getHand() == EquipmentSlot.OFF_HAND) {
            if (plugin.book().isSkillBook(event.getPlayer().getInventory().getItemInMainHand())) {
                event.setCancelled(true);
                return;
            }
            fire(event.getPlayer(), SkillTrigger.RIGHT);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSwapHand(PlayerSwapHandItemsEvent event) {
        if (event.isCancelled()) return;
        var player = event.getPlayer();
        if (player.isSneaking()) {
            // TrMenu listens at HIGHEST with ignoreCancelled=true. Keep the event
            // visible regardless of registration order, while preserving both hands.
            event.setMainHandItem(player.getInventory().getItemInMainHand().clone());
            event.setOffHandItem(player.getInventory().getItemInOffHand().clone());
            return;
        }
        if (cn.kr.skill.KrRogueGuard.blocked(player)) return;
        event.setCancelled(true);
        if (plugin.jobUi() == null || !plugin.jobUi().clientReady(player)) fire(player, SkillTrigger.F);
    }

    /** Marks a real inventory drag-out drop. Q drops never generate this click. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof org.bukkit.entity.Player player)) return;
        if (allowsInventoryDrop(event)) {
            inventoryDropAllowedUntil.put(player.getUniqueId(), System.currentTimeMillis() + 500L);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (cn.kr.skill.KrRogueGuard.blocked(event.getPlayer())) return;
        UUID id = event.getPlayer().getUniqueId();
        if (inventoryDropAllowedUntil.getOrDefault(id, 0L) >= System.currentTimeMillis()) {
            inventoryDropAllowedUntil.remove(id);
            return;
        }
        inventoryDropAllowedUntil.remove(id);
        event.setCancelled(true);
        leftSuppressedUntil.put(id, System.currentTimeMillis() + DROP_SUPPRESSION_MS);
        if (plugin.jobUi() == null || !plugin.jobUi().clientReady(event.getPlayer())) fire(event.getPlayer(), SkillTrigger.Q);
    }

    static boolean allowsInventoryDrop(InventoryClickEvent event) {
        return event.getRawSlot() == -999
                && event.getClick() == ClickType.WINDOW_BORDER_LEFT
                && event.getCursor() != null
                && event.getCursor().getType() != null
                && !event.getCursor().getType().name().endsWith("_AIR")
                && !event.getCursor().getType().name().equals("AIR");
    }

    private void fire(org.bukkit.entity.Player player, SkillTrigger trigger) {
        long now = System.currentTimeMillis();
        if ((trigger == SkillTrigger.LEFT || trigger == SkillTrigger.SHIFT_LEFT) && isLeftSuppressed(player)) {
            return;
        }
        Map<SkillTrigger, Long> timings = lastFire.computeIfAbsent(player.getUniqueId(), ignored -> new HashMap<>());
        long last = timings.getOrDefault(trigger, 0L);
        if (now - last < DEDUP_WINDOW_MS) {
            return;
        }
        timings.put(trigger, now);
        plugin.caster().trigger(player, trigger);
    }

    private boolean isLeftSuppressed(org.bukkit.entity.Player player) {
        return leftSuppressedUntil.getOrDefault(player.getUniqueId(), 0L) > System.currentTimeMillis();
    }

    private boolean isHoldingBow(org.bukkit.entity.Player player) {
        Material type = player.getInventory().getItemInMainHand().getType();
        return type == Material.BOW || type == Material.CROSSBOW;
    }
}
