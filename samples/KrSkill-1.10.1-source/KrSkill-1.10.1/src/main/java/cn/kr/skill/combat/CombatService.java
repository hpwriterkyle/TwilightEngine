package cn.kr.skill.combat;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.KrRogueGuard;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.scheduler.BukkitTask;
import java.util.*;

/** Authoritative shield settlement runs after AP has replaced Bukkit's base damage. */
@SuppressWarnings("deprecation")
public final class CombatService implements Listener {
    private final KrSkillPlugin plugin;
    private final StaminaService stamina;
    private final RollSkillBridge rollSkill;
    private final java.util.function.LongSupplier clock;
    private String rollProblem;
    private final Map<EntityDamageEvent, Boolean> shieldHits = new WeakHashMap<>();
    private final Map<UUID, EntityDamageEvent> activeDamage = new HashMap<>();
    private final Map<UUID, Long> brokenUntil = new HashMap<>(), rollUntil = new HashMap<>(), rollingUntil = new HashMap<>();
    private BukkitTask task;
    private long ticks;
    public CombatService(KrSkillPlugin plugin, StaminaService stamina) { this(plugin, stamina, RollSkillBridge.mythic()); }
    CombatService(KrSkillPlugin plugin, StaminaService stamina, RollSkillBridge rollSkill) {
        this(plugin, stamina, rollSkill, System::currentTimeMillis);
    }
    CombatService(KrSkillPlugin plugin, StaminaService stamina, RollSkillBridge rollSkill, java.util.function.LongSupplier clock) {
        this.plugin = plugin; this.stamina = stamina; this.rollSkill = rollSkill; this.clock = clock;
    }
    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
    }
    public void stop() {
        if (task != null) task.cancel();
        for (Player player : Bukkit.getOnlinePlayers()) send(player, 0, 0, false, "");
        shieldHits.clear(); activeDamage.clear(); brokenUntil.clear(); rollUntil.clear(); rollingUntil.clear();
    }
    public void reload() { rollProblem = null; stamina.reload(); for (Player player : Bukkit.getOnlinePlayers()) sync(player, ""); }
    public boolean enabled() { return plugin.getConfig().getBoolean("stamina.enabled", true); }
    public boolean canRaise(Player player) {
        return enabled() && !player.isDead() && player.getGameMode() != GameMode.SPECTATOR
                && !KrRogueGuard.blocked(player) && brokenUntil.getOrDefault(player.getUniqueId(), 0L) <= now()
                && rollingUntil.getOrDefault(player.getUniqueId(), 0L) <= now() && stamina.current(player) > 0;
    }
    private long now() { return clock.getAsLong(); }
    private void tick() {
        ticks++;
        if (!enabled()) return;
        if (ticks % 20 == 0) {
            long now = now();
            brokenUntil.values().removeIf(until -> until <= now);
            rollUntil.values().removeIf(until -> until <= now);
            rollingUntil.values().removeIf(until -> until <= now);
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            // Wait for AP's player initialization listener to run before installing sources.
            stamina.initialize(player);
            if (ticks % 20 == 0) stamina.recover(player);
            boolean canRaise = canRaise(player);
            if (hasShield(player)) {
                long remaining = brokenUntil.getOrDefault(player.getUniqueId(), 0L) - now();
                if (remaining > 0) player.setCooldown(Material.SHIELD, Math.max(1, (int) ((remaining + 49) / 50)));
                else if (!canRaise) player.setCooldown(Material.SHIELD, Math.max(player.getCooldown(Material.SHIELD), 2));
            }
            if (ticks % 4 == 0) sync(player, "");
        }
    }
    public void sync(Player player, String animation) {
        send(player, stamina.current(player), stamina.maximum(player), canRaise(player), animation);
    }
    private void send(Player player, double current, double maximum, boolean allowed, String animation) {
        if (plugin.views() == null || !plugin.views().ready(player)) return;
        var state = new com.google.gson.JsonObject();
        state.addProperty("enabled", enabled() && task != null && !task.isCancelled());
        state.addProperty("current", current);
        state.addProperty("maximum", maximum);
        state.addProperty("allowed", allowed);
        state.addProperty("animation", animation);
        plugin.views().publish(player, "combat", state);
    }
    public boolean roll(Player player, String direction) {
        if (!enabled() || !player.hasPermission("krskill.use") || player.isDead()
                || player.getGameMode() == GameMode.SPECTATOR || KrRogueGuard.blocked(player)
                || player.isInsideVehicle() || player.isGliding() || player.isSwimming()
                || rollUntil.getOrDefault(player.getUniqueId(), 0L) > now()
                || plugin.caster().isCasting(player) || (plugin.weapons() != null && plugin.weapons().isCasting(player))) return false;
        RollDirection selectedDirection = RollDirection.parse(direction);
        String directionPath = "combat.roll.directions." + selectedDirection.key();
        String mythicSkill = plugin.getConfig().getString(directionPath + ".mythic-skill", "").trim();
        if (mythicSkill.isEmpty()) mythicSkill = plugin.getConfig().getString("combat.roll.mythic-skill", "KrSkill_Roll").trim();
        if (!mythicSkill.isEmpty() && !rollSkill.exists(mythicSkill)) {
            warnRoll("翻滚 MythicMobs 技能不存在：" + mythicSkill);
            player.sendMessage("§c翻滚技能尚未配置，请联系管理员。");
            return false;
        }
        int cost = Math.max(1, plugin.getConfig().getInt("combat.roll.cost", 40));
        if (!stamina.spend(player, cost, false)) { player.sendMessage("§c精力不足，翻滚需要 " + cost + " 点精力。"); return false; }
        long cooldown = Math.max(1, plugin.getConfig().getLong("combat.roll.global-cooldown-ticks", plugin.getConfig().getLong("combat.roll.cooldown-ticks", 16))) * 50;
        rollUntil.put(player.getUniqueId(), now() + cooldown);
        int duration = Math.max(1, plugin.getConfig().getInt("combat.roll.duration-ticks", 8));
        rollingUntil.put(player.getUniqueId(), now() + duration * 50L);
        // Set cooldown first so a Mythic skill cannot recursively trigger this roll.
        if (!mythicSkill.isEmpty()) {
            boolean success;
            try { success = rollSkill.cast(player, mythicSkill); }
            catch (RuntimeException ex) { success = false; warnRoll("翻滚 MythicMobs 技能异常：" + mythicSkill + " (" + ex.getMessage() + ")"); }
            if (!success) {
                rollUntil.remove(player.getUniqueId()); rollingUntil.remove(player.getUniqueId());
                stamina.write(player, stamina.current(player) + cost);
                warnRoll("翻滚 MythicMobs 技能释放失败：" + mythicSkill);
                player.sendMessage("§c翻滚技能释放失败，已退还精力。");
                return false;
            }
            rollProblem = null;
        }
        double legacySpeed = plugin.getConfig().getDouble("combat.roll.speed", 0.9);
        double horizontal = finiteMovement(plugin.getConfig().getDouble(directionPath + ".x", legacySpeed), 0.9, 0, 4);
        double vertical = finiteMovement(plugin.getConfig().getDouble(directionPath + ".y", 0.15), 0.15, -4, 4);
        player.setCooldown(Material.SHIELD, Math.max(player.getCooldown(Material.SHIELD), duration));
        player.setVelocity(selectedDirection.velocity(player.getLocation().getYaw(), horizontal, vertical));
        // Roll animations are entirely controlled by the configured MythicMobs skill.
        sync(player, "");
        if (plugin.mechanisms() != null) plugin.mechanisms().signal(cn.kr.skill.api.mechanism.MechanismTrigger.ROLL, player, player, java.util.UUID.randomUUID().toString());
        return true;
    }
    private static double finiteMovement(double value, double fallback, double min, double max) {
        return Double.isFinite(value) ? Math.max(min, Math.min(max, value)) : fallback;
    }
    private void warnRoll(String problem) {
        if (!problem.equals(rollProblem)) { plugin.getLogger().warning(problem); rollProblem = problem; }
    }
    @EventHandler(priority = EventPriority.LOWEST)
    public void capture(EntityDamageEvent event) {
        if (!enabled() || !(event.getEntity() instanceof Player player)) return;
        activeDamage.put(player.getUniqueId(), event);
        shieldHits.put(event, event.isApplicable(EntityDamageEvent.DamageModifier.BLOCKING)
                && event.getDamage(EntityDamageEvent.DamageModifier.BLOCKING) < 0);
    }
    /** AP fires its shield event for every player hit, even when the hit is from behind. */
    public ShieldTier preview(Player player, double damage) {
        EntityDamageEvent parent = activeDamage.get(player.getUniqueId());
        if (!enabled() || parent == null || parent.isCancelled() || !Boolean.TRUE.equals(shieldHits.get(parent))
                || !canRaise(player) || !Double.isFinite(damage) || damage <= 0) return null;
        return ShieldTier.forDamage(damage, player.getMaxHealth());
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void settle(EntityDamageEvent event) {
        if (!enabled() || !(event.getEntity() instanceof Player player)
                || !Boolean.TRUE.equals(shieldHits.get(event))) return;
        double damage = event.getDamage();
        if (!Double.isFinite(damage) || damage <= 0) return;
        if (!canRaise(player)) { event.setDamage(EntityDamageEvent.DamageModifier.BLOCKING, 0); return; }
        ShieldTier tier = ShieldTier.forDamage(damage, player.getMaxHealth());
        if (!stamina.spend(player, tier.cost(), true)) { event.setDamage(EntityDamageEvent.DamageModifier.BLOCKING, 0); return; }
        event.setDamage(EntityDamageEvent.DamageModifier.BLOCKING, -damage * (1 - tier.damageTaken()));
        if (tier.breaksShield()) {
            int lock = Math.max(1, plugin.getConfig().getInt("combat.shield.break-lock-ticks", 60));
            brokenUntil.put(player.getUniqueId(), now() + lock * 50L);
            player.setCooldown(Material.SHIELD, Math.max(player.getCooldown(Material.SHIELD), lock));
            player.playEffect(EntityEffect.SHIELD_BREAK);
            sync(player, plugin.getConfig().getString("combat.shield.break-animation", "krskill_shield_break"));
        } else sync(player, "");
    }
    @EventHandler(priority = EventPriority.MONITOR)
    public void finish(EntityDamageEvent event) {
        shieldHits.remove(event);
        if (event.getEntity() instanceof Player player) activeDamage.remove(player.getUniqueId(), event);
    }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void interact(PlayerInteractEvent event) {
        if (!enabled() || (event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_AIR && event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) || event.getItem() == null || event.getItem().getType() != Material.SHIELD) return;
        if (!canRaise(event.getPlayer())) event.setUseItemInHand(Event.Result.DENY);
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void interactEntity(PlayerInteractEntityEvent event) {
        var stack = event.getHand() == EquipmentSlot.HAND ? event.getPlayer().getInventory().getItemInMainHand() : event.getPlayer().getInventory().getItemInOffHand();
        if (enabled() && stack.getType() == Material.SHIELD && !canRaise(event.getPlayer())) event.setCancelled(true);
    }
    @EventHandler public void quit(PlayerQuitEvent event) { forget(event.getPlayer()); }
    @EventHandler public void death(PlayerDeathEvent event) {
        rollUntil.remove(event.getEntity().getUniqueId()); rollingUntil.remove(event.getEntity().getUniqueId());
    }
    private void forget(Player player) {
        UUID id = player.getUniqueId(); stamina.forget(id); activeDamage.remove(id);
    }
    private boolean hasShield(Player player) {
        return player.getInventory().getItemInMainHand().getType() == Material.SHIELD || player.getInventory().getItemInOffHand().getType() == Material.SHIELD;
    }
}
