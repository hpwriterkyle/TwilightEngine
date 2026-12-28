package cn.kr.skill.service;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.model.SkillDefinition;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.constants.MobKeys;
import io.lumine.mythic.core.mobs.ActiveMob;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Spawns configured MythicMobs without invoking MythicMobs' SummonMechanic. */
public final class SkillSummonService implements Listener {
    private final KrSkillPlugin plugin;
    private final Map<Key, State> states = new HashMap<>();
    private MythicSummonOwner ownerBinding;

    public SkillSummonService(KrSkillPlugin plugin) {
        this.plugin = plugin;
    }

    public void ensure(Player player, SkillDefinition skill) {
        if (cn.kr.skill.KrRogueGuard.blocked(player)) return;
        if (skill.summonMob().isBlank()) return;
        Key key = new Key(player.getUniqueId(), skill.id().toLowerCase(java.util.Locale.ROOT));
        State state = states.get(key);
        if (state == null) {
            spawn(player, skill, key);
            return;
        }
        if (state.entityUuid != null) {
            Entity entity = plugin.getServer().getEntity(state.entityUuid);
            if (entity != null && entity.isValid() && !entity.isDead()) {
                // Keep the MythicMobs owner link authoritative.  @owner,
                // ownertarget and gotoowner all read ActiveMob's owner UUID,
                // rather than Bukkit's generic entity metadata.
                if (state.activeMob != null && !bindOwner(state.activeMob, player)) {
                    removeEntity(state);
                    state.entityUuid = null;
                    state.activeMob = null;
                } else {
                    return;
                }
            }
            removeEntity(state);
            state.entityUuid = null;
            state.activeMob = null;
        }
        if (state.respawnTask == null) scheduleRespawn(player, skill, key);
    }

    public void reconcile(Player player, Set<String> activeSummonSkillIds) {
        Set<Key> stale = new HashSet<>();
        for (Key key : states.keySet()) {
            if (key.playerId.equals(player.getUniqueId()) && !activeSummonSkillIds.contains(key.skillId)) stale.add(key);
        }
        for (Key key : stale) remove(key, true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        for (Map.Entry<Key, State> entry : states.entrySet()) {
            State state = entry.getValue();
            if (event.getEntity().getUniqueId().equals(state.entityUuid)) {
                state.entityUuid = null;
                state.activeMob = null;
                Player player = plugin.getServer().getPlayer(entry.getKey().playerId);
                SkillDefinition skill = plugin.skills().get(entry.getKey().skillId).orElse(null);
                if (player != null && skill != null) scheduleRespawn(player, skill, entry.getKey());
                return;
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        for (Key key : new HashSet<>(states.keySet())) {
            if (key.playerId.equals(event.getPlayer().getUniqueId())) remove(key, true);
        }
    }

    public void stop() {
        for (Key key : new HashSet<>(states.keySet())) remove(key, true);
        states.clear();
    }

    private void scheduleRespawn(Player player, SkillDefinition skill, Key key) {
        State state = states.computeIfAbsent(key, ignored -> new State());
        if (state.respawnTask != null) return;
        long ticks = Math.max(1L, Math.round(skill.summonRespawnSeconds() * 20.0D));
        state.respawnTask = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            State current = states.get(key);
            if (current != state) return;
            current.respawnTask = null;
            SkillDefinition latest = plugin.skills().get(key.skillId).orElse(null);
            if (player.isOnline() && latest != null && !latest.summonMob().isBlank()
                    && (plugin.data().get(player.getUniqueId()).isPassiveEquipped(latest.id())
                        || (plugin.jobs() != null && plugin.jobs().hasSoul(player, latest.id())))) {
                spawn(player, latest, key);
            }
        }, ticks);
    }

    private void spawn(Player player, SkillDefinition skill, Key key) {
        if (cn.kr.skill.KrRogueGuard.blocked(player)) return;
        State state = states.computeIfAbsent(key, ignored -> new State());
        ActiveMob spawned = null;
        try {
            spawned = MythicBukkit.inst().getMobManager().spawnMob(skill.summonMob(), player.getLocation(), 1.0D);
            if (spawned == null || spawned.getEntity() == null || spawned.getEntity().getBukkitEntity() == null) {
                if (spawned != null) removeActiveMob(spawned);
                scheduleRespawn(player, skill, key);
                return;
            }
            if (!bindOwner(spawned, player)) {
                removeActiveMob(spawned);
                state.activeMob = null;
                state.entityUuid = null;
                scheduleRespawn(player, skill, key);
                return;
            }
            state.activeMob = spawned;
            state.entityUuid = spawned.getEntity().getBukkitEntity().getUniqueId();
        } catch (Throwable error) {
            if (spawned != null) removeActiveMob(spawned);
            state.activeMob = null;
            state.entityUuid = null;
            plugin.getLogger().warning("Failed to spawn configured summon '" + skill.summonMob()
                    + "' for skill '" + skill.id() + "': " + error);
            scheduleRespawn(player, skill, key);
        }
    }

    /**
     * Mirrors MythicMobs' setowner mechanic.  The UUID is the value consumed
     * by @owner and owner targeters; setting only Bukkit tameable metadata is
     * insufficient for custom MythicMobs entities.
     */
    private boolean bindOwner(ActiveMob mob, Player player) {
        try {
            if (ownerBinding == null) {
                ownerBinding = new MythicSummonOwner(MobKeys.OWNER, MobKeys.PARENT);
            }
            ownerBinding.bind(mob, player);
            return true;
        } catch (Throwable error) {
            plugin.getLogger().warning("Failed to bind summon owner for " + player.getName()
                    + ": " + error);
            return false;
        }
    }

    private void removeActiveMob(ActiveMob mob) {
        try {
            mob.remove();
        } catch (Throwable ignored) {
            try {
                Entity entity = mob.getEntity() == null ? null : mob.getEntity().getBukkitEntity();
                if (entity != null && entity.isValid()) entity.remove();
            } catch (Throwable ignoredAgain) {
                // The entity may already have been removed by MythicMobs.
            }
        }
    }

    private void removeEntity(State state) {
        if (state.activeMob != null) {
            removeActiveMob(state.activeMob);
            return;
        }
        if (state.entityUuid != null) {
            Entity entity = plugin.getServer().getEntity(state.entityUuid);
            if (entity != null && entity.isValid()) entity.remove();
        }
    }

    private void remove(Key key, boolean removeEntity) {
        State state = states.remove(key);
        if (state == null) return;
        if (state.respawnTask != null) state.respawnTask.cancel();
        if (removeEntity) removeEntity(state);
    }

    private static final class State {
        private UUID entityUuid;
        private ActiveMob activeMob;
        private BukkitTask respawnTask;
    }

    private record Key(UUID playerId, String skillId) {
    }
}
