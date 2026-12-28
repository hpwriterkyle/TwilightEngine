package cn.kr.skill.listener;

import cn.kr.skill.KrSkillPlugin;
import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class DeathSpectatorListener implements Listener {
    private final KrSkillPlugin plugin;
    private final Map<UUID, BukkitTask> restoreTasks = new HashMap<>();

    public DeathSpectatorListener(KrSkillPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (!enabledWorld(player.getWorld())
                || !plugin.data().get(player.getUniqueId()).deathSpectatorEnabled()) {
            return;
        }
        cancelRestore(player.getUniqueId());
        long durationTicks = Math.max(1L, plugin.getConfig().getLong("death-spectator.duration-seconds", 30L) * 20L);

        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) {
                return;
            }
            player.spigot().respawn();
            player.setGameMode(GameMode.SPECTATOR);
            player.sendMessage(plugin.color(plugin.getConfig().getString(
                    "messages.death-spectator-start",
                    "&e你已进入观察者模式，30 秒后恢复生存。"
            ).replace("%time%", String.valueOf(durationTicks / 20L))));

            BukkitTask task = plugin.getServer().getScheduler().runTaskLater(plugin, () -> restore(player), durationTicks);
            restoreTasks.put(player.getUniqueId(), task);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        cancelRestore(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSpectatorTeleport(PlayerTeleportEvent event) {
        // Temporary death spectators must remain in their death location. This
        // blocks the vanilla spectator target/teleport action without affecting
        // normal players or spectators who entered the mode themselves.
        if (event.getCause() == PlayerTeleportEvent.TeleportCause.SPECTATE
                && restoreTasks.containsKey(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(plugin.prefixed("death-spectator-teleport-blocked"));
        }
    }

    public void cancelAll() {
        for (BukkitTask task : restoreTasks.values()) {
            task.cancel();
        }
        restoreTasks.clear();
    }

    /** Immediately leaves the temporary spectator state created by a death. */
    public boolean forceSurvival(Player player) {
        UUID uuid = player.getUniqueId();
        if (!restoreTasks.containsKey(uuid)) {
            return false;
        }
        cancelRestore(uuid);
        if (player.isOnline()) {
            player.setGameMode(GameMode.SURVIVAL);
        }
        return true;
    }

    private void restore(Player player) {
        restoreTasks.remove(player.getUniqueId());
        if (!player.isOnline()) {
            return;
        }
        player.setGameMode(GameMode.SURVIVAL);
        player.sendMessage(plugin.color(plugin.getConfig().getString(
                "messages.death-spectator-end",
                "&a观察时间结束，已恢复生存模式。"
        )));
    }

    private void cancelRestore(UUID uuid) {
        BukkitTask old = restoreTasks.remove(uuid);
        if (old != null) {
            old.cancel();
        }
    }

    private boolean enabledWorld(World world) {
        if (!plugin.getConfig().getBoolean("death-spectator.enabled", true)) {
            return false;
        }
        List<String> worlds = plugin.getConfig().getStringList("death-spectator.worlds");
        if (worlds.isEmpty()) {
            return true;
        }
        String current = world.getName().toLowerCase(Locale.ROOT);
        return worlds.stream().anyMatch(name -> name.equals("*") || name.toLowerCase(Locale.ROOT).equals(current));
    }
}
