package cn.kr.skill.job;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.model.SkillTrigger;
import cn.kr.skill.model.SkillMode;
import cn.kr.skill.model.PassiveCategory;
import cn.kr.skill.service.AttributePlusVariableService;
import io.lumine.mythic.bukkit.MythicBukkit;
import org.bukkit.Material;
import org.bukkit.ChatColor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import java.io.File;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Job choices and cooldowns are separate from learned/equipment skill bindings. */
public final class JobService implements Listener {
    private final KrSkillPlugin plugin;
    private final Map<String, JobDefinition> jobs = new LinkedHashMap<>();
    private final Set<String> disabledRageJobs = new HashSet<>();
    private final Map<String, Long> cooldowns = new HashMap<>();
    private final Set<UUID> casting = new HashSet<>();
    private final Map<UUID, Object> pending = new HashMap<>();
    public boolean isCasting(Player player) { return casting.contains(player.getUniqueId()); }
    public void cancelCast(UUID id) { pending.remove(id); casting.remove(id); }
    public long cooldownRemaining(Player player, JobDefinition job, JobDefinition.Ability skill, boolean ultimate) {
        if (job == null || skill == null) return 0L;
        String key = player.getUniqueId() + ":job:" + job.id() + ":" + (ultimate ? "ultimate:" : "active:") + skill.id();
        long until = plugin.data().hasRun(player.getUniqueId()) ? plugin.data().runCooldown(player.getUniqueId(), key) : cooldowns.getOrDefault(key, 0L);
        return Math.max(0L, until - System.currentTimeMillis());
    }
    public void resetCooldowns(UUID id) { cooldowns.keySet().removeIf(k -> k.startsWith(id + ":job:")); }
    public void cancelAll() { pending.clear(); casting.clear(); }
    @EventHandler public void onQuit(org.bukkit.event.player.PlayerQuitEvent event) { cancelCast(event.getPlayer().getUniqueId()); }
    @EventHandler public void onDeath(org.bukkit.event.entity.PlayerDeathEvent event) { cancelCast(event.getEntity().getUniqueId()); }
    private static final Pattern NUMBER = Pattern.compile("-?\\d+(?:\\.\\d+)?");
    private static final SkillTrigger[] ACTIVE_KEYS = {SkillTrigger.R, SkillTrigger.T, SkillTrigger.G, SkillTrigger.H};
    private final JobProgression progression;
    public JobProgression progression() { return progression; }
    public JobService(KrSkillPlugin plugin) { this.plugin = plugin; this.progression = new JobProgression(plugin); reload(); }

    public void reload() {
        cancelAll();
        jobs.clear(); disabledRageJobs.clear();
        File root = new File(plugin.getDataFolder(), "job");
        if (!root.exists()) root.mkdirs();
        File[] folders = root.listFiles(File::isDirectory);
        if (folders == null) return;
        Arrays.sort(folders, Comparator.comparing(File::getName));
        for (File folder : folders) {
            try {
                File config = new File(folder, "job.yml");
                if (!config.isFile()) continue;
                var yaml = YamlConfiguration.loadConfiguration(config);
                String id = yaml.getString("id", folder.getName());
                if (!id.equals(folder.getName())) throw new IllegalArgumentException("id must match folder name");
                var activeYaml = YamlConfiguration.loadConfiguration(new File(folder, "active.yml"));
                var activeSection = activeYaml.getConfigurationSection("skills");
                List<JobDefinition.Ability> active = new ArrayList<>();
                List<String> selected = yaml.getStringList("active-skills");
                if (activeSection != null) for (String key : activeSection.getKeys(false)) {
                    if (selected.isEmpty() || selected.contains(key)) active.add(ability(key, activeSection.getConfigurationSection(key)));
                }
                var ultimateYaml = YamlConfiguration.loadConfiguration(new File(folder, "ultimate.yml"));
                var ultimateSection = ultimateYaml.getConfigurationSection("skills");
                String ultimateId = yaml.getString("rage-skill", "ultimate").trim();
                boolean rageDisabled = !yaml.getBoolean("rage-enabled", true) || !yaml.getBoolean("rage.enabled", true)
                        || Set.of("", "none", "false", "disabled").contains(ultimateId.toLowerCase(Locale.ROOT));
                if (rageDisabled) disabledRageJobs.add(id);
                var ultimateConfig = ultimateSection == null ? null : ultimateSection.getConfigurationSection(ultimateId);
                JobDefinition.Ability ultimate = !rageDisabled && rageEnabled() && ultimateYaml.getBoolean("enabled", true)
                        && ultimateConfig != null && ultimateConfig.getBoolean("enabled", true) && !ultimateConfig.getString("mythic-skill", "").isBlank()
                        ? ability(ultimateId, ultimateConfig) : null;
                if (active.isEmpty()) throw new IllegalArgumentException("active.yml contains no selected active skills");
                Material jobMaterial = Material.matchMaterial(yaml.getString("material", "NAME_TAG"));
                if (jobMaterial == null) jobMaterial = Material.NAME_TAG;
                jobs.put(id, new JobDefinition(id, yaml.getString("name", id), yaml.getStringList("description"),
                        yaml.getBoolean("default", false), yaml.getConfigurationSection("passive"),
                        yaml.getString("passive-mythic-skill", ""), Math.max(0.2D, yaml.getDouble("passive-interval", 1.0D)),
                        List.copyOf(active), ultimate, jobMaterial, yaml.getInt("custom-model-data", -1)));
            } catch (Exception error) { plugin.getLogger().warning("Invalid job " + folder.getName() + ": " + error.getMessage()); }
        }
    }

    private String capitalize(String value) { return value.isEmpty() ? value : Character.toUpperCase(value.charAt(0)) + value.substring(1); }

