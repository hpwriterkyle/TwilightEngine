package cn.kr.skill.service;

import cn.kr.skill.KrSkillPlugin;
import com.google.gson.Gson;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.scheduler.BukkitTask;
import java.util.*;

/** Server authoritative health and optional AP script mirror. All mutations run on the server thread. */
public final class CombatHudService implements Listener {
    private final KrSkillPlugin plugin;
    private final Gson json = new Gson();
    private final AttachmentStore attachments = new AttachmentStore();
    private final Map<UUID, Map<UUID, Long>> tracked = new HashMap<>();
    private BukkitTask task;
    public CombatHudService(KrSkillPlugin plugin) { this.plugin = plugin; }
    public void start() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::sendAll, 2, 2);
    }
    public void stop() {
        if (task != null) task.cancel();
        HandlerList.unregisterAll(this);
        tracked.clear(); attachments.clear();
    }
    /** Optional entry point used by the supplied AP JavaScript scripts. */
    public void attachment(LivingEntity target, LivingEntity owner, String type, double value, double max,
                           long expires, long cooldown, long active) {
        if (!plugin.getServer().isPrimaryThread()) {
            plugin.getServer().getScheduler().runTask(plugin, () -> attachment(target, owner, type, value, max, expires, cooldown, active));
            return;
        }
        if (target.isDead() || !target.isValid()) return;
        if (attachments.update(target.getUniqueId(), owner.getUniqueId(), type, value, max, expires, cooldown, active)) {
            // A real attachment may accumulate even when direct damage is zero.
            if (owner instanceof Player player) track(player, target);
            else if (owner instanceof Tameable pet && pet.getOwner() instanceof Player player) track(player, target);
        }
    }
    private void track(Player player, LivingEntity target) {
        if (player.equals(target)) return;
        var targets = tracked.computeIfAbsent(player.getUniqueId(), id -> new LinkedHashMap<>());
        targets.remove(target.getUniqueId());
        targets.put(target.getUniqueId(), System.currentTimeMillis() + 30000);
        // Bound traffic and per-player work in large area attacks. Keep the most recent hits.
        while (targets.size() > 64) targets.remove(targets.keySet().iterator().next());
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void damage(EntityDamageByEntityEvent e) {
        if (e.getFinalDamage() <= 0 || !(e.getEntity() instanceof LivingEntity target)) return;
        Entity source = e.getDamager();
        if (source instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter) source = shooter;
        if (source instanceof Tameable pet && pet.getOwner() instanceof Player owner) source = owner;
        if (source instanceof Player player) track(player, target);
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void skillDamage(cn.kr.skill.api.mechanism.MechanismDamageEvent e) {
        if (e.getDamage() > 0 && e.getAttacker() instanceof Player player) track(player, e.getTarget());
    }
    @EventHandler public void quit(PlayerQuitEvent e) { clear(e.getPlayer().getUniqueId()); }
    @EventHandler public void world(PlayerChangedWorldEvent e) { clear(e.getPlayer().getUniqueId()); }
    @EventHandler public void death(EntityDeathEvent e) { clear(e.getEntity().getUniqueId()); }
    private void clear(UUID id) { tracked.remove(id); tracked.values().forEach(map -> map.remove(id)); attachments.remove(id); }
    private void sendAll() {
        long now = System.currentTimeMillis(); attachments.prune(now);
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (!plugin.views().ready(player)) { tracked.remove(player.getUniqueId()); continue; }
            List<Map<String, Object>> targets = new ArrayList<>();
            var watched = tracked.get(player.getUniqueId());
            if (watched != null) {
                var iterator = watched.entrySet().iterator();
                while (iterator.hasNext()) {
                    var entry = iterator.next(); Entity entity = plugin.getServer().getEntity(entry.getKey());
                    if (entry.getValue() <= now || !(entity instanceof LivingEntity living) || !living.isValid() || living.isDead()
                            || !entity.getWorld().equals(player.getWorld())) { iterator.remove(); continue; }
                    if (entity.getLocation().distanceSquared(player.getLocation()) > 900 || !player.canSee(entity)) continue;
                    var max = living.getAttribute(Attribute.GENERIC_MAX_HEALTH);
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("uuid", entity.getUniqueId().toString()); row.put("entityId", entity.getEntityId());
                    row.put("name", org.bukkit.ChatColor.stripColor(entity.getName()));
                    row.put("health", living.getHealth()); row.put("maxHealth", max == null ? 20 : max.getValue());
                    row.put("remainingMs", entry.getValue() - now); row.put("attachments", attachments.snapshot(entity.getUniqueId(), now));
                    targets.add(row);
                }
                if (watched.isEmpty()) tracked.remove(player.getUniqueId());
            }
            Map<String, Object> state = new LinkedHashMap<>();
            state.put("self", player.isDead() ? List.of() : attachments.snapshot(player.getUniqueId(), now));
            state.put("targets", targets);
            plugin.views().publish(player, "targets", json.toJsonTree(state).getAsJsonObject());
        }
    }
}
