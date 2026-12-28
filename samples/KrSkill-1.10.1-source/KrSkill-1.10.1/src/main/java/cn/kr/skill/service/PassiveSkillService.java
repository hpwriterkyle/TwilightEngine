package cn.kr.skill.service;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.model.PassiveTrigger;
import cn.kr.skill.model.SkillDefinition;
import cn.kr.skill.model.SkillMode;
import cn.kr.skill.model.SkillSource;
import cn.kr.skill.model.PotionEffectDefinition;
import io.lumine.mythic.bukkit.MythicBukkit;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.serverct.ersha.api.AttributeAPI;
import org.serverct.ersha.attribute.data.AttributeData;
import org.serverct.ersha.attribute.persistent.AttributePersistentData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.LinkedHashMap;

public final class PassiveSkillService implements Listener {
    private final KrSkillPlugin plugin;
    private final java.util.function.LongSupplier clock;
    private final Map<UUID, Map<String, Long>> lastTrigger = new HashMap<>();
    private final Map<UUID, String> activeAttributeSignatures = new HashMap<>();
    private final Map<UUID, Map<PotionEffectType, PotionEffectSnapshot>> activePotionEffects = new HashMap<>();
    private final Set<UUID> legacySourcesCleaned = new HashSet<>();
    private BukkitTask task;

    public PassiveSkillService(KrSkillPlugin plugin) {
        this(plugin, System::currentTimeMillis);
    }

    PassiveSkillService(KrSkillPlugin plugin, java.util.function.LongSupplier clock) {
        this.plugin = plugin; this.clock = clock;
    }