    public JobDefinition.Ability ability(String id, ConfigurationSection yaml) {
        if (yaml == null || yaml.getString("mythic-skill", "").isBlank()) throw new IllegalArgumentException("Missing mythic-skill: " + id);
        double cooldown = yaml.getDouble("cooldown", 0), cost = yaml.getDouble("rage-cost", 0);
        if (!Double.isFinite(cooldown) || !Double.isFinite(cost) || cooldown < 0 || cost < 0) throw new IllegalArgumentException("Invalid cost/cooldown: " + id);
        double mana = yaml.getDouble("mana-cost", 0), castTime = yaml.getDouble("cast-time", 0);
        if (!Double.isFinite(mana) || mana < 0 || mana != Math.rint(mana) || mana > Integer.MAX_VALUE
                || !Double.isFinite(castTime) || castTime < 0 || castTime > Long.MAX_VALUE / 20.0)
            throw new IllegalArgumentException("Invalid mana-cost/cast-time: " + id);
        int level = yaml.getInt("level", 1);
        if (level < 1) throw new IllegalArgumentException("Invalid initial level: " + id);
        List<String> damageExpressions = new ArrayList<>(Collections.nCopies(10, ""));
        List<SkillFormula> damageFormulas = new ArrayList<>(Collections.nCopies(10, null));
        for (int index = 0; index < 10; index++) {
            String key = index == 0 ? "damage" : "damage" + index;
            String expression = yaml.getString(key, yaml.getString(capitalize(key), "")).trim();
            if (expression.isEmpty()) continue;
            damageExpressions.set(index, expression);
            damageFormulas.set(index, SkillFormula.compile(expression));
        }
        String damage = damageExpressions.get(0);
        SkillFormula formula = damageFormulas.get(0);
        Material material = Material.matchMaterial(yaml.getString("material", "IRON_SWORD"));
        if (material == null) material = Material.IRON_SWORD;
        return new JobDefinition.Ability(id, yaml.getString("display", id), yaml.getStringList("lore"), yaml.getString("mythic-skill"), cooldown, cost, (int) mana, castTime, level, damage, formula, cn.kr.skill.api.mechanism.SkillTypes.normalize(yaml.getStringList("skill-types")), material, yaml.getInt("custom-model-data", -1), damageExpressions, damageFormulas,
                yaml.getString("main-hand-lore", yaml.getString("mainHandLore",
                        yaml.getString("weapon-lore", yaml.getString("weaponLore", "")))));
    }

