package cn.kr.skill.service;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.model.SkillDefinition;
import cn.kr.skill.model.SkillSource;
import cn.kr.skill.model.SkillTrigger;
import io.lumine.mythic.bukkit.MythicBukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.Optional;

public final class SkillCastService {
    private static final long COOLDOWN_NOTICE_INTERVAL_MS = 5000L;
    private static final Pattern NUMBER_PATTERN = Pattern.compile("-?\\d+(?:\\.\\d+)?");

    private final KrSkillPlugin plugin;
    private final Map<UUID, Map<String, Long>> cooldowns = new HashMap<>();
    private final Map<UUID, Map<String, Long>> cooldownNotices = new HashMap<>();
    private final Map<UUID, Long> castingUntil = new HashMap<>();
    private final Set<String> executingCasts = new HashSet<>();

    public SkillCastService(KrSkillPlugin plugin) {
        this.plugin = plugin;
    }

    private final Map<UUID,Long> generations=new HashMap<>();
    public void changeScope(UUID uuid){if(plugin.mechanisms()!=null)plugin.mechanisms().clearPlayer(uuid);if(plugin.jobs()!=null)plugin.jobs().cancelCast(uuid);generations.merge(uuid,1L,Long::sum);cooldownNotices.remove(uuid);castingUntil.remove(uuid);}

    public void invalidatePending(){for(UUID id:new java.util.ArrayList<>(generations.keySet()))changeScope(id);for(UUID id:new java.util.ArrayList<>(castingUntil.keySet()))changeScope(id);}

    public boolean trigger(Player player, SkillTrigger trigger) {
        if (trigger == null || cn.kr.skill.KrRogueGuard.blocked(player)) return false;
        if (trigger == SkillTrigger.LEFT || trigger == SkillTrigger.RIGHT) {
            if (plugin.jobs() != null && plugin.jobs().isCasting(player)) return true;
            return plugin.weapons() != null && plugin.weapons().trigger(player, trigger);
        }
        if (!trigger.isBindable()) return false;
        if (plugin.jobs() != null && plugin.jobs().isCasting(player)) return true;
        var data = plugin.data().get(player.getUniqueId());
        // Explicit assignments reserve the slot even when a skill is cooling down or its equipment was removed.
        if (plugin.jobs() != null && plugin.jobs().trigger(player, trigger)) return true;
        for (SkillSource source : SkillSource.values()) {
            if (data.binding(source, trigger).isPresent()) { trySource(player, source, trigger); return true; }
        }
        // Weapon/ definitions remain the existing basic-attack system, used only by unassigned mouse slots.
        return plugin.weapons() != null && plugin.weapons().trigger(player, trigger);
    }

    public boolean trySource(Player player, SkillSource source, SkillTrigger trigger) {
        return plugin.data().get(player.getUniqueId()).binding(source, trigger)
                .map(skillId -> {
                    if (source == SkillSource.EQUIPMENT && !owns(player, source, skillId)) {
                        return false;
                    }
                    return cast(player, source, skillId);
                })
                .orElse(false);
    }

    public boolean cast(Player player, SkillSource source, String skillId) {
        return castInternal(player, source, skillId, true, true);
    }

    public boolean castPassive(Player player, SkillSource source, String skillId) {
        return castInternal(player, source, skillId, false, false);
    }

