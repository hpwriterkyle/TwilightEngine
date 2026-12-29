package cn.kr.skill.job;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.KrRogueGuard;
import cn.kr.skill.model.SkillTrigger;
import cn.kr.skill.model.SkillSource;
import cn.kr.skill.service.SkillLoadoutService;
import com.google.gson.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import dev.twilight.bukkit.api.TwilightModules;
import org.bukkit.scheduler.BukkitTask;
import java.util.*;

/** Owns job sessions and user actions. Transport, consent and delivery belong to TwilightEngine. */
public final class JobUiService implements Listener {
    private static final Gson JSON = new Gson();
    private final KrSkillPlugin plugin;
    private final java.util.function.LongSupplier clock;
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final Map<UUID, Long> lastRequest = new HashMap<>();
    private final Map<UUID, PressWindow> pressWindows = new HashMap<>();
    private BukkitTask task;
    private static final class PressWindow {
        long last = Long.MIN_VALUE;
        final ArrayDeque<Long> accepted = new ArrayDeque<>();
    }
    private static final class Session {
        final String token = UUID.randomUUID().toString();
        final Object scope; final Object data;
        long revision, request; JsonObject last; String view = "";
        Session(Object scope, Object data) { this.scope = scope; this.data = data; }
    }
    public JobUiService(KrSkillPlugin plugin) { this(plugin, System::currentTimeMillis); }
    JobUiService(KrSkillPlugin plugin, java.util.function.LongSupplier clock) { this.plugin = plugin; this.clock = clock; }
    public TwilightModules.Endpoint register(TwilightModules modules) {
        return modules.registerHtml(plugin, "krskill", 2, Map.of(
                "job", this::handle,
                "press", (player, args) -> {
                    if (args.has("trigger") && args.get("trigger").isJsonPrimitive())
                        SkillTrigger.parse(args.get("trigger").getAsString()).ifPresent(trigger -> press(player, trigger));
                },
                "roll", (player, args) -> {
                    if (plugin.combat() == null || !args.has("direction") || !args.get("direction").isJsonPrimitive()) return;
                    String direction = args.get("direction").getAsString();
                    if (Set.of("forward", "back", "left", "right").contains(direction)) plugin.combat().roll(player, direction);
                }), player -> {}, player -> sessions.remove(player.getUniqueId()),
                Set.of("auto", "cursor", "jobs", "skills", "targets"));
    }
    public void start() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::refresh, 20, 20);
    }
    public void stop() {
        invalidate(); if (task != null) task.cancel();
        lastRequest.clear(); pressWindows.clear();
    }
    public void invalidate() {
        for (UUID id : new ArrayList<>(sessions.keySet())) { Player player = plugin.getServer().getPlayer(id); if (player != null) close(player); }
        sessions.clear();
    }
    @EventHandler public void quit(PlayerQuitEvent event) { UUID id = event.getPlayer().getUniqueId(); sessions.remove(id); lastRequest.remove(id); pressWindows.remove(id); }
    @EventHandler public void death(PlayerDeathEvent event) { close(event.getEntity()); }
    private boolean permitted(Player player) { return player.hasPermission("krskill.use") && !KrRogueGuard.blocked(player) && !player.isDead(); }
    private boolean valid(Player player, Session s) {
        return permitted(player) && Objects.equals(s.scope, plugin.data().scope(player.getUniqueId())) && s.data == plugin.data().get(player.getUniqueId());
    }
    public boolean clientReady(Player player) { return plugin.views() != null && plugin.views().ready(player); }
    public boolean openJobs(Player player) { return open(player, "jobs"); }
    public boolean openAttacks(Player player) { return open(player, "attacks"); }
    public boolean open(Player player) { return open(player, ""); }
    private boolean open(Player player, String view) {
        if (!clientReady(player) || !permitted(player)) return false;
        player.closeInventory();
        Session session = new Session(plugin.data().scope(player.getUniqueId()), plugin.data().get(player.getUniqueId()));
        session.view = view; sessions.put(player.getUniqueId(), session); snapshot(player, session, true, "", true);
        return sessions.get(player.getUniqueId()) == session;
    }
    private void close(Player player) {
        Session s = sessions.remove(player.getUniqueId());
        if (s != null) plugin.views().publish(player, "jobs", JSON.toJsonTree(Map.of("closed", true, "session", s.token)).getAsJsonObject());
    }
    private void refresh() {
        for (UUID id : new ArrayList<>(sessions.keySet())) {
            Player player = plugin.getServer().getPlayer(id); Session s = sessions.get(id);
            if (player == null) { sessions.remove(id); continue; }
            if (!valid(player, s)) { close(player); continue; }
            snapshot(player, s, false, "", false);
        }
    }
    private void handle(Player player, JsonObject request) {
        if (!clientReady(player)) return;
        try {
            String action = request.get("action").getAsString();
            if (action.equals("close")) {
                Session current = sessions.get(player.getUniqueId());
                if (current != null && current.token.equals(request.get("session").getAsString())) sessions.remove(player.getUniqueId());
                return;
            }
            long now = clock.getAsLong();
            if (now - lastRequest.getOrDefault(player.getUniqueId(), 0L) < 80) return;
            lastRequest.put(player.getUniqueId(), now);
            if (action.equals("open")) { if (permitted(player)) plugin.jobs().open(player); return; }
            Session s = sessions.get(player.getUniqueId());
            if (s == null || !s.token.equals(request.get("session").getAsString())) return;
            if (!valid(player, s)) { close(player); return; }
            long sequence = request.get("request").getAsLong();
            if (sequence <= s.request) return;
            s.request = sequence;
            // Refresh before checking the version, to reject stale points/bindings from other entry points.
            snapshot(player, s, false, "", false);
            if (sessions.get(player.getUniqueId()) != s) return;
            if (request.get("revision").getAsLong() != s.revision) { snapshot(player, s, true, "数据已更新，请重试", false); return; }
            String message = "";
            if (action.equals("auto-settings")) {
                plugin.gui().openAutoAttack(player);
                return;
            }
            if (action.equals("attack-equip") || action.equals("attack-unequip")) {
                if (plugin.basicAttacks() == null) { snapshot(player,s,true,"普攻替换尚未启用",false); return; }
                message = action.equals("attack-equip") ? plugin.basicAttacks().equip(player, request.get("attack").getAsString())
                        : plugin.basicAttacks().unequip(player, request.get("type").getAsString());
                snapshot(player,s,true,message,false); return;
            }
            if (action.startsWith("gem-")) {
                message = plugin.gems().operate(player, action, request.has("row") ? request.get("row").getAsString() : "", request.has("inventorySlot") ? request.get("inventorySlot").getAsInt() : -1, request.has("socket") ? request.get("socket").getAsInt() : -1, request.has("gemLevel") ? request.get("gemLevel").getAsInt() : 0, request.has("skill") ? request.get("skill").getAsString() : "", request.has("trigger") ? request.get("trigger").getAsString() : "R");
                snapshot(player, s, true, message, false); return;
            }
            if (action.equals("passives")) { snapshot(player, s, true, "", false); return; }
            if (action.equals("recover-jewelry")) { snapshot(player, s, true, new cn.kr.skill.service.InscriptionService(plugin).recoverJewelry(player), false); return; }
            if (action.equals("inscription-upgrade")) {
                message = new cn.kr.skill.service.InscriptionService(plugin).upgrade(player, request.get("skill").getAsString());
                snapshot(player, s, true, message, false); return;
            }
            if (Set.of("inscription-equip", "inscription-clear", "inscription-unlock").contains(action)) {
                int slot = Integer.parseInt(request.get("trigger").getAsString());
                var inscriptions = new cn.kr.skill.service.InscriptionService(plugin);
                message = switch (action) {
                    case "inscription-equip" -> inscriptions.equip(player, slot, request.get("skill").getAsString());
                    case "inscription-clear" -> inscriptions.unequip(player, slot);
                    default -> inscriptions.unlock(player, slot);
                };
                snapshot(player, s, true, message.isEmpty() ? "刻印已更新" : message, false); return;
            }
            if (action.equals("scrolls")) { close(player); plugin.scrolls().openScrollList(player); return; }
            if (action.equals("unbind")) {
                var trigger = SkillTrigger.parse(request.get("trigger").getAsString()).orElse(null);
                boolean ok = new SkillLoadoutService(plugin).unbind(player, trigger);
                snapshot(player, s, true, ok ? "已清空按键槽" : "无法清空按键槽", false); return;
            }
            String source = request.has("source") ? request.get("source").getAsString() : "JOB";
            if (action.equals("bind") && source.equals("GEM")) {
                message = plugin.gems().operate(player, "gem-bind", request.get("skill").getAsString(), -1, -1, 0, "", request.get("trigger").getAsString());
                snapshot(player, s, true, message, false); return;
            }
            if (action.equals("bind") && !source.equals("JOB")) {
                SkillSource skillSource;
                try { skillSource = SkillSource.valueOf(source); } catch (IllegalArgumentException ex) { return; }
                var trigger = SkillTrigger.parse(request.get("trigger").getAsString()).orElse(null);
                boolean ok = new SkillLoadoutService(plugin).bind(player, skillSource, request.get("skill").getAsString(), trigger);
                snapshot(player, s, true, ok ? "装配已更新" : "技能未学习、武器未装备或按键无效", false); return;
            }
            if (!source.equals("JOB")) return;
            String jobId = request.get("job").getAsString();
            var job = plugin.jobs().get(jobId).orElse(null);
            if (job == null) { snapshot(player, s, true, "职业不存在", false); return; }
            if (action.equals("select")) {
                message = plugin.jobs().select(player, job.id()) ? "已选择职业" : "无法选择该职业";
            } else {
                if (!job.id().equals(plugin.data().get(player.getUniqueId()).jobId())) { snapshot(player, s, true, "请先选择该职业", false); return; }
                boolean ultimate = request.get("ultimate").getAsBoolean();
                String id = request.get("skill").getAsString();
                var skill = ultimate ? job.ultimate() : job.active().stream().filter(a -> a.id().equals(id)).findFirst().orElse(null);
                if (skill == null || !skill.id().equals(id)) { snapshot(player, s, true, "技能不存在", false); return; }
                if (action.equals("upgrade")) {
                    message = plugin.jobs().progression().upgrade(player, job, skill, ultimate);
                    if (message.isEmpty()) message = "技能升级成功";
                } else if (action.equals("bind") || action.equals("unbind")) {
                    SkillTrigger trigger = SkillTrigger.parse(request.get("trigger").getAsString()).orElse(null);
                    boolean ok = plugin.jobs().bind(player, job.id(), trigger, action.equals("unbind") ? "" : id, ultimate);
                    message = ok ? "装配已更新" : "无法装配到该按键";
                } else return;
            }
            snapshot(player, s, true, message, false);
        } catch (RuntimeException ignored) { /* Malformed/untrusted client request: no mutation. */ }
    }

    /** Direct client skill input path. It deliberately bypasses chat commands. */
    public boolean press(Player player, SkillTrigger trigger) {
        if (!permitted(player) || trigger == null || !trigger.isCustom() || plugin.caster() == null) return false;
        long now = clock.getAsLong();
        PressWindow window = pressWindows.computeIfAbsent(player.getUniqueId(), ignored -> new PressWindow());
        if (window.last != Long.MIN_VALUE && now < window.last + 80L) return false;
        while (!window.accepted.isEmpty() && window.accepted.peekFirst() <= now - 1000L) window.accepted.removeFirst();
        if (window.accepted.size() >= 10) return false;
        window.last = now;
        window.accepted.addLast(now);
        plugin.caster().trigger(player, trigger);
        return true;
    }
    private void snapshot(Player player, Session s, boolean force, String message, boolean open) {
        var jobs = plugin.jobs(); jobs.current(player); var progression = jobs.progression(); var data = plugin.data().get(player.getUniqueId());
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("session", s.token); state.put("view", s.view);
        if (plugin.basicAttacks() != null) state.put("basicAttacks", plugin.basicAttacks().state(player));
        state.put("currentJob", data.jobId()); state.put("points", data.skillPoints());
        state.put("maxLevel", progression.maximum()); state.put("multi", jobs.multiMode());
        state.put("rageEnabled", jobs.rageAvailable(player));
        state.put("rageTrigger", jobs.isRageKey(player, jobs.rageTrigger()) ? jobs.rageTrigger().name() : "");
        state.put("activeTrigger", plugin.getConfig().getString("jobs.active-trigger", "R"));
        state.put("ultimateTrigger", plugin.getConfig().getString("jobs.ultimate-trigger", "T"));
        state.put("active", data.jobActive());
        state.put("playerLevel", progression.playerLevel(player).orElse(-1));
        Map<String,Object> bindings = new LinkedHashMap<>();
        var current = jobs.current(player);
        data.jobBindings().forEach((trigger, id) -> {
            if (trigger.isBindable() && jobs.defaultAvailable(player,data.jobId(),id,jobs.isRageKey(player,trigger))) bindings.put(trigger.name(), Map.of("source", "JOB", "id", id, "job", data.jobId(), "ultimate", jobs.isRageKey(player,trigger)));
        });
        for (SkillSource source : SkillSource.values()) data.bindings(source).forEach((trigger, id) -> {
            if (trigger.isBindable()) bindings.put(trigger.name(), Map.of("source", source.name(), "id", id, "job", "", "ultimate", false));
        });
        state.put("bindings", bindings);
        state.put("slots", SkillTrigger.loadoutSlots().stream().map(Enum::name).toList());
        List<Object> allSkills = new ArrayList<>();
        if (current != null) {
            for (var skill : current.active()) if (jobs.defaultAvailable(player,current.id(),skill.id(),false)) allSkills.add(ability(player, current, skill, false));
            if (current.ultimate() != null && jobs.defaultAvailable(player,current.id(),current.ultimate().id(),true)) allSkills.add(ability(player, current, current.ultimate(), true));
        }
        if (plugin.skills() != null) {
            var loadouts = new SkillLoadoutService(plugin);
            for (SkillSource source : SkillSource.values()) for (var skill : loadouts.available(player, source)) {
                Map<String,Object> item = new LinkedHashMap<>();
                item.put("source", source.name()); item.put("job", ""); item.put("id", skill.id());
                item.put("name", plugin.color(skill.display())); item.put("lore", colored(skill.lore())); item.put("ultimate", false);
                item.put("cooldown", skill.cooldownSeconds()); item.put("mana", skill.manaCost()); item.put("material", (skill.material() == null ? org.bukkit.Material.BOOK : skill.material()).name().toLowerCase(Locale.ROOT)); item.put("customModelData", skill.customModelData()); item.put("rage", 0); item.put("castTime", skill.castTimeSeconds());
                item.put("problem", "学习和武器技能不使用职业升级点"); allSkills.add(item);
            }
        }
        if (plugin.gems() != null) for (var entry : data.gemItems().entrySet()) {
            var def = plugin.gems().definition(entry.getValue()); if (def == null || !def.job().equals(data.jobId())) continue;
            var skill = def.ability(); var gem = new LinkedHashMap<String,Object>(plugin.gems().view(entry.getValue()));
            gem.put("id", entry.getKey()); gem.put("source", "GEM"); gem.put("job", data.jobId()); gem.put("ultimate", plugin.gems().ultimate(entry.getValue())); gem.put("cooldown", skill.cooldown()); gem.put("mana", skill.manaCost()); gem.put("rage", plugin.gems().ultimate(entry.getValue()) ? skill.rageCost() : 0); gem.put("castTime", skill.castTime()); gem.put("problem", "在宝石页使用材料升级"); allSkills.add(gem);
        }
        state.put("skills", allSkills);
        if (plugin.gems() != null) {
            state.put("gems", plugin.gems().state(player));
            List<String> duplicateWarnings = plugin.gems().duplicateWarnings(player);
            if (!duplicateWarnings.isEmpty()) state.put("duplicateWarnings", duplicateWarnings);
            data.gemBindings().forEach((key, id) -> { if (key.startsWith(data.jobId() + ":") && !plugin.gems().duplicateGemRows(player).contains(id) && plugin.gems().definition(data.gemItems().get(id)) != null) bindings.put(key.substring(data.jobId().length() + 1), Map.of("source", "GEM", "id", id, "job", data.jobId(), "ultimate", plugin.gems().ultimate(data.gemItems().get(id)))); });
        }
        var inscriptions = new cn.kr.skill.service.InscriptionService(plugin);
        state.put("inscriptionLevel", inscriptions.level(player));
        state.put("legacyJewelry", data.jewelryItems().stream().anyMatch(Objects::nonNull));
        List<Object> passiveSkills = new ArrayList<>();
        for (var skill : inscriptions.available(player)) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("source", "PASSIVE"); item.put("job", ""); item.put("id", skill.id());
            item.put("name", plugin.color(skill.display())); item.put("lore", colored(skill.lore()));
            item.put("material", (skill.material() == null ? org.bukkit.Material.BOOK : skill.material()).name().toLowerCase(Locale.ROOT));
            item.put("customModelData", skill.customModelData()); item.put("ultimate", false);
            item.put("cooldown", skill.passiveIntervalSeconds()); item.put("mana", 0); item.put("castTime", 0); item.put("problem", "");
            int inscriptionLevel = inscriptions.level(player, skill);
            var upgradeCost = inscriptions.upgradeCost(skill, inscriptionLevel);
            item.put("level", inscriptionLevel); item.put("maxLevel", inscriptions.maximumLevel());
            item.put("upgradeMaterial", upgradeCost.itemId()); item.put("upgradeCost", upgradeCost.amount());
            item.put("upgradeAvailable", inscriptionLevel < inscriptions.maximumLevel() && upgradeCost.amount() > 0);
            item.put("inscriptionType", inscriptions.type(skill)); item.put("inscriptionTypeLimit", inscriptions.typeLimit(inscriptions.type(skill)));
            item.put("passiveTrigger", skill.passiveTrigger() == null ? "ATTRIBUTE" : skill.passiveTrigger().name());
            passiveSkills.add(item);
        }
        state.put("passiveSkills", passiveSkills);
        List<Object> inscriptionSlots = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            Map<String, Object> slot = new LinkedHashMap<>();
            slot.put("index", i); slot.put("unlocked", data.inscriptionUnlocked(i));
            slot.put("skill", data.inscription(i) == null ? "" : data.inscription(i));
            slot.put("level", i < 2 ? 0 : inscriptions.requiredLevel(i)); slot.put("coins", i < 2 ? 0 : inscriptions.cost(i));
            inscriptionSlots.add(slot);
        }
        state.put("inscriptions", inscriptionSlots);
        if (plugin.gems() == null && !data.duplicateInscriptions().isEmpty()) state.put("duplicateWarnings", data.duplicateInscriptions().stream().map(id -> "重复刻印：" + id + "（重复项不生效）").toList());
        List<Object> entries = new ArrayList<>();
        for (String id : jobs.ids()) {
            var job = jobs.get(id).orElseThrow();
            if (!jobs.available(player, job) && !job.id().equals(data.jobId())) continue;
            Map<String,Object> entry = new LinkedHashMap<>();
            entry.put("id", job.id()); entry.put("name", plugin.color(job.name())); entry.put("material", job.material().name().toLowerCase(Locale.ROOT)); entry.put("customModelData", job.customModelData()); entry.put("description", colored(job.description()));
            entry.put("available", jobs.available(player, job));
            entry.put("passiveName", job.passive() == null ? "被动" : plugin.color(job.passive().getString("display", "被动")));
            entry.put("passiveLore", job.passive() == null ? List.of() : colored(job.passive().getStringList("lore")));
            List<Object> abilities = new ArrayList<>();
            for (var skill : job.active()) abilities.add(ability(player, job, skill, false));
            if (job.ultimate() != null) abilities.add(ability(player, job, job.ultimate(), true));
            entry.put("skills", abilities); entries.add(entry);
        }
        state.put("jobs", entries);
        JsonObject content = JSON.toJsonTree(state).getAsJsonObject();
        if (!force && content.equals(s.last)) return;
        s.last = content;
        JsonObject snapshot = new JsonObject();
        content.entrySet().forEach(e -> snapshot.add(e.getKey(), e.getValue()));
        snapshot.addProperty("revision", ++s.revision);
        snapshot.addProperty("request", s.request);
        snapshot.addProperty("message", message);
        snapshot.addProperty("open", open);
        if (!plugin.views().publish(player, "jobs", snapshot)) {
            sessions.remove(player.getUniqueId());
            if (clientReady(player)) player.sendMessage("§c职业界面数据过大，请精简职业配置。");
        }
    }
    private List<String> colored(List<String> lines) { return lines.stream().map(plugin::color).toList(); }
    private Map<String,Object> ability(Player player, JobDefinition job, JobDefinition.Ability skill, boolean ultimate) {
        var progression = plugin.jobs().progression();
        int level = progression.level(plugin.data().get(player.getUniqueId()), job, skill, ultimate);
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("source", "JOB"); result.put("job", job.id()); result.put("available", plugin.jobs().defaultAvailable(player,job.id(),skill.id(),ultimate));
        result.put("id", skill.id()); result.put("name", plugin.color(skill.name())); result.put("lore", colored(skill.lore())); result.put("ultimate", ultimate);
        result.put("level", level); result.put("requiredLevel", progression.requirement(level + 1));
        result.put("problem", progression.problem(player, job, skill, ultimate));
        result.put("cooldown", skill.cooldown()); result.put("mana", skill.manaCost()); result.put("rage", skill.rageCost()); result.put("material", (skill.material() == null ? org.bukkit.Material.BOOK : skill.material()).name().toLowerCase(Locale.ROOT)); result.put("customModelData", skill.customModelData()); result.put("castTime", skill.castTime());
        result.put("mainHandLore", skill.mainHandLore());
        return result;
    }
}
