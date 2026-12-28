package cn.kr.skill.service;

import cn.kr.skill.KrSkillPlugin;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.lang.reflect.Method;

public final class ActionBarService {
    // Optional PlaceholderAPI / AttributePlus expansions may not be installed on an HTML-only server.
    private static final java.util.regex.Pattern UNRESOLVED = java.util.regex.Pattern.compile("%[a-zA-Z0-9]+_[^%\\s]+%");
    private final KrSkillPlugin plugin;
    private BukkitTask task;

    public ActionBarService(KrSkillPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        if (!plugin.getConfig().getBoolean("actionbar.enabled", true)) {
            return;
        }
        long interval = Math.max(1L, plugin.getConfig().getLong("actionbar.interval-ticks", 20L));
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::sendAll, interval, interval);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    private void sendAll() {
        String raw = plugin.getConfig().getString("actionbar.text", "");
        if (raw == null || raw.isBlank()) {
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            String text = plugin.color(resolvePlaceholders(player, raw));
            if (UNRESOLVED.matcher(text).find()) continue;
            player.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(text));
        }
    }

    private String resolvePlaceholders(Player player, String text) {
        if (plugin.getServer().getPluginManager().getPlugin("PlaceholderAPI") == null) {
            return text;
        }
        try {
            // Remove the old KrSkill shadow value so AttributePlus can resolve mlnow
            // from the live attribute source again.
            if (text.contains("%ap_mlnow") || text.contains("%attributeplus_mlnow")) {
                AttributePlusVariableService.remove(player, "mlnow");
            }
            Class<?> api = Class.forName("me.clip.placeholderapi.PlaceholderAPI");
            Method method = api.getMethod("setPlaceholders", Player.class, String.class);
            String normalized = normalizePlaceholders(text);
            String variablesResolved = AttributePlusVariableService.resolveVariables(player, normalized);
            return String.valueOf(method.invoke(null, player, variablesResolved));
        } catch (ReflectiveOperationException ex) {
            plugin.getLogger().warning("Failed to resolve actionbar placeholders: " + ex.getMessage());
            return text;
        }
    }

    private String normalizePlaceholders(String text) {
        return text.replace("%attributeplus_", "%ap_");
    }
}
