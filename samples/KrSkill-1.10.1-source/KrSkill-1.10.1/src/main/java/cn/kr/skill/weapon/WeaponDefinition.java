package cn.kr.skill.weapon;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import cn.kr.skill.model.SkillTrigger;
import org.bukkit.inventory.ItemStack;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public record WeaponDefinition(String id, String mythicSkill, int weight, double baseAttackSpeed,
        Pattern speedPattern, List<String> loreContains, List<String> nameContains,
        List<String> jobs, List<Material> materials, List<String> permissions, BowCharge bowCharge, java.util.Set<String> skillTypes,
        Attack rightAttack) {
    public WeaponDefinition { skillTypes=cn.kr.skill.api.mechanism.SkillTypes.normalize(skillTypes); }
    public WeaponDefinition(String id,String mythicSkill,int weight,double baseAttackSpeed,Pattern speedPattern,List<String> loreContains,List<String> nameContains,
            List<String> jobs,List<Material> materials,List<String> permissions,BowCharge bowCharge,java.util.Set<String> skillTypes) {
        this(id,mythicSkill,weight,baseAttackSpeed,speedPattern,loreContains,nameContains,jobs,materials,permissions,bowCharge,skillTypes,null);
    }
    public WeaponDefinition(String id,String mythicSkill,int weight,double baseAttackSpeed,Pattern speedPattern,List<String> loreContains,List<String> nameContains,
            List<String> jobs,List<Material> materials,List<String> permissions,BowCharge bowCharge){
        this(id,mythicSkill,weight,baseAttackSpeed,speedPattern,loreContains,nameContains,jobs,materials,permissions,bowCharge,java.util.Set.of());
    }
    public record Attack(String mythicSkill, double baseAttackSpeed, BowCharge bowCharge, java.util.Set<String> skillTypes) {
        public Attack {
            if (mythicSkill == null || mythicSkill.isBlank()) throw new IllegalArgumentException("Attack mythic-skill is required");
            if (!Double.isFinite(baseAttackSpeed) || baseAttackSpeed <= 0) throw new IllegalArgumentException("Attack base-attack-speed must be positive");
            skillTypes = cn.kr.skill.api.mechanism.SkillTypes.normalize(skillTypes);
        }
        public long intervalMillis(ItemStack item, Pattern speedPattern) {
            return intervalMillis(item, speedPattern, 1.0);
        }
        public long intervalMillis(ItemStack item, Pattern speedPattern, double bonusMultiplier) {
            double loreMultiplier = speedMultiplier(item, speedPattern);
            if (loreMultiplier <= 0 || bonusMultiplier <= 0) return Long.MAX_VALUE;
            double speed = baseAttackSpeed * loreMultiplier * bonusMultiplier;
            if (speed <= 0) return Long.MAX_VALUE;
            return Math.max(50L, (long) Math.ceil(1000.0 / speed));
        }
        private static double speedMultiplier(ItemStack item, Pattern speedPattern) {
            var meta = item.getItemMeta();
            if (meta != null && meta.hasLore() && meta.getLore() != null) for (String line : meta.getLore()) {
                var matcher = speedPattern.matcher(plain(line));
                if (!matcher.find()) continue;
                try { double value = Double.parseDouble(matcher.group(1)); return Double.isFinite(value) && value >= 0 ? value : 1.0; }
                catch (NumberFormatException ignored) { return 1.0; }
            }
            return 1.0;
        }
    }
    public record BowCharge(boolean enabled, double minSeconds, boolean scaleWithAttackSpeed, boolean allowEarlyRelease) {
        public long requiredTicks(double multiplier) {
            if (multiplier <= 0) return Long.MAX_VALUE;
            double seconds = minSeconds / (scaleWithAttackSpeed ? multiplier : 1.0);
            return Math.max(0, (long) Math.ceil(seconds * 20.0 - 1.0E-9));
        }
    }
    public static String plain(String text) {
        return ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&', text == null ? "" : text));
    }
    public boolean matches(Player player, String jobId) {
        ItemStack item = player.getInventory().getItemInMainHand();
        if (item == null || item.getType() == Material.AIR || item.getType() == Material.CAVE_AIR
                || item.getType() == Material.VOID_AIR) return false;
        if (!materials.isEmpty() && !materials.contains(item.getType())) return false;
        if (!jobs.isEmpty() && jobs.stream().noneMatch(j -> j.equalsIgnoreCase(jobId))) return false;
        if (!permissions.stream().allMatch(player::hasPermission)) return false;
        var meta = item.getItemMeta();
        String name = meta != null && meta.hasDisplayName() ? plain(meta.getDisplayName()) : "";
        List<String> lore = meta != null && meta.hasLore() && meta.getLore() != null
                ? meta.getLore().stream().map(WeaponDefinition::plain).toList() : List.of();
        return nameContains.stream().allMatch(s -> contains(name, s))
                && loreContains.stream().allMatch(s -> lore.stream().anyMatch(line -> contains(line, s)));
    }
    private static boolean contains(String value, String part) {
        return value.toLowerCase(Locale.ROOT).contains(plain(part).toLowerCase(Locale.ROOT));
    }
    public double speedMultiplier(ItemStack item) {
        var meta = item.getItemMeta();
        if (meta != null && meta.hasLore() && meta.getLore() != null) for (String line : meta.getLore()) {
            var matcher = speedPattern.matcher(plain(line));
            if (!matcher.find()) continue;
            try {
                double value = Double.parseDouble(matcher.group(1));
                return Double.isFinite(value) && value >= 0 ? value : 1.0;
            } catch (NumberFormatException ignored) { return 1.0; }
        }
        return 1.0;
    }
    /** Zero multiplier disables attacks. At most one attack per server tick. */
    public long intervalMillis(ItemStack item) {
        double speed = baseAttackSpeed * speedMultiplier(item);
        if (speed <= 0) return Long.MAX_VALUE;
        return Math.max(50L, (long) Math.ceil(1000.0 / speed));
    }
    public Attack leftAttack() { return new Attack(mythicSkill, baseAttackSpeed, bowCharge, skillTypes); }
    public Attack attack(SkillTrigger trigger) {
        return trigger == SkillTrigger.RIGHT || trigger == SkillTrigger.SHIFT_RIGHT ? rightAttack : leftAttack();
    }
    public Attack bowAttack() { return rightAttack == null ? leftAttack() : rightAttack; }
    public long intervalMillis(ItemStack item, Attack attack) { return attack.intervalMillis(item, speedPattern); }
    public long intervalMillis(ItemStack item, Attack attack, double bonusMultiplier) { return attack.intervalMillis(item, speedPattern, bonusMultiplier); }
}
