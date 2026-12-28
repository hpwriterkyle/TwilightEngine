package cn.kr.skill.weapon;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.KrRogueGuard;
import cn.kr.skill.model.SkillTrigger;
import io.lumine.mythic.bukkit.MythicBukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.LivingEntity;
import java.io.File;
import java.nio.file.Files;
import java.util.*;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;

/** Weighted weapon attacks are independent of learned skills, mana and skill CDR. */
public final class WeaponService {
    public static final String DEFAULT_SPEED_PATTERN = "攻击速度\\s*[:：]\\s*([+-]?(?:[0-9]+(?:\\.[0-9]+)?|\\.[0-9]+))";
    private final KrSkillPlugin plugin;
    private final LongSupplier clock;
    private final AttackSpeedBonus attackSpeedBonus;
    private final List<WeaponDefinition> definitions = new ArrayList<>();
    private final Map<UUID, Map<String, Long>> nextAttack = new HashMap<>();
    private final Set<UUID> casting = new HashSet<>();

    public WeaponService(KrSkillPlugin plugin) { this(plugin, () -> System.nanoTime() / 1_000_000L); }
    WeaponService(KrSkillPlugin plugin, LongSupplier clock) { this.plugin = plugin; this.clock = clock; this.attackSpeedBonus = new AttackSpeedBonus(plugin); reload(); }