    public void start() {
        stop();
        legacySourcesCleaned.clear();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (cn.kr.skill.KrRogueGuard.blocked(player)) { isolate(player); continue; }
            removeAttributeSource(player);
            removePotionEffects(player);
        }
        activeAttributeSignatures.clear();
        activePotionEffects.clear();
        legacySourcesCleaned.clear();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player)) {
            return;
        }
        if (plugin.weapons() != null && plugin.weapons().isCasting(player)) return;
        fire(player, PassiveTrigger.ATTACK, false);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        fire(player, PassiveTrigger.DAMAGE, false);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        removePotionEffects(event.getPlayer());
        lastTrigger.remove(uuid);
        activeAttributeSignatures.remove(uuid);
        legacySourcesCleaned.remove(uuid);
    }

    public void isolate(Player player) {
        cleanupLegacyPersistentSources(player);
        removeAttributeSource(player); removePotionEffects(player);activePotionEffects.remove(player.getUniqueId());lastTrigger.remove(player.getUniqueId());
        activeAttributeSignatures.remove(player.getUniqueId());
        plugin.summons().reconcile(player, java.util.Set.of());
    }

    private void tick() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (cn.kr.skill.KrRogueGuard.blocked(player)) { isolate(player); continue; }
            cleanupLegacyPersistentSources(player);
            if (plugin.jobs() != null) plugin.jobs().tickPassive(player);
            List<PassiveEntry> entries = passiveEntries(player);
            List<String> attributeLines = new ArrayList<>();
            if (plugin.jobs() != null) attributeLines.addAll(plugin.jobs().attributes(player));
            Set<String> activeSummons = new HashSet<>();
            for (PassiveEntry entry : entries) {
                SkillDefinition skill = plugin.skills().get(entry.skillId()).orElse(null);
                if (skill == null || skill.mode() != SkillMode.PASSIVE) {
                    continue;
                }
                if (!skill.summonMob().isBlank()) {
                    activeSummons.add(skill.id().toLowerCase(java.util.Locale.ROOT));
                    plugin.summons().ensure(player, skill);
                    continue;
                }
                if (isAttributeSkill(skill)) {
                    attributeLines.addAll(skill.attributeLines());
                    continue;
                }
                if (skill.passiveTrigger() == PassiveTrigger.TIMER) {
                    fire(player, PassiveTrigger.TIMER, true, entry, skill);
                }
            }
            syncAttributes(player, attributeLines);
            syncPotionEffects(player, entries);
            plugin.summons().reconcile(player, activeSummons);
        }
    }

    public void onWeaponAttack(Player player) { fire(player, PassiveTrigger.WEAPONS, false); }

    private void fire(Player player, PassiveTrigger trigger, boolean timerMode) {
        for (PassiveEntry entry : passiveEntries(player)) {
            SkillDefinition skill = plugin.skills().get(entry.skillId()).orElse(null);
            if (skill == null || skill.mode() != SkillMode.PASSIVE || skill.passiveTrigger() != trigger) {
                continue;
            }
            fire(player, trigger, timerMode, entry, skill);
        }
    }

    private void fire(Player player, PassiveTrigger trigger, boolean timerMode, PassiveEntry entry, SkillDefinition skill) {
        if (cn.kr.skill.KrRogueGuard.blocked(player)) return;
        if (!chance(skill.passiveChance())) {
            return;
        }
        String key = triggerKey(player, entry, trigger);
        long now = clock.getAsLong();
        long interval = Math.max(0L, Math.round(skill.passiveIntervalSeconds() * 1000.0D));
        long last = lastTrigger.computeIfAbsent(player.getUniqueId(), ignored -> new HashMap<>()).getOrDefault(key, 0L);
        if (interval > 0 && now - last < interval) {
            return;
        }
        lastTrigger.get(player.getUniqueId()).put(key, now);
        if (isAttributeSkill(skill)) {
            return;
        }
        if (!skill.mythicSkill().isBlank()) {
            Map<Integer, Double> damageValues = passiveDamage(player, skill);
            java.util.function.Consumer<io.lumine.mythic.api.skills.SkillMetadata> injector = damageValues.isEmpty() ? null
                    : metadata -> damageValues.forEach((index, value) -> metadata.getVariables().putDouble("temp_" + index, value));
            if (plugin.mechanisms() == null) {
                if (injector == null) MythicBukkit.inst().getAPIHelper().castSkill(player, skill.mythicSkill(), player.getLocation(), 1.0F);
                else MythicBukkit.inst().getAPIHelper().castSkill(player, skill.mythicSkill(), player.getLocation(), 1.0F, injector);
            } else plugin.mechanisms().cast(player, skill.id(), skill.mythicSkill(), "PASSIVE", skill.equipmentId(), skill.skillTypes(), injector);
        }
    }

    private Map<Integer, Double> passiveDamage(Player player, SkillDefinition skill) {
        if (skill.damageFormulas().isEmpty()) return Map.of();
        int level = new InscriptionService(plugin).level(player, skill);
        Map<Integer, Double> values = new LinkedHashMap<>();
        try {
            for (int index = 0; index < skill.damageFormulas().size(); index++) {
                var formula = skill.damageFormulas().get(index);
                if (formula != null) values.put(index, formula.evaluate(level, token -> plugin.jobs() == null ? null : plugin.jobs().progression().placeholder(player, token)));
            }
            return values;
        } catch (RuntimeException error) {
            plugin.getLogger().warning("Invalid passive formula " + skill.id() + ": " + error.getMessage());
            return Map.of();
        }
    }

    /**
     * Mirrors SkillSystem's attribute hook: all installed skill lines are kept
     * in one non-expiring API source and recalculated only when the content
     * changes. Re-adding a persistent source every tick makes AttributePlus'
     * own update queue race with the plugin and causes health to oscillate.
     */
    private void syncAttributes(Player player, List<String> attributeLines) {
        if (!plugin.getServer().getPluginManager().isPluginEnabled("AttributePlus")) {
            activeAttributeSignatures.remove(player.getUniqueId());
            return;
        }
        String signature = String.join("\u0000", attributeLines);
        String previous = activeAttributeSignatures.get(player.getUniqueId());
        if (java.util.Objects.equals(previous, signature)) {
            return;
        }

        AttributeData data = AttributeAPI.getAttrData(player);
        String sourceKey = attributeSourceKey(player);
        AttributeAPI.takeSourceAttribute(data, sourceKey);
        if (!attributeLines.isEmpty()) {
            AttributeAPI.addSourceAttribute(data, sourceKey, attributeLines);
            activeAttributeSignatures.put(player.getUniqueId(), signature);
        } else {
            activeAttributeSignatures.remove(player.getUniqueId());
        }
        AttributeAPI.updateAttribute(player);
    }

    private void removeAttributeSource(Player player) {
        try {
            AttributeData data = AttributeAPI.getAttrData(player);
            AttributeAPI.takeSourceAttribute(data, attributeSourceKey(player));
            AttributeAPI.updateAttribute(player);
        } catch (Throwable ignored) {
            // AttributePlus is a soft dependency.
        }
    }

    private void syncPotionEffects(Player player, List<PassiveEntry> entries) {
        Map<PotionEffectType, PotionEffectSnapshot> desired = new HashMap<>();
        for (PassiveEntry entry : entries) {
            SkillDefinition skill = plugin.skills().get(entry.skillId()).orElse(null);
            if (skill == null || skill.mode() != SkillMode.PASSIVE) {
                continue;
            }
            for (PotionEffectDefinition effect : skill.potionEffects()) {
                // When multiple installed skills provide the same effect, the
                // strongest amplifier wins and ties use the longest duration.
                PotionEffectSnapshot candidate = new PotionEffectSnapshot(
                        effect.amplifier(), effect.durationTicks(), effect.ambient(), effect.particles(), effect.icon());
                desired.merge(effect.type(), candidate, PotionEffectSnapshot::stronger);
            }
        }

        Map<PotionEffectType, PotionEffectSnapshot> previous = activePotionEffects
                .computeIfAbsent(player.getUniqueId(), ignored -> new HashMap<>());
        for (Map.Entry<PotionEffectType, PotionEffectSnapshot> entry : desired.entrySet()) {
            PotionEffectType type = entry.getKey();
            PotionEffectSnapshot snapshot = entry.getValue();
            PotionEffect current = player.getPotionEffect(type);
            PotionEffectSnapshot old = previous.get(type);
            if (old != null && !old.equals(snapshot) && ownedEffect(current, old)) {
                player.removePotionEffect(type);
                current = null;
            }
            if (current == null || current.getAmplifier() < snapshot.amplifier()) {
                player.addPotionEffect(new PotionEffect(type, snapshot.durationTicks(), snapshot.amplifier(),
                        snapshot.ambient(), snapshot.particles(), snapshot.icon()), true);
            } else if (matches(current, snapshot)
                    && current.getDuration() <= Math.max(20, snapshot.durationTicks() / 2)) {
                player.addPotionEffect(new PotionEffect(type, snapshot.durationTicks(), snapshot.amplifier(),
                        snapshot.ambient(), snapshot.particles(), snapshot.icon()), true);
            }
        }
        for (Map.Entry<PotionEffectType, PotionEffectSnapshot> entry : new HashMap<>(previous).entrySet()) {
            if (desired.containsKey(entry.getKey())) {
                continue;
            }
            PotionEffect current = player.getPotionEffect(entry.getKey());
            if (ownedEffect(current, entry.getValue())) {
                player.removePotionEffect(entry.getKey());
            }
        }
        previous.clear();
        previous.putAll(desired);
    }

    private boolean matches(PotionEffect effect, PotionEffectSnapshot snapshot) {
        return effect != null
                && effect.getAmplifier() == snapshot.amplifier()
                && effect.isAmbient() == snapshot.ambient()
                && effect.hasParticles() == snapshot.particles()
                && effect.hasIcon() == snapshot.icon();
    }

    private boolean ownedEffect(PotionEffect effect, PotionEffectSnapshot snapshot) {
        return matches(effect, snapshot)
                && effect.getDuration() > 0
                && effect.getDuration() <= snapshot.durationTicks();
    }

    private void removePotionEffects(Player player) {
        Map<PotionEffectType, PotionEffectSnapshot> owned = activePotionEffects.get(player.getUniqueId());
        if (owned == null || owned.isEmpty()) {
            return;
        }
        for (Map.Entry<PotionEffectType, PotionEffectSnapshot> entry : owned.entrySet()) {
            PotionEffect current = player.getPotionEffect(entry.getKey());
            if (ownedEffect(current, entry.getValue())) {
                player.removePotionEffect(entry.getKey());
            }
        }
    }

    /** Removes sources written by versions that used expiring persistent data. */
    private void cleanupLegacyPersistentSources(Player player) {
        if (!plugin.getServer().getPluginManager().isPluginEnabled("AttributePlus")) return;
        UUID uuid = player.getUniqueId();
        if (legacySourcesCleaned.contains(uuid)) {
            return;
        }
        try {
            AttributeData data = AttributeAPI.getAttrData(player);
            AttributePersistentData persistent = data.getPersistent();
            if (persistent == null) {
                return;
            }
            persistent.fromDatabase(player);
            List<String> staleKeys = new ArrayList<>();
            String prefix = uuid + ":";
            for (String key : persistent.getPersistent().keySet()) {
                if (key != null && key.startsWith(prefix)
                        && (key.regionMatches(true, prefix.length(), "EQUIPMENT:", 0, "EQUIPMENT:".length())
                        || key.regionMatches(true, prefix.length(), "LEARNED:", 0, "LEARNED:".length()))) {
                    staleKeys.add(key);
                }
            }
            if (!staleKeys.isEmpty()) {
                for (String key : staleKeys) {
                    AttributeAPI.takePersistentSourceAttribute(data, key);
                }
                AttributeAPI.updateAttribute(player);
            }
            legacySourcesCleaned.add(uuid);
        } catch (Throwable ignored) {
            // AttributePlus is a soft dependency and may not be initialized yet.
        }
    }

    private String attributeSourceKey(Player player) {
        return "KrSkill:passive:" + player.getUniqueId();
    }

    public java.util.Set<String> installedMechanismSkills(Player player) {
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (PassiveEntry entry : passiveEntries(player)) ids.add(entry.skillId().toLowerCase(java.util.Locale.ROOT));
        return ids;
    }

    private List<PassiveEntry> passiveEntries(Player player) {
        List<PassiveEntry> entries = new ArrayList<>();
        Set<String> installed = new HashSet<>();
        var playerData = plugin.data().get(player.getUniqueId());
        var inscriptionService = new InscriptionService(plugin);
        for (SkillMatch match : EquipmentSkillScanner.scanMatches(plugin, player)) {
            SkillDefinition skill = plugin.skills().get(match.skillId()).orElse(null);
            if (skill != null && skill.mode() == SkillMode.PASSIVE
                    && playerData.isPassiveEquipped(skill.id()) && inscriptionService.effective(player, skill)
                    && installed.add(skill.id().toLowerCase(java.util.Locale.ROOT))) {
                entries.add(new PassiveEntry(SkillSource.EQUIPMENT, match.skillId(), match.origin()));
            }
        }
        for (String skillId : playerData.learnedSkills()) {
            SkillDefinition skill = plugin.skills().get(skillId).orElse(null);
            if (skill != null && skill.mode() == SkillMode.PASSIVE
                    && playerData.isPassiveEquipped(skill.id()) && inscriptionService.effective(player, skill)
                    && installed.add(skill.id().toLowerCase(java.util.Locale.ROOT))) {
                entries.add(new PassiveEntry(SkillSource.LEARNED, skillId, "learned"));
            }
        }
        if (plugin.jobs() != null) for (String id : plugin.jobs().soulSkills(player)) {
            SkillDefinition skill = plugin.skills().get(id).orElse(null);
            if (playerData.isPassiveEquipped(id) && skill != null && inscriptionService.effective(player, skill)
                    && installed.add(id.toLowerCase(java.util.Locale.ROOT)))
                entries.add(new PassiveEntry(SkillSource.LEARNED, id, "job"));
        }
        return entries;
    }

    private boolean chance(double chance) {
        if (chance <= 0.0D) {
            return false;
        }
        double threshold = chance > 1.0D ? chance / 100.0D : chance;
        return ThreadLocalRandom.current().nextDouble() < threshold;
    }

    private String triggerKey(Player player, PassiveEntry entry, PassiveTrigger trigger) {
        if (trigger == PassiveTrigger.WEAPONS) return player.getUniqueId() + ":WEAPONS:" + entry.skillId().toLowerCase(java.util.Locale.ROOT);
        return player.getUniqueId() + ":" + entry.source().name() + ":" + entry.skillId() + ":" + entry.origin() + ":" + trigger.name();
    }

    private boolean isAttributeSkill(SkillDefinition skill) {
        return skill.passiveTrigger() == PassiveTrigger.ATTRIBUTE
                || (skill.passiveTrigger() == null && !skill.attributeLines().isEmpty());
    }

    private record PassiveEntry(SkillSource source, String skillId, String origin) {
    }

    private record PotionEffectSnapshot(int amplifier, int durationTicks,
                                        boolean ambient, boolean particles, boolean icon) {
        private static PotionEffectSnapshot stronger(PotionEffectSnapshot left, PotionEffectSnapshot right) {
            if (right.amplifier() != left.amplifier()) {
                return right.amplifier() > left.amplifier() ? right : left;
            }
            return right.durationTicks() > left.durationTicks() ? right : left;
        }
    }
}
