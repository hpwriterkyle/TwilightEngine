package cn.kr.skill.service;

import com.google.gson.Gson;
import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.job.JobDefinition;
import cn.kr.skill.model.SkillDefinition;
import cn.kr.skill.model.SkillSource;
import cn.kr.skill.model.SkillTrigger;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import java.util.*;

/** Sends the small, live skill-bar snapshot consumed by the optional Fabric client. */
public final class SkillHudService {
    private static final Gson JSON = new Gson();
    private final KrSkillPlugin plugin;
    private BukkitTask task;
    public SkillHudService(KrSkillPlugin plugin) { this.plugin = plugin; }
    public void start() {
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::sendAll, 2L, 2L);
    }
    public void stop() {
        if (task != null) task.cancel();
    }
    private void sendAll() { for (Player player : plugin.getServer().getOnlinePlayers()) send(player); }
    private void send(Player player) {
        if (!plugin.views().ready(player)) return;
        var data = plugin.data().get(player.getUniqueId());
        List<Map<String,Object>> slots = new ArrayList<>();
        for (SkillTrigger trigger : SkillTrigger.loadoutSlots()) {
            Map<String,Object> slot = new LinkedHashMap<>(); slot.put("trigger", trigger.name());
            if (addJob(slot, player, trigger, data) || addSource(slot, player, trigger, data)) slots.add(slot);
            else { slot.put("empty", true); slots.add(slot); }
        }
        Map<String,Object> state = new LinkedHashMap<>(); state.put("slots", slots);
        state.put("mana", plugin.caster() == null ? 0D : plugin.caster().mana(player));
        plugin.views().publish(player, "skills", JSON.toJsonTree(state).getAsJsonObject());
    }
    private boolean addJob(Map<String,Object> slot, Player player, SkillTrigger trigger, cn.kr.skill.data.PlayerSkillData data) {
        var jobs = plugin.jobs(); if (jobs == null) return false;
        var job = jobs.current(player); if (job == null) return false;
        if (plugin.gems() != null) {
            var item = plugin.gems().bound(player, trigger); var def = plugin.gems().definition(item);
            if (def != null && def.job().equals(data.jobId())) { var skill = def.ability(); var view = plugin.gems().view(item); fill(slot, skill.id(), String.valueOf(view.get("name")), item.getType().name(), ((Number)view.get("customModelData")).intValue(), skill.manaCost(), jobs.cooldownRemaining(player, job, skill, plugin.gems().ultimate(item))); return true; }
        }
        boolean ultimate = jobs.isRageKey(player, trigger);
        String id = data.jobBinding(trigger).orElse(null);
        if (!jobs.multiMode()) {
            boolean active = trigger.name().equalsIgnoreCase(plugin.getConfig().getString("jobs.active-trigger", "R"));
            boolean configuredUltimate = jobs.isRageKey(player, trigger) && job.ultimate() != null;
            if (!active && !configuredUltimate) return false;
            ultimate = configuredUltimate;
            id = ultimate ? (job.ultimate() == null ? null : job.ultimate().id()) : data.jobActive();
            if (id == null || id.isBlank()) id = ultimate ? null : job.active().getFirst().id();
        }
        String skillId = id;
        JobDefinition.Ability skill = skillId == null ? null : ultimate ? job.ultimate() : job.active().stream().filter(a -> a.id().equalsIgnoreCase(skillId)).findFirst().orElse(null);
        if (skill == null || !jobs.defaultAvailable(player, job.id(), skill.id(), ultimate)) return false;
        fill(slot, skill.id(), skill.name(), (skill.material() == null ? org.bukkit.Material.IRON_SWORD : skill.material()).name(), skill.customModelData(), skill.manaCost(), jobs.cooldownRemaining(player, job, skill, ultimate));
        return true;
    }
    private boolean addSource(Map<String,Object> slot, Player player, SkillTrigger trigger, cn.kr.skill.data.PlayerSkillData data) {
        for (SkillSource source : SkillSource.values()) {
            String id = data.binding(source, trigger).orElse(null); if (id == null) continue;
            SkillDefinition skill = plugin.skills().get(id).orElse(null); if (skill == null) continue;
            fill(slot, skill.id(), skill.display(), (skill.material() == null ? org.bukkit.Material.BOOK : skill.material()).name(), skill.customModelData(), skill.manaCost(), plugin.caster().cooldownRemaining(player, source, skill.id()));
            return true;
        }
        return false;
    }
    private void fill(Map<String,Object> slot, String id, String name, String material, int model, int mana, long cooldown) {
        slot.put("id", id); slot.put("name", plugin.color(name)); slot.put("material", material.toLowerCase(Locale.ROOT));
        slot.put("customModelData", model); slot.put("manaCost", mana); slot.put("cooldownMs", cooldown);
    }
}