    public void reload() {
        definitions.clear(); // Preserve cooldowns across reloads and weapon changes.
        File root = new File(plugin.getDataFolder(), "Weapon");
        if (!root.exists()) root.mkdirs();
        try (var files = Files.walk(root.toPath())) {
            for (var path : files.filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".yml") || p.toString().endsWith(".yaml")).sorted().toList()) {
                try {
                    var yaml = new YamlConfiguration(); yaml.load(path.toFile());
                    var section = yaml.getConfigurationSection("weapons");
                    if (section == null) throw new IllegalArgumentException("Missing weapons section");
                    for (String id : section.getKeys(false)) {
                        try {
                            var entry = section.getConfigurationSection(id);
                            if (entry == null) throw new IllegalArgumentException("Expected configuration section");
                            if (entry.getBoolean("enabled", true)) definitions.add(parse(id, entry));
                        } catch (Exception ex) { warn(path + ":" + id, ex); }
                    }
                } catch (Exception ex) { warn(path.toString(), ex); }
            }
        } catch (Exception ex) { warn(root.toString(), ex); }
        // Stable sort: equal weights retain file path / YAML declaration order.
        definitions.sort(Comparator.comparingInt(WeaponDefinition::weight).reversed());
        plugin.getLogger().info("Loaded " + definitions.size() + " weapon attack definitions.");
    }
    private void warn(String entry, Exception ex) { plugin.getLogger().warning("Invalid Weapon " + entry + ": " + ex.getMessage()); }
    static WeaponDefinition parse(String id, ConfigurationSection entry) {
        ConfigurationSection left = child(entry, "left-click", "left-attack", "left");
        ConfigurationSection right = child(entry, "right-click", "right-attack", "right");
        String skill = entry.getString("mythic-skill", left == null ? "" : left.getString("mythic-skill", "")).trim();
        double speed = entry.getDouble("base-attack-speed", left == null ? 1.0 : left.getDouble("base-attack-speed", 1.0));
        if (skill.isEmpty() || !Double.isFinite(speed) || speed <= 0) throw new IllegalArgumentException("mythic-skill and positive base-attack-speed required");
        Pattern pattern = Pattern.compile(entry.getString("attack-speed-pattern", DEFAULT_SPEED_PATTERN));
        if (pattern.matcher("").groupCount() < 1) throw new IllegalArgumentException("attack-speed-pattern needs capture group 1");
        var conditions = entry.getConfigurationSection("conditions");
        Set<String> supported = Set.of("lore-contains", "name-contains", "jobs", "materials", "permissions");
        if (conditions == null || conditions.getKeys(false).isEmpty()) throw new IllegalArgumentException("At least one condition required");
        for (String key : conditions.getKeys(false)) {
            if (!supported.contains(key)) throw new IllegalArgumentException("Unknown condition: " + key);
            if (!(conditions.get(key) instanceof String) && !conditions.isList(key)) throw new IllegalArgumentException("Condition must be text or list: " + key);
        }
        var lore = values(conditions, "lore-contains"); var names = values(conditions, "name-contains");
        var jobs = values(conditions, "jobs"); var permissions = values(conditions, "permissions");
        var materials = values(conditions, "materials").stream().map(s -> Material.valueOf(s.toUpperCase(Locale.ROOT))).toList();
        if (lore.isEmpty() && names.isEmpty() && jobs.isEmpty() && permissions.isEmpty() && materials.isEmpty()) throw new IllegalArgumentException("At least one nonempty condition required");
        var commonTypes = cn.kr.skill.api.mechanism.SkillTypes.normalize(entry.getStringList("skill-types"));
        var bowCharge = bowCharge(entry, left);
        WeaponDefinition.Attack rightAttack = right == null ? null : attack(right, entry, pattern, commonTypes, bowCharge);
        return new WeaponDefinition(id, skill, entry.getInt("weight", 1), speed, pattern, lore, names, jobs, materials, permissions, bowCharge, commonTypes, rightAttack);
    }
    private static ConfigurationSection child(ConfigurationSection entry, String... names) {
        for (String name : names) { var section = entry.getConfigurationSection(name); if (section != null) return section; }
        return null;
    }
    private static WeaponDefinition.Attack attack(ConfigurationSection section, ConfigurationSection root, Pattern pattern,
            java.util.Set<String> commonTypes, WeaponDefinition.BowCharge rootCharge) {
        String skill = section.getString("mythic-skill", "").trim();
        if (skill.isEmpty()) throw new IllegalArgumentException("right-click mythic-skill is required");
        double speed = section.getDouble("base-attack-speed", root.getDouble("base-attack-speed", 1.0));
        var charge = bowCharge(root, section);
        var types = section.contains("skill-types") ? cn.kr.skill.api.mechanism.SkillTypes.normalize(section.getStringList("skill-types")) : commonTypes;
        return new WeaponDefinition.Attack(skill, speed, charge, types);
    }
    private static WeaponDefinition.BowCharge bowCharge(ConfigurationSection root, ConfigurationSection override) {
        String prefix = "bow-charge.";
        double seconds = override != null && override.contains(prefix + "min-seconds") ? override.getDouble(prefix + "min-seconds") : root.getDouble(prefix + "min-seconds", 0.4);
        boolean enabled = override != null && override.contains(prefix + "enabled") ? override.getBoolean(prefix + "enabled") : root.getBoolean(prefix + "enabled", false);
        boolean scale = override != null && override.contains(prefix + "scale-with-attack-speed") ? override.getBoolean(prefix + "scale-with-attack-speed") : root.getBoolean(prefix + "scale-with-attack-speed", true);
        boolean early = override != null && override.contains(prefix + "allow-early-release") ? override.getBoolean(prefix + "allow-early-release") : root.getBoolean(prefix + "allow-early-release", false);
        if (!Double.isFinite(seconds) || seconds < 0) throw new IllegalArgumentException("bow-charge.min-seconds must be finite and nonnegative");
        return new WeaponDefinition.BowCharge(enabled, seconds, scale, early);
    }
    private static List<String> values(ConfigurationSection section, String key) {
        if (!section.contains(key)) return List.of();
        List<String> values = section.isList(key) ? section.getStringList(key) : List.of(section.getString(key, ""));
        if (values.stream().anyMatch(String::isBlank)) throw new IllegalArgumentException("Blank condition: " + key);
        return List.copyOf(values);
    }
    public Optional<WeaponDefinition> match(Player player) {
        if (plugin.basicAttacks() != null) {
            var replacement = plugin.basicAttacks().match(player);
            if (replacement.isPresent()) return replacement;
        }
        String job = plugin.data().get(player.getUniqueId()).jobId();
        return definitions.stream().filter(d -> d.matches(player, job)).findFirst();
    }
    public boolean isCasting(Player player) { return casting.contains(player.getUniqueId()); }
    public boolean attackReady(Player player) {
        var weapon = match(player).orElse(null);
        return weapon != null && weapon.intervalMillis(player.getInventory().getItemInMainHand(), weapon.leftAttack(), attackSpeedBonus.multiplier(player)) != Long.MAX_VALUE
                && nextAttack.getOrDefault(player.getUniqueId(), Map.of()).getOrDefault("left", Long.MIN_VALUE) <= clock.getAsLong();
    }
    public boolean autoAttack(Player player, LivingEntity target) {
        var weapon = match(player).orElse(null);
        if (weapon == null) return false;
        var event = new AutoAttackEvent(player, target, weapon);
        plugin.getServer().getPluginManager().callEvent(event);
        return !event.isCancelled() && castAttack(player, weapon);
    }
    public boolean isChargedBow(Player player, WeaponDefinition weapon) {
        return isChargedBow(player, weapon, weapon.bowAttack());
    }
    private boolean isChargedBow(Player player, WeaponDefinition weapon, WeaponDefinition.Attack attack) {
        return attack != null && attack.bowCharge().enabled() && player.getInventory().getItemInMainHand().getType() == Material.BOW;
    }
    /** Matching charged bows reserve both mouse bindings until bow release. */
    public boolean trigger(Player player, SkillTrigger trigger) {
        boolean left = trigger == SkillTrigger.LEFT || trigger == SkillTrigger.SHIFT_LEFT;
        boolean right = trigger == SkillTrigger.RIGHT || trigger == SkillTrigger.SHIFT_RIGHT;
        if (!left && !right) return false;
        var weapon = match(player).orElse(null);
        if (weapon == null) return false;
        var attack = weapon.attack(trigger);
        if (attack == null) return left ? false : isChargedBow(player, weapon, weapon.leftAttack());
        if (isChargedBow(player, weapon, attack)) return true;
        return castAttack(player, weapon, attack, right && weapon.rightAttack() != null ? "right" : "left");
    }
    /** Called only for a cancelled main-hand BOW shot; reads the live vanilla use timer. */
    public boolean releaseBow(Player player, WeaponDefinition weapon) {
        var attack = weapon.bowAttack();
        if (!isChargedBow(player, weapon, attack)) return false;
        var item = player.getInventory().getItemInMainHand();
        var using = player.getItemInUse();
        if (using == null || using.getType() != Material.BOW || !using.isSimilar(item)) return false;
        // BOW uses 72000 ticks. During EntityShootBowEvent the use timer is
        // still active; unlike event force, it keeps counting after full draw.
        int remaining = player.getItemInUseTicks();
        if (remaining < 0 || remaining > 72000) return false;
        double multiplier = weapon.speedMultiplier(item) * attackSpeedBonus.multiplier(player);
        if (multiplier <= 0) return false;
        long required = attack.bowCharge().requiredTicks(multiplier);
        if (!attack.bowCharge().allowEarlyRelease() && 72000L - remaining < required) return false;
        return castAttack(player, weapon, attack, weapon.rightAttack() == null ? "left" : "right");
    }
    private boolean castAttack(Player player, WeaponDefinition weapon) {
        return castAttack(player, weapon, weapon.leftAttack(), "left");
    }
    private boolean castAttack(Player player, WeaponDefinition weapon, WeaponDefinition.Attack attack, String attackKey) {
        if ((plugin.jobs() != null && plugin.jobs().isCasting(player))
                || (plugin.caster() != null && plugin.caster().isCasting(player))) return true;
        UUID id = player.getUniqueId();
        if (KrRogueGuard.blocked(player) || player.isDead() || player.getGameMode() == GameMode.SPECTATOR || casting.contains(id)) return true;
        long now = clock.getAsLong();
        var cooldowns = nextAttack.computeIfAbsent(id, ignored -> new HashMap<>());
        if (cooldowns.getOrDefault(attackKey, Long.MIN_VALUE) > now) return true;
        long interval = weapon.intervalMillis(player.getInventory().getItemInMainHand(), attack, attackSpeedBonus.multiplier(player));
        if (interval == Long.MAX_VALUE) return true;
        cooldowns.put(attackKey, now > Long.MAX_VALUE - interval ? Long.MAX_VALUE : now + interval);
        casting.add(id);
        try {
            boolean success = (plugin.mechanisms() == null ? MythicBukkit.inst().getAPIHelper().castSkill(player, attack.mythicSkill(), player.getLocation(), 1.0F)
                    : plugin.mechanisms().cast(player, weapon.id(), attack.mythicSkill(), "WEAPON", weapon.id(), attack.skillTypes(), null));
            if (success && plugin.passives() != null) plugin.passives().onWeaponAttack(player);
            if (!success)
                plugin.getLogger().warning("Weapon " + weapon.id() + " could not cast MM skill " + weapon.mythicSkill());
        } catch (RuntimeException ex) { warn(weapon.id(), ex); }
        finally { casting.remove(id); }
        return true;
    }
    public void resetCooldown(UUID id) { nextAttack.remove(id); }
    public void forget(UUID id) { nextAttack.remove(id); casting.remove(id); }
}