    public JobDefinition current(Player player) {
        var data = plugin.data().get(player.getUniqueId());
        JobDefinition job = jobs.get(data.jobId());
        if (job != null && multiMode() && !data.jobBindingsInitialized()) {
            assignDefaults(data, job);
            plugin.data().save(player.getUniqueId());
        }
        if (job != null) {
            boolean changed = data.jobBindings().entrySet().removeIf(entry -> {
                String id = entry.getValue();
                return (job.ultimate() == null || !job.ultimate().id().equalsIgnoreCase(id))
                        && job.active().stream().noneMatch(a -> a.id().equalsIgnoreCase(id));
            });
            if (changed) plugin.data().save(player.getUniqueId());
        }
        return job;
    }
    public Optional<JobDefinition> get(String id) {
        if (id == null) return Optional.empty();
        return jobs.values().stream().filter(job -> job.id().equalsIgnoreCase(id)).findFirst();
    }
    public List<String> ids() { return jobs.values().stream().map(JobDefinition::id).toList(); }
    public boolean set(Player player, String id) {
        JobDefinition job = get(id).orElse(null);
        if (job == null || cn.kr.skill.KrRogueGuard.blocked(player)) return false;
        var data = plugin.data().get(player.getUniqueId());
        if (!job.id().equalsIgnoreCase(data.jobId())) {
            cancelCast(player.getUniqueId());
            data.rememberLoadout();
            data.jobId(job.id());
            if (!data.restoreLoadout(job.id())) {
                data.jobActive(job.active().getFirst().id());
                if (multiMode()) assignDefaults(data, job);
            }
        } else if (multiMode() && !data.jobBindingsInitialized()) {
            assignDefaults(data, job);
        }
        plugin.data().save(player.getUniqueId());
        if (plugin.gems() != null) plugin.gems().profileChanged(player.getUniqueId());
        return true;
    }
    public boolean defaultAvailable(Player player, String jobId, String skillId, boolean ultimate) {
        return !plugin.data().get(player.getUniqueId()).extractedDefaults().contains(cn.kr.skill.gem.GemService.defaultRow(jobId, skillId, ultimate));
    }
    public boolean multiMode() { return plugin.getConfig().getString("jobs.mode", "single").equalsIgnoreCase("multi"); }
    public boolean rageEnabled() { return plugin.getConfig().getBoolean("jobs.rage.enabled", true); }
    public boolean rageEnabled(String jobId) { return rageEnabled() && !disabledRageJobs.contains(jobId); }
    public boolean rageAvailable(Player player) {
        var job = current(player);
        return job != null && rageEnabled(job.id()) && (job.ultimate() != null
                || plugin.gems() != null && plugin.gems().hasRageSkills(job.id()));
    }
    public boolean isRageKey(Player player, SkillTrigger trigger) {
        SkillTrigger reserved = multiMode() ? rageTrigger()
                : SkillTrigger.parse(plugin.getConfig().getString("jobs.ultimate-trigger", "T")).orElse(SkillTrigger.T);
        return trigger == reserved && rageAvailable(player);
    }
    public SkillTrigger rageTrigger() { return SkillTrigger.parse(plugin.getConfig().getString("jobs.rage-trigger", "V")).orElse(SkillTrigger.V); }
    private void assignDefaults(cn.kr.skill.data.PlayerSkillData data, JobDefinition job) {
        data.clearJobBindings();
        data.jobBindingsInitialized(true);
        for (int i = 0; i < Math.min(ACTIVE_KEYS.length, job.active().size()); i++) {
            SkillTrigger trigger = ACTIVE_KEYS[i];
            if (!data.extractedDefaults().contains(cn.kr.skill.gem.GemService.defaultRow(job.id(), job.active().get(i).id(), false)) && Arrays.stream(cn.kr.skill.model.SkillSource.values()).noneMatch(source -> data.binding(source, trigger).isPresent())) data.jobBind(trigger, job.active().get(i).id());
        }
        if (job.ultimate() != null && !data.extractedDefaults().contains(cn.kr.skill.gem.GemService.defaultRow(job.id(), job.ultimate().id(), true)) && Arrays.stream(cn.kr.skill.model.SkillSource.values()).noneMatch(source -> data.binding(source, rageTrigger()).isPresent())) data.jobBind(rageTrigger(), job.ultimate().id());
    }
    public Optional<String> jobBinding(Player player, SkillTrigger trigger) { return plugin.data().get(player.getUniqueId()).jobBinding(trigger); }
    public boolean isJobKeyOccupied(Player player, SkillTrigger trigger) { return multiMode() && jobBinding(player, trigger).isPresent(); }
    public boolean available(Player player, JobDefinition job) { return job.defaultOwned() || player.hasPermission("krskill.job." + job.id()); }
    public List<String> attributes(Player player) {
        var job = current(player);
        return job == null || job.passive() == null ? List.of() : job.passive().getStringList("attribute-lines");
    }
    public Set<String> soulSkills(Player player) {
        var job = current(player);
        Set<String> result = new HashSet<>();
        if (job != null && job.passive() != null) for (String id : job.passive().getStringList("soul-skills")) {
            plugin.skills().get(id).filter(s -> s.mode() == SkillMode.PASSIVE && s.passiveCategory() == PassiveCategory.SOUL)
                    .ifPresent(s -> result.add(s.id()));
        }
        return result;
    }
    public boolean hasSoul(Player player, String id) { return soulSkills(player).stream().anyMatch(id::equalsIgnoreCase); }
    public double rage(Player player) {
        String placeholder = plugin.getConfig().getString("resources.rage-placeholder", "%ap_nuqi:max%");
        String resolved = resolvePlaceholder(player, placeholder);
        Matcher matcher = NUMBER.matcher(resolved);
        if (!matcher.find()) return 0;
        try { return Math.max(0, Math.min(maxRage(), Double.parseDouble(matcher.group()))); }
        catch (NumberFormatException ignored) { return 0; }
    }
    private double maxRage() { return Math.max(1, plugin.getConfig().getDouble("jobs.rage.max", 100)); }
    /** True means a job reserves this trigger, including failed/cooling casts. */
    public boolean trigger(Player player, SkillTrigger trigger) {
        var job = current(player);
        if (job == null) return false;
        var data = plugin.data().get(player.getUniqueId());
        boolean ultimate;
        JobDefinition.Ability skill;
        if (plugin.gems() != null && plugin.gems().isDuplicateBinding(player, trigger)) return true;
        var gemItem = plugin.gems() == null ? null : plugin.gems().bound(player, trigger);
        var gemDefinition = plugin.gems() == null ? null : plugin.gems().definition(gemItem);
        if (gemDefinition != null && gemDefinition.job().equals(job.id())) {
            ultimate = plugin.gems().ultimate(gemItem); skill = gemDefinition.ability();
        } else if (multiMode()) {
            String bound = data.jobBinding(trigger).orElse(null);
            if (bound == null || bound.isBlank()) return false;
            ultimate = isRageKey(player, trigger) && job.ultimate() != null && job.ultimate().id().equalsIgnoreCase(bound);
            skill = ultimate ? job.ultimate() : job.active().stream().filter(a -> a.id().equalsIgnoreCase(bound)).findFirst().orElse(null);
            if (skill == null) { data.jobUnbind(trigger); plugin.data().save(player.getUniqueId()); return true; }
        } else {
            if (Arrays.stream(cn.kr.skill.model.SkillSource.values()).anyMatch(source -> data.binding(source, trigger).isPresent())) return false;
            ultimate = isRageKey(player, trigger) && job.ultimate() != null;
            boolean active = trigger.name().equalsIgnoreCase(plugin.getConfig().getString("jobs.active-trigger", "R"));
            if (!ultimate && !active) return false;
            skill = ultimate ? job.ultimate() : job.active().stream().filter(a -> a.id().equals(data.jobActive())).findFirst().orElse(job.active().getFirst());
        }
        if (gemDefinition == null && (skill == null || !defaultAvailable(player, job.id(), skill.id(), ultimate))) return false;
        if (skill != null && !hasRequiredMainHandLore(player, skill)) return true;
        if (cn.kr.skill.KrRogueGuard.blocked(player) || player.isDead() || player.getGameMode() == org.bukkit.GameMode.SPECTATOR
                || isCasting(player) || (plugin.caster() != null && plugin.caster().isCasting(player))) return true;
        String row = gemDefinition != null ? plugin.gems().binding(player, trigger) : cn.kr.skill.gem.GemService.defaultRow(job.id(), skill.id(), ultimate);
        String key = player.getUniqueId() + ":job:" + job.id() + ":" + (ultimate ? "ultimate:" : "active:") + skill.id();
        long now = System.currentTimeMillis();
        long until = plugin.data().hasRun(player.getUniqueId()) ? plugin.data().runCooldown(player.getUniqueId(), key) : cooldowns.getOrDefault(key, 0L);
        if (until > now) { player.sendMessage(plugin.color("&e职业技能冷却：" + String.format(Locale.ROOT, "%.1f", (until-now)/1000.0) + "秒")); return true; }
        double cost = ultimate ? skill.rageCost() : 0;
        if (!hasResources(player, skill, cost)) return true;
        UUID id = player.getUniqueId();
        Object token = new Object();
        Object profile = plugin.data().get(id);
        pending.put(id, token);
        casting.add(id);
        Runnable execute = () -> {
            if (pending.get(id) != token) return;
            if (plugin.data().get(id) != profile) { cancelCast(id); return; }
            try {
                if (cn.kr.skill.KrRogueGuard.blocked(player) || player.isDead()
                        || player.getGameMode() == org.bukkit.GameMode.SPECTATOR
                        || !job.id().equals(plugin.data().get(id).jobId())
                        || !hasRequiredMainHandLore(player, skill)) return;
                executeAbility(player, skill, cost, key, row);
            } finally {
                if (pending.get(id) == token) cancelCast(id);
            }
        };
        if (skill.castTime() > 0) {
            player.sendMessage(plugin.prefixed("cast-start").replace("%skill%", plugin.color(skill.name())));
            try {
                plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                    if (!player.isOnline()) { if (pending.get(id) == token) cancelCast(id); return; }
                    execute.run();
                }, Math.max(1L, (long) Math.ceil(skill.castTime() * 20.0)));
            } catch (RuntimeException ex) { cancelCast(id); throw ex; }
        } else execute.run();
        return true;
    }
    private boolean hasResources(Player player, JobDefinition.Ability skill, double cost) {
        if (cost > 0 && rage(player) < cost) { player.sendMessage(plugin.color("&c怒气不足，需要 " + cost)); return false; }
        if (skill.manaCost() > 0 && !plugin.caster().hasMana(player, skill.manaCost())) {
            player.sendMessage(plugin.prefixed("no-mana").replace("%cost%", String.valueOf(skill.manaCost()))); return false;
        }
        return true;
    }

    /** Same main-hand lore gate used by config.yml skills. */
    private boolean hasRequiredMainHandLore(Player player, JobDefinition.Ability skill) {
        String required = ChatColor.stripColor(plugin.color(skill.mainHandLore())).trim();
        if (required.isEmpty()) return true;
        ItemStack item = player.getInventory().getItemInMainHand();
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasLore() || meta.getLore() == null) return false;
        return meta.getLore().stream().map(line -> ChatColor.stripColor(plugin.color(line))).anyMatch(line -> line.contains(required));
    }
    private void executeAbility(Player player, JobDefinition.Ability skill, double cost, String key, String row) {
        // Read resources again at completion; no stale pre-cast balance is used.
        if (!hasResources(player, skill, cost)) return;
        Map<Integer, Double> damageValues = new LinkedHashMap<>();
        if (skill.hasDamageFormulas()) {
            var job = current(player);
            try {
                int level = plugin.gems() != null && !row.startsWith("d:") ? plugin.gems().level(plugin.gems().item(player, row)) : progression.level(plugin.data().get(player.getUniqueId()), job, skill, job.ultimate() == skill);
                for (int index = 0; index < skill.damageFormulas().size(); index++) {
                    SkillFormula formula = skill.damageFormulas().get(index);
                    if (formula != null) damageValues.put(index, formula.evaluate(level, token -> progression.placeholder(player, token)));
                }
            } catch (RuntimeException error) {
                plugin.getLogger().warning("Invalid job formula " + (job == null ? "?" : job.id()) + "/" + skill.id() + ": " + error.getMessage());
                player.sendMessage(plugin.color("&c技能公式计算失败，请联系管理员。")); return;
            }
        }
        java.util.function.Consumer<io.lumine.mythic.api.skills.SkillMetadata> variableInjector = damageValues.isEmpty() ? null
                : metadata -> damageValues.forEach((index, value) -> metadata.getVariables().putDouble("temp_" + index, value));
        if (plugin.gems() != null) variableInjector = plugin.gems().injector(player, row, variableInjector);
        String mythicSkill = skill.mythicSkill();
        if (plugin.gems() != null) {
            String replacement = plugin.gems().mythicSkill(player, row, mythicSkill);
            if (replacement != null && !replacement.isBlank()) mythicSkill = replacement;
        }
        boolean ragePaid = false, manaPaid = false;
        boolean success = false;
        long reservedUntil = -1;
        try {
            if (cost > 0) {
                ragePaid = writeRage(player, rage(player) - cost);
                if (!ragePaid) { player.sendMessage(plugin.color("&c怒气属性扣除失败，请联系管理员检查 AP 配置。")); return; }
            }
            if (skill.manaCost() > 0) {
                manaPaid = plugin.caster().tryConsumeMana(player, skill.manaCost());
                if (!manaPaid) { player.sendMessage(plugin.prefixed("cast-failed")); return; }
            }
            reservedUntil = System.currentTimeMillis() + Math.round(skill.cooldown() * 1000);
            if (plugin.data().hasRun(player.getUniqueId())) plugin.data().runCooldown(player.getUniqueId(), key, reservedUntil);
            else cooldowns.put(key, reservedUntil);
            success = plugin.mechanisms() != null
                    ? plugin.mechanisms().cast(player, current(player).id() + ":" + skill.id(), mythicSkill, "JOB", "", skill.skillTypes(), variableInjector)
                    : variableInjector == null
                    ? MythicBukkit.inst().getAPIHelper().castSkill(player, mythicSkill, player.getLocation(), 1.0F)
                    : MythicBukkit.inst().getAPIHelper().castSkill(player, mythicSkill, player.getLocation(), 1.0F, variableInjector);
            if (!success) { player.sendMessage(plugin.prefixed("cast-failed")); return; }
        } catch (RuntimeException error) {
            plugin.getLogger().warning("Job cast failed: " + error);
            player.sendMessage(plugin.prefixed("cast-failed"));
        } finally {
            if (!success) {
                if (reservedUntil >= 0) {
                    if (plugin.data().hasRun(player.getUniqueId())) {
                        if (plugin.data().runCooldown(player.getUniqueId(), key) == reservedUntil) plugin.data().runCooldown(player.getUniqueId(), key, 0);
                    } else if (cooldowns.getOrDefault(key, -1L) == reservedUntil) cooldowns.remove(key);
                }
                if (ragePaid) writeRage(player, rage(player) + cost);
                if (manaPaid) plugin.caster().refundMana(player, skill.manaCost());
            }
        }
    }
    private boolean writeRage(Player player, double value) {
        String source = plugin.getConfig().getString("resources.rage-attribute-source", "");
        String placeholder = plugin.getConfig().getString("resources.rage-placeholder", "%ap_nuqi:max%");
        String variable = variableName(placeholder);
        if (!source.isBlank() && !variable.isBlank()
                && AttributePlusVariableService.writeAttributeSource(player, source, variable, value)) return true;
        List<String> commands = plugin.getConfig().getStringList("resources.rage-consume-commands");
        if (commands.isEmpty()) return false;
        double current = rage(player);
        boolean executed = true;
        for (String command : commands) {
            String text = command.replace("%player%", player.getName()).replace("%cost%", format(current - value))
                    .replace("%current%", format(current)).replace("%next%", format(value));
            if (text.startsWith("/")) text = text.substring(1);
            executed &= plugin.getServer().dispatchCommand(plugin.getServer().getConsoleSender(), text);
        }
        return executed;
    }

    public void tickPassive(Player player) {
        JobDefinition job = current(player);
        if (job == null || job.passiveMythicSkill().isBlank()) return;
        String key = player.getUniqueId() + ":job-passive:" + job.id();
        long now = System.currentTimeMillis();
        long previous = cooldowns.getOrDefault(key, 0L);
        if (previous > now) return;
        cooldowns.put(key, now + Math.round(job.passiveIntervalSeconds() * 1000.0D));
        if (plugin.mechanisms() == null) MythicBukkit.inst().getAPIHelper().castSkill(player, job.passiveMythicSkill(), player.getLocation(), 1.0F);
        else plugin.mechanisms().cast(player, job.id() + ":passive", job.passiveMythicSkill(), "JOB_PASSIVE", "",
                job.passive() == null ? Set.of() : cn.kr.skill.api.mechanism.SkillTypes.normalize(job.passive().getStringList("skill-types")), null);
    }

    private String variableName(String placeholder) {
        if (placeholder == null) return "";
        String value = placeholder.trim().toLowerCase(Locale.ROOT);
        if (value.startsWith("%ap_") || value.startsWith("%attributeplus_")) {
            int start = value.indexOf('_') + 1, end = value.lastIndexOf('%');
            if (end > start) {
                value = value.substring(start, end);
                int colon = value.indexOf(':'); if (colon >= 0) value = value.substring(0, colon);
                int underscore = value.lastIndexOf('_');
                if (underscore > 0 && (value.endsWith("_max") || value.endsWith("_min") || value.endsWith("_random"))) value = value.substring(0, underscore);
                return value;
            }
        }
        return "";
    }
    public String resolvePlaceholder(Player player, String placeholder) {
        String resolvedVariables = AttributePlusVariableService.resolveVariables(player, placeholder);
        if (resolvedVariables != null) placeholder = resolvedVariables;
        if (!placeholder.contains("%")) return placeholder;
        String variable = variableName(placeholder);
        if (!variable.isBlank()) {
            String selector = placeholder.contains(":") ? placeholder.substring(placeholder.indexOf(':') + 1, placeholder.lastIndexOf('%')) : "max";
            var value = AttributePlusVariableService.read(player, variable, selector);
            if (value.isPresent()) return String.valueOf(value.get());
        }
        if (plugin.getServer() == null || plugin.getServer().getPluginManager() == null || plugin.getServer().getPluginManager().getPlugin("PlaceholderAPI") == null) return placeholder;
        try {
            Class<?> api = Class.forName("me.clip.placeholderapi.PlaceholderAPI");
            return String.valueOf(api.getMethod("setPlaceholders", Player.class, String.class).invoke(null, player, placeholder));
        } catch (ReflectiveOperationException ignored) { return placeholder; }
    }
    private String format(double value) { return value == Math.rint(value) ? String.valueOf((long)value) : String.format(Locale.ROOT, "%.4f", value); }

    public void open(Player player) {
        if (!player.hasPermission("krskill.use") || cn.kr.skill.KrRogueGuard.blocked(player)) return;
        if (plugin.jobUi() != null && plugin.jobUi().open(player)) return;
        if (plugin.gems() != null && current(player) != null) { plugin.gems().open(player); return; }
        openJobsOrDetail(player);
    }
    public boolean select(Player player, String id) {
        var job = get(id).orElse(null);
        return player.hasPermission("krskill.use") && job != null && available(player, job) && set(player, id);
    }
    public boolean bind(Player player, String jobId, SkillTrigger trigger, String skillId, boolean ultimate) {
        var job = current(player);
        if (job == null || !job.id().equals(jobId) || !player.hasPermission("krskill.use") || cn.kr.skill.KrRogueGuard.blocked(player)) return false;
        var data = plugin.data().get(player.getUniqueId());
        if (!skillId.isBlank() && !defaultAvailable(player, jobId, skillId, ultimate)) return false;
        if (!multiMode()) {
            if (ultimate || skillId.isBlank() || job.active().stream().noneMatch(a -> a.id().equals(skillId))) return false;
            data.jobActive(skillId);
        } else {
            if (trigger == null || !trigger.isBindable() || (ultimate ? !isRageKey(player, trigger) : isRageKey(player, trigger))) return false;
            if (!skillId.isBlank() && (ultimate ? job.ultimate() == null || !job.ultimate().id().equals(skillId) : job.active().stream().noneMatch(a -> a.id().equals(skillId)))) return false;
            if (skillId.isBlank()) data.jobUnbind(trigger); else data.jobBind(trigger, skillId);
        }
        plugin.data().save(player.getUniqueId()); return true;
    }
    public void openSelection(Player player) {
        if (!player.hasPermission("krskill.use") || cn.kr.skill.KrRogueGuard.blocked(player) || player.isDead()) return;
        openJobs(player, 0);
    }
    public void openLegacy(Player player) { openJobsOrDetail(player); }
    private void openJobsOrDetail(Player player) {
        if (current(player) == null) openJobs(player, 0); else openDetail(player);
    }
    private void openJobs(Player player, int page) {
        List<String> ids = jobs.values().stream().filter(j -> available(player, j)).map(JobDefinition::id).toList();
        openMenu(player, new Menu("jobs", "", null, page, ids));
    }
    private void openDetail(Player player) {
        JobDefinition job = current(player); if (job == null) { openJobs(player, 0); return; }
        openMenu(player, new Menu("detail", job.id(), null, 0, List.of()));
    }
    private void openSingleActive(Player player, int page) {
        JobDefinition job = current(player); if (job == null) return;
        openMenu(player, new Menu("active", job.id(), null, page, job.active().stream().map(JobDefinition.Ability::id).toList()));
    }
    private void openBinding(Player player, SkillTrigger trigger, int page) {
        JobDefinition job = current(player); if (job == null) return;
        List<String> ids = isRageKey(player, trigger) ? (job.ultimate() == null ? List.of() : List.of(job.ultimate().id()))
                : job.active().stream().map(JobDefinition.Ability::id).toList();
        openMenu(player, new Menu("binding", job.id(), trigger, page, ids));
    }
    private void openProgress(Player player) {
        var job = current(player); if (job == null) return;
        List<String> ids = new ArrayList<>();
        job.active().forEach(a -> ids.add("a:" + a.id()));
        if (job.ultimate() != null) ids.add("u:" + job.ultimate().id());
        openMenu(player, new Menu("progress", job.id(), null, 0, ids));
    }
    private JobDefinition.Ability progressAbility(JobDefinition job, String key) {
        if (job == null || key.length() < 3) return null;
        return key.startsWith("u:") ? job.ultimate() : job.active().stream().filter(a -> a.id().equals(key.substring(2))).findFirst().orElse(null);
    }
    private List<String> progressLore(Player player, JobDefinition job, JobDefinition.Ability skill, boolean ultimate) {
        var lore = abilityLore(skill); int level = progression.level(plugin.data().get(player.getUniqueId()), job, skill, ultimate);
        lore.add("&e技能等级: " + level + "/" + progression.maximum());
        lore.add("&e技能点: " + plugin.data().get(player.getUniqueId()).skillPoints());
        int required = progression.requirement(level + 1);
        if (level < progression.maximum()) lore.add("&7下一级需要玩家等级: " + (required < 0 ? "未配置" : required));
        String problem = progression.problem(player, job, skill, ultimate);
        lore.add(problem.isEmpty() ? "&a点击消耗 1 技能点升级" : "&c" + problem);
        return lore;
    }
    private void openMenu(Player player, Menu holder) {
        JobDefinition job = holder.job.isBlank() ? null : jobs.get(holder.job);
        List<String> ids = holder.ids;
        int page = holder.mode.equals("upgrade") ? holder.page : Math.max(0, Math.min(holder.page, Math.max(0, (ids.size()-1)/36)));
        holder = new Menu(holder.mode, holder.job, holder.trigger, page, ids, plugin.data().get(player.getUniqueId()));
        String title = holder.mode.equals("jobs") ? "&0选择职业" : holder.mode.equals("binding") ? "&0装配职业技能" : job == null ? "&0职业" : job.name();
        Inventory inv = plugin.getServer().createInventory(holder, 45, plugin.color(title));
        if (holder.mode.equals("upgrade")) {
            String key = ids.getFirst(); var skill = progressAbility(job, key);
            if (skill == null) { openProgress(player); return; }
            inv.setItem(22, icon(Material.EXPERIENCE_BOTTLE, "&e升级 · " + skill.name(), progressLore(player, job, skill, key.startsWith("u:"))));
        } else if (holder.mode.equals("progress")) {
            for (int i = page * 36; i < Math.min(ids.size(), (page + 1) * 36); i++) {
                String key = ids.get(i); var skill = progressAbility(job, key);
                if (skill != null) inv.setItem(i % 36, icon(skill.material(), skill.customModelData(), skill.name(), progressLore(player, job, skill, key.startsWith("u:"))));
            }
            if (page > 0) inv.setItem(36, icon(Material.ARROW, "上一页", List.of()));
            if ((page + 1) * 36 < ids.size()) inv.setItem(44, icon(Material.ARROW, "下一页", List.of()));
        } else if (holder.mode.equals("detail")) {
            inv.setItem(4, icon(Material.NAME_TAG, job.name(), job.description()));
            inv.setItem(20, icon(Material.TOTEM_OF_UNDYING, job.passive() == null ? "被动" : job.passive().getString("display", "被动"), job.passive() == null ? List.of() : job.passive().getStringList("lore")));
            if (multiMode()) {
                inv.setItem(13, icon(Material.TOTEM_OF_UNDYING, job.passive() == null ? "被动" : job.passive().getString("display", "被动"), job.passive() == null ? List.of() : job.passive().getStringList("lore")));
                inv.setItem(20, null);
                var slots = SkillTrigger.loadoutSlots();
                for (int i = 0; i < slots.size(); i++) {
                    SkillTrigger key = slots.get(i);
                    JobDefinition.Ability ability = dataAbility(player, job, key);
                    List<String> lore = ability == null ? new ArrayList<>() : abilityLore(ability);
                    lore.add("&7按键: " + key.display()); lore.add("&e点击调整装配");
                    inv.setItem(19 + i, icon(ability == null ? Material.BOOK : ability.material(), ability == null ? -1 : ability.customModelData(), key.display() + " · " + (ability == null ? "空" : ability.name()), lore));
                }
            } else {
                var selected = job.active().stream().filter(a -> a.id().equals(plugin.data().get(player.getUniqueId()).jobActive())).findFirst().orElse(job.active().getFirst());
                List<String> lore = abilityLore(selected); lore.add("&e点击选择主动技能 · 默认 R"); lore.add("&7冷却: " + selected.cooldown() + "秒");
                inv.setItem(22, icon(selected.material(), selected.customModelData(), selected.name(), lore));
                if (job.ultimate() != null) {
                    lore = abilityLore(job.ultimate()); lore.add("&6怒气消耗: " + job.ultimate().rageCost() + " · 默认 T");
                    inv.setItem(24, icon(job.ultimate().material(), job.ultimate().customModelData(), job.ultimate().name(), lore));
                }
            }
            if (plugin.basicAttacks() != null) { inv.setItem(36, icon(Material.CLOCK, "&b自动攻击", List.of("&7自动检测敌人并使用普攻"))); inv.setItem(37, icon(Material.IRON_SWORD, "&e普攻替换", List.of("&7装配已获得的武器普攻"))); }
            inv.setItem(38, icon(Material.AMETHYST_SHARD, "&e刻印", List.of("&7装配被动技能与解锁刻印槽")));
            inv.setItem(31, icon(Material.EXPERIENCE_BOTTLE, "&e技能升级", List.of("&7剩余技能点: " + plugin.data().get(player.getUniqueId()).skillPoints())));
            inv.setItem(44, icon(Material.COMPASS, "&e切换职业", List.of("&7返回职业选择页面", "&7选定新职业后生效")));
        } else if (holder.mode.equals("binding")) {
            inv.setItem(4, icon(isRageKey(player, holder.trigger) ? Material.NETHER_STAR : Material.IRON_SWORD, "&e" + holder.trigger.display() + " 职业技能", List.of("&7选择要装配到该按键的技能")));
            inv.setItem(40, icon(Material.BARRIER, "&c取消装配", List.of("&7清空该职业按键")));
            inv.setItem(39, icon(Material.ARROW, "&e返回职业界面", List.of()));
            for (int i = page * 36; i < Math.min(ids.size(), (page + 1) * 36); i++) {
                String id = ids.get(i); JobDefinition.Ability ability = isRageKey(player, holder.trigger) ? job.ultimate() : job.active().stream().filter(x -> x.id().equals(id)).findFirst().orElse(null);
                if (ability != null) inv.setItem(i % 36, icon(ability.material(), ability.customModelData(), ability.name(), abilityLore(ability)));
            }
            if (page > 0) inv.setItem(36, icon(Material.ARROW, "上一页", List.of()));
            if ((page + 1) * 36 < ids.size()) inv.setItem(44, icon(Material.ARROW, "下一页", List.of()));
        } else {
            for (int i = page * 36; i < Math.min(ids.size(), (page + 1) * 36); i++) {
                String id = ids.get(i);
                if (holder.mode.equals("jobs")) inv.setItem(i % 36, icon(jobs.get(id).material(), jobs.get(id).customModelData(), jobs.get(id).name(), jobs.get(id).description()));
                else { var ability = job.active().stream().filter(a -> a.id().equals(id)).findFirst().orElse(null); if (ability != null) inv.setItem(i % 36, icon(ability.material(), ability.customModelData(), ability.name(), abilityLore(ability))); }
            }
            if (ids.isEmpty()) inv.setItem(22, icon(Material.BARRIER, "&c暂无可选内容", List.of()));
            if (page > 0) inv.setItem(36, icon(Material.ARROW, "上一页", List.of()));
            if ((page + 1) * 36 < ids.size()) inv.setItem(44, icon(Material.ARROW, "下一页", List.of()));
        }
        if (!holder.mode.equals("binding")) inv.setItem(40, icon(Material.BARRIER, "返回", List.of()));
        player.openInventory(inv);
    }
    private List<String> abilityLore(JobDefinition.Ability ability) {
        var lore = new ArrayList<>(ability.lore());
        lore.add("&b魔力消耗: " + ability.manaCost());
        lore.add("&7施法时间: " + ability.castTime() + "秒");
        return lore;
    }
    private JobDefinition.Ability dataAbility(Player player, JobDefinition job, SkillTrigger trigger) {
        String id = plugin.data().get(player.getUniqueId()).jobBinding(trigger).orElse(null);
        if (id == null) return null;
        return isRageKey(player, trigger) ? job.ultimate() : job.active().stream().filter(a -> a.id().equalsIgnoreCase(id)).findFirst().orElse(null);
    }
    @EventHandler public void click(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || event.getRawSlot() < 0 || event.getRawSlot() >= 45) return;
        if (cn.kr.skill.KrRogueGuard.blocked(player) || menu.profile != plugin.data().get(player.getUniqueId())) { player.closeInventory(); return; }
        int slot = event.getRawSlot();
        if (!player.hasPermission("krskill.use")) return;
        if (!menu.job.isBlank() && (current(player) == null || !menu.job.equals(current(player).id()))) { openJobsOrDetail(player); return; }
        if (menu.mode.equals("upgrade")) {
            if (slot == 40) { openProgress(player); return; }
            if (slot != 22) return;
            var job = current(player); String key = menu.ids.getFirst(); var skill = progressAbility(job, key);
            if (skill == null) return;
            boolean ultimate = key.startsWith("u:");
            // The displayed level is an optimistic lock against repeated inventory clicks.
            if (progression.level(plugin.data().get(player.getUniqueId()), job, skill, ultimate) == menu.page) {
                String problem = progression.upgrade(player, job, skill, ultimate);
                player.sendMessage(plugin.color(problem.isEmpty() ? "&a技能升级成功" : "&c" + problem));
            }
            openProgress(player); return;
        }
        if (menu.mode.equals("progress")) {
            if (slot == 40) { openDetail(player); return; }
            if (slot == 36 || slot == 44) { openMenu(player, new Menu("progress", menu.job, null, menu.page + (slot == 36 ? -1 : 1), menu.ids)); return; }
            int index = menu.page * 36 + slot;
            if (slot >= 36 || index >= menu.ids.size()) return;
            String key = menu.ids.get(index); var job = current(player); var skill = progressAbility(job, key);
            if (skill != null) openMenu(player, new Menu("upgrade", job.id(), null, progression.level(plugin.data().get(player.getUniqueId()), job, skill, key.startsWith("u:")), List.of(key)));
            return;
        }
        if (menu.mode.equals("binding")) {
            if (slot == 39) { openDetail(player); return; }
            if (slot == 40) { plugin.data().get(player.getUniqueId()).jobUnbind(menu.trigger); plugin.data().save(player.getUniqueId()); openDetail(player); return; }
            if (slot == 36 || slot == 44) { openBinding(player, menu.trigger, menu.page + (slot == 36 ? -1 : 1)); return; }
            int index = menu.page * 36 + slot; if (slot >= 36 || index >= menu.ids.size()) return;
            String id = menu.ids.get(index); var data = plugin.data().get(player.getUniqueId());
            if (isRageKey(player, menu.trigger) && current(player).ultimate() != null && current(player).ultimate().id().equals(id) || !isRageKey(player, menu.trigger) && current(player).active().stream().anyMatch(a -> a.id().equals(id))) {
                if (!defaultAvailable(player, current(player).id(), id, isRageKey(player, menu.trigger))) return;
                data.jobBind(menu.trigger, id); plugin.data().save(player.getUniqueId()); openDetail(player);
            }
            return;
        }
        if (slot == 40) { if (menu.mode.equals("active") || menu.mode.equals("jobs")) openJobsOrDetail(player); else plugin.gui().openMain(player); return; }
        if (menu.mode.equals("detail")) {
            if (slot == 36) { plugin.gui().openAutoAttack(player); return; }
            if (slot == 37 && plugin.basicAttacks() != null) { plugin.basicAttacks().open(player); return; }
            if (slot == 38) { plugin.gui().openPassiveMain(player); return; }
            if (slot == 31) { openProgress(player); return; }
            if (slot == 44) { openJobs(player, 0); return; }
            if (multiMode()) {
                if (slot >= 19 && slot <= 25) { openBinding(player, SkillTrigger.loadoutSlots().get(slot - 19), 0); return; }
            } else if (slot == 22) openSingleActive(player, 0);
            return;
        }
        if (slot == 36 || slot == 44) { if (menu.mode.equals("jobs")) openJobs(player, menu.page + (slot == 36 ? -1 : 1)); else openSingleActive(player, menu.page + (slot == 36 ? -1 : 1)); return; }
        int index = menu.page * 36 + slot; if (slot >= 36 || index >= menu.ids.size()) return;
        String id = menu.ids.get(index); var data = plugin.data().get(player.getUniqueId());
        if (menu.mode.equals("jobs")) {
            var selected = jobs.get(id); if (selected == null || !available(player, selected)) return;
            select(player, id);
        } else {
            var selected = current(player); if (selected == null || !selected.id().equals(menu.job) || selected.active().stream().noneMatch(a -> a.id().equals(id))) return;
            if (!defaultAvailable(player, selected.id(), id, false)) return;
            data.jobActive(id);
        }
        plugin.data().save(player.getUniqueId()); if (plugin.gems() != null) plugin.gems().open(player); else openDetail(player);
    }
    @EventHandler public void drag(InventoryDragEvent event) {
        if(event.getView().getTopInventory().getHolder() instanceof Menu)event.setCancelled(true);
    }
    private ItemStack icon(Material material,String name,List<String> lore) { return icon(material, -1, name, lore); }
    private ItemStack icon(Material material, int customModelData, String name,List<String> lore) {
        ItemStack item=new ItemStack(material); var meta=item.getItemMeta();
        meta.setDisplayName(plugin.color(name)); meta.setLore(lore.stream().map(plugin::color).toList());
        if (customModelData >= 0) meta.setCustomModelData(customModelData);
        item.setItemMeta(meta); return item;
    }
    private record Menu(String mode,String job,SkillTrigger trigger,int page,List<String> ids, Object profile) implements InventoryHolder {
        Menu(String mode,String job,SkillTrigger trigger,int page,List<String> ids) { this(mode,job,trigger,page,ids,null); }
        public Inventory getInventory(){return null;}
    }
}