    private boolean castInternal(Player player, SkillSource source, String skillId, boolean consumeResources, boolean useCastTime) {
        if (cn.kr.skill.KrRogueGuard.blocked(player)) return false;
        if (useCastTime && plugin.jobs() != null && plugin.jobs().isCasting(player)) return false;
        SkillDefinition skill = plugin.skills().get(skillId).orElse(null);
        if (skill == null) {
            player.sendMessage(plugin.prefixed("unknown-skill").replace("%skill%", skillId));
            return false;
        }
        if (!owns(player, source, skill.id())) {
            if (showCastMessages(player)) {
                player.sendMessage(plugin.prefixed("not-owned"));
            }
            return false;
        }
        if (!hasRequiredMainHandLore(player, skill)) {
            return false;
        }
        long now = System.currentTimeMillis();
        long lockedUntil = castingUntil.getOrDefault(player.getUniqueId(), 0L);
        if (lockedUntil > now) {
            if (showCastMessages(player)) {
                player.sendMessage(plugin.prefixed("casting"));
            }
            return false;
        }
        String cooldownKey = source.name() + ":" + skill.id().toLowerCase(Locale.ROOT);
        String executionKey = player.getUniqueId() + ":" + cooldownKey;
        if (executingCasts.contains(executionKey)) {
            return false;
        }
        long cooldownUntil = plugin.data().hasRun(player.getUniqueId()) ? plugin.data().runCooldown(player.getUniqueId(),cooldownKey) : cooldowns.computeIfAbsent(player.getUniqueId(), ignored -> new HashMap<>()).getOrDefault(cooldownKey, 0L);
        if (cooldownUntil > now) {
            if (showCooldownMessages(player) && shouldSendCooldownNotice(player.getUniqueId(), cooldownKey, now)) {
                double remaining = Math.max(0.1D, (cooldownUntil - now) / 1000.0D);
                player.sendMessage(plugin.prefixed("cooldown").replace("%time%", String.format(Locale.ROOT, "%.1f", remaining)));
            }
            return false;
        }
        double availableMana = consumeResources ? resourceValue(player, "mana-source") : 0.0D;
        if (consumeResources && skill.manaCost() > 0 && availableMana < skill.manaCost()) {
            if (showCastMessages(player)) {
                player.sendMessage(plugin.prefixed("no-mana").replace("%cost%", String.valueOf(skill.manaCost())));
            }
            return false;
        }
        // Reserve the cooldown before MythicMobs runs. Its damage events can synchronously re-enter this listener.
        // The AttributePlus value is a percentage: 10 means 10% cooldown reduction.
        // There is intentionally no upper clamp here; the server-side AttributePlus
        // script is responsible for any cap the server owner wants to enforce.
        double cooldownSeconds = adjustedCooldownSeconds(player, skill);
        long cooldownMillis = Math.max(0L, Math.round(cooldownSeconds * 1000.0D));
        if(plugin.data().hasRun(player.getUniqueId()))plugin.data().runCooldown(player.getUniqueId(),cooldownKey,now+cooldownMillis);
        else cooldowns.computeIfAbsent(player.getUniqueId(), ignored -> new HashMap<>()).put(cooldownKey, now + cooldownMillis);
        long generation=generations.getOrDefault(player.getUniqueId(),0L);
        Runnable execute = () -> {
            if(generation!=generations.getOrDefault(player.getUniqueId(),0L))return;
            if (cn.kr.skill.KrRogueGuard.blocked(player)) return;
            if (!executingCasts.add(executionKey)) {
                return;
            }
            try {
                if (consumeResources) {
                    consumeResource(player, "mana-source", skill.manaCost(), availableMana);
                }
                boolean success = plugin.mechanisms() == null
                        ? MythicBukkit.inst().getAPIHelper().castSkill(player, skill.mythicSkill(), player.getLocation(), 1.0F)
                        : plugin.mechanisms().cast(player, skill.id(), skill.mythicSkill(), source.name(), skill.equipmentId(), skill.skillTypes(), null);
                if (success) {
                    if (showCastMessages(player)) {
                        player.sendMessage(plugin.prefixed("cast-success").replace("%skill%", plugin.color(skill.display())));
                    }
                } else {
                    if (showCastMessages(player)) {
                        player.sendMessage(plugin.prefixed("cast-failed"));
                    }
                }
            } finally {
                executingCasts.remove(executionKey);
            }
        };

        if (useCastTime && skill.castTimeSeconds() > 0) {
            long castMillis = Math.round(skill.castTimeSeconds() * 1000.0D);
            castingUntil.put(player.getUniqueId(), now + castMillis);
            if (showCastMessages(player)) {
                player.sendMessage(plugin.prefixed("cast-start").replace("%skill%", plugin.color(skill.display())));
            }
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                if(generation!=generations.getOrDefault(player.getUniqueId(),0L))return;
                castingUntil.remove(player.getUniqueId());
                if (player.isOnline()) {
                    execute.run();
                }
            }, Math.max(1L, Math.round(skill.castTimeSeconds() * 20.0D)));
        } else {
            execute.run();
        }
        return true;
    }

    public long cooldownRemaining(Player player, SkillSource source, String skillId) {
        String key = source.name() + ":" + skillId.toLowerCase(Locale.ROOT);
        long until = plugin.data().hasRun(player.getUniqueId()) ? plugin.data().runCooldown(player.getUniqueId(), key)
                : cooldowns.getOrDefault(player.getUniqueId(), Map.of()).getOrDefault(key, 0L);
        return Math.max(0L, until - System.currentTimeMillis());
    }

    public double mana(Player player) { return resourceValue(player, "mana-source"); }

    public void resetCooldowns(UUID id) { cooldowns.remove(id); cooldownNotices.remove(id); }
    public boolean isCasting(Player player) { return castingUntil.containsKey(player.getUniqueId()); }
    public boolean hasMana(Player player, int cost) {
        if (cost <= 0) return true;
        double value = resourceValue(player, "mana-source");
        return Double.isFinite(value) && value >= cost;
    }
    public boolean tryConsumeMana(Player player, int cost) {
        if (cost <= 0) return true;
        double value = resourceValue(player, "mana-source");
        if (!Double.isFinite(value) || value < cost) return false;
        switch (resourceMode("mana-source")) {
            case "EXP_LEVEL" -> { player.setLevel(player.getLevel() - cost); return true; }
            case "FOOD_LEVEL" -> { player.setFoodLevel(player.getFoodLevel() - cost); return true; }
            case "AUTO", "PAPI", "PLACEHOLDER", "PLACEHOLDERAPI" -> { return consumePlaceholderResource(player, "mana-source", cost, value); }
            default -> { return false; }
        }
    }
    public void refundMana(Player player, int amount) {
        switch (resourceMode("mana-source")) {
            case "EXP_LEVEL" -> player.setLevel(player.getLevel() + amount);
            case "FOOD_LEVEL" -> player.setFoodLevel(Math.min(20, player.getFoodLevel() + amount));
            case "AUTO", "PAPI", "PLACEHOLDER", "PLACEHOLDERAPI" -> consumePlaceholderResource(player, "mana-source", -amount, resourceValue(player, "mana-source"));
            default -> { }
        }
    }
    public boolean owns(Player player, SkillSource source, String skillId) {
        if (source == SkillSource.LEARNED) {
            return plugin.data().get(player.getUniqueId()).learnedSkills().stream().anyMatch(skill -> skill.equalsIgnoreCase(skillId));
        }
        Set<String> equipmentSkills = EquipmentSkillScanner.scan(plugin, player);
        return equipmentSkills.stream().anyMatch(skill -> skill.equalsIgnoreCase(skillId));
    }

    private void consumeResource(Player player, String configPath, int cost, double currentValue) {
        if (cost <= 0) {
            return;
        }
        switch (resourceMode(configPath)) {
            case "EXP_LEVEL" -> player.setLevel(Math.max(0, player.getLevel() - cost));
            case "FOOD_LEVEL" -> player.setFoodLevel(Math.max(0, player.getFoodLevel() - cost));
            case "AUTO", "PAPI", "PLACEHOLDER", "PLACEHOLDERAPI" -> consumePlaceholderResource(player, configPath, cost, currentValue);
            default -> {
            }
        }
    }

    private boolean consumePlaceholderResource(Player player, String configPath, int cost, double current) {
        double next = Math.max(0.0D, current - cost);
        if (!Double.isFinite(current) || current < cost) {
            return false;
        }
        String sourceName = plugin.getConfig().getString("resources." + configPath.replace("-source", "-attribute-source"), "");
        String placeholder = plugin.getConfig().getString("resources." + configPath.replace("-source", "-placeholder"), "");
        AttributePlusPlaceholder resourceAttribute = attributePlusPlaceholder(placeholder);
        String attributeName = resourceAttribute == null ? "" : resourceAttribute.variableName();
        if (sourceName != null && !sourceName.isBlank()
                && AttributePlusVariableService.writeAttributeSource(player, sourceName.trim(), attributeName, next)) {
            return true;
        }
        String commandsPath = configPath.replace("-source", "-consume-commands");
        java.util.List<String> commands = plugin.getConfig().getStringList("resources." + commandsPath);
        if (commands.isEmpty()) {
            plugin.getLogger().warning("Unable to update AttributePlus mana source '" + sourceName
                    + "' attribute '" + attributeName + "'. No fallback consume command is configured.");
        }
        boolean success = !commands.isEmpty();
        for (String command : commands) {
            String resolved = command
                    .replace("%player%", player.getName())
                    .replace("%cost%", String.valueOf(cost))
                    .replace("%current%", formatNumber(current))
                    .replace("%next%", formatNumber(next));
            String commandText = plugin.color(resolved).trim();
            if (commandText.startsWith("/")) {
                commandText = commandText.substring(1);
            }
            boolean executed = plugin.getServer().dispatchCommand(plugin.getServer().getConsoleSender(), commandText);
            success &= executed;
            if (!executed) {
                plugin.getLogger().warning("Mana consume command was not handled: " + commandText);
            }
        }
        return success;
    }

    private String resourceMode(String configPath) {
        return plugin.getConfig().getString("resources." + configPath, "NONE").toUpperCase(Locale.ROOT);
    }

    private double adjustedCooldownSeconds(Player player, SkillDefinition skill) {
        double baseCooldown = skill.cooldownSeconds();
        if (baseCooldown <= 0.0D) {
            return baseCooldown;
        }
        String placeholder = plugin.getConfig().getString(
                "cooldown.reduction-placeholder",
                plugin.getConfig().getString("cooldown-placeholder", "%ap_cooldown:max%")
        );
        if (placeholder == null || placeholder.isBlank()) {
            return baseCooldown;
        }
        String resolved = resolvePlaceholder(player, placeholder);
        Matcher matcher = NUMBER_PATTERN.matcher(resolved);
        if (!matcher.find()) {
            return baseCooldown;
        }
        try {
            double reductionPercent = Double.parseDouble(matcher.group());
            return baseCooldown * (1.0D - reductionPercent / 100.0D);
        } catch (NumberFormatException ignored) {
            return baseCooldown;
        }
    }

    private double resourceValue(Player player, String configPath) {
        return switch (resourceMode(configPath)) {
            case "EXP_LEVEL" -> player.getLevel();
            case "FOOD_LEVEL" -> player.getFoodLevel();
            case "AUTO", "PAPI", "PLACEHOLDER", "PLACEHOLDERAPI" -> placeholderValue(player, configPath);
            default -> 0.0D;
        };
    }

    private double placeholderValue(Player player, String configPath) {
        String placeholderPath = configPath.replace("-source", "-placeholder");
        String placeholder = plugin.getConfig().getString("resources." + placeholderPath, "");
        if (placeholder == null || placeholder.isBlank()) {
            return 0.0D;
        }
        AttributePlusPlaceholder attributePlusPlaceholder = attributePlusPlaceholder(placeholder);
        if (attributePlusPlaceholder != null
                && "mlnow".equalsIgnoreCase(attributePlusPlaceholder.variableName())) {
            AttributePlusVariableService.remove(player, "mlnow");
        } else if (attributePlusPlaceholder != null) {
            Optional<Double> value = AttributePlusVariableService.read(
                    player,
                    attributePlusPlaceholder.variableName(),
                    attributePlusPlaceholder.selector()
            );
            if (value.isPresent()) {
                return value.get();
            }
        }
        String resolved = resolvePlaceholder(player, placeholder);
        Matcher matcher = NUMBER_PATTERN.matcher(resolved);
        if (!matcher.find()) {
            return 0.0D;
        }
        try {
            return Double.parseDouble(matcher.group());
        } catch (NumberFormatException ignored) {
            return 0.0D;
        }
    }

    private String resolvePlaceholder(Player player, String placeholder) {
        if (plugin.getServer().getPluginManager().getPlugin("PlaceholderAPI") == null) {
            return placeholder;
        }
        try {
            Class<?> api = Class.forName("me.clip.placeholderapi.PlaceholderAPI");
            Method method = api.getMethod("setPlaceholders", Player.class, String.class);
            Object resolved = method.invoke(null, player, normalizePlaceholder(placeholder));
            return String.valueOf(resolved);
        } catch (ReflectiveOperationException ex) {
            plugin.getLogger().warning("Failed to resolve PlaceholderAPI value " + placeholder + ": " + ex.getMessage());
            return placeholder;
        }
    }

    private String normalizePlaceholder(String placeholder) {
        return placeholder.replace("%attributeplus_", "%ap_");
    }

    private String attributePlusVariableName(String placeholder) {
        AttributePlusPlaceholder parsed = attributePlusPlaceholder(placeholder);
        return parsed == null ? null : parsed.variableName();
    }

    private AttributePlusPlaceholder attributePlusPlaceholder(String placeholder) {
        String normalized = normalizePlaceholder(placeholder).trim();
        if (!normalized.startsWith("%ap_") || !normalized.endsWith("%")) {
            return null;
        }
        String value = normalized.substring(4, normalized.length() - 1);
        String selector = "";
        int separator = value.indexOf(':');
        if (separator >= 0) {
            selector = value.substring(separator + 1);
            value = value.substring(0, separator);
        }
        separator = value.indexOf('_');
        if (separator >= 0 && (value.endsWith("_min") || value.endsWith("_max") || value.endsWith("_random"))) {
            selector = value.substring(separator + 1);
            value = value.substring(0, separator);
        }
        if (value.isBlank()) {
            return null;
        }
        return new AttributePlusPlaceholder(value.toLowerCase(Locale.ROOT), selector.toLowerCase(Locale.ROOT));
    }

    private record AttributePlusPlaceholder(String variableName, String selector) {
    }

    private String formatNumber(double value) {
        if (value == Math.rint(value)) {
            return String.valueOf((long) value);
        }
        return String.format(Locale.ROOT, "%.4f", value).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    private boolean hasRequiredMainHandLore(Player player, SkillDefinition skill) {
        String required = ChatColor.stripColor(plugin.color(skill.mainHandLore())).trim();
        if (required.isEmpty()) {
            return true;
        }
        ItemStack item = player.getInventory().getItemInMainHand();
        if (item.getType().isAir() || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasLore() || meta.getLore() == null) {
            return false;
        }
        return meta.getLore().stream()
                .map(line -> ChatColor.stripColor(plugin.color(line)))
                .anyMatch(line -> line.contains(required));
    }

    private boolean shouldSendCooldownNotice(UUID uuid, String cooldownKey, long now) {
        Map<String, Long> notices = cooldownNotices.computeIfAbsent(uuid, ignored -> new HashMap<>());
        long lastNotice = notices.getOrDefault(cooldownKey, 0L);
        if (now - lastNotice < COOLDOWN_NOTICE_INTERVAL_MS) {
            return false;
        }
        notices.put(cooldownKey, now);
        return true;
    }

    private boolean showCastMessages(Player player) {
        return plugin.data().get(player.getUniqueId()).showCastMessages();
    }

    private boolean showCooldownMessages(Player player) {
        return plugin.data().get(player.getUniqueId()).showCooldownMessages();
    }
}
