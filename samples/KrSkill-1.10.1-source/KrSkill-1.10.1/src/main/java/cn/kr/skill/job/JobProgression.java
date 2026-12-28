package cn.kr.skill.job;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.KrRogueGuard;
import cn.kr.skill.data.PlayerSkillData;
import org.bukkit.entity.Player;
import java.util.OptionalDouble;

public final class JobProgression {
    private final KrSkillPlugin plugin;
    public JobProgression(KrSkillPlugin plugin) { this.plugin = plugin; }
    public int maximum() { return Math.max(1, plugin.getConfig().getInt("jobs.leveling.max-level", 10)); }
    public static String identity(JobDefinition job, JobDefinition.Ability skill, boolean ultimate) {
        // Length-prefixed components also support IDs containing punctuation.
        return job.id().length() + ":" + job.id() + ":" + (ultimate ? "ultimate:" : "active:") + skill.id();
    }
    public int level(PlayerSkillData data, JobDefinition job, JobDefinition.Ability skill, boolean ultimate) {
        return Math.max(1, Math.min(maximum(), data.jobSkillLevels().getOrDefault(identity(job, skill, ultimate), skill.level())));
    }
    public int requirement(int next) {
        String path = "jobs.leveling.required-player-levels." + next;
        // Defaults are explicit. A missing threshold fails closed, including after raising the cap.
        return plugin.getConfig().isInt(path) && plugin.getConfig().getInt(path) >= 0 ? plugin.getConfig().getInt(path) : -1;
    }
    public OptionalDouble playerLevel(Player player) {
        String token = plugin.getConfig().getString("jobs.leveling.player-level-placeholder", "").trim();
        if (token.isEmpty()) return OptionalDouble.empty();
        return number(plugin.jobs().resolvePlaceholder(player, token));
    }
    public static OptionalDouble number(String text) {
        try { double value = Double.parseDouble(org.bukkit.ChatColor.stripColor(text).trim());
            return Double.isFinite(value) && value >= 0 ? OptionalDouble.of(value) : OptionalDouble.empty();
        } catch (RuntimeException ex) { return OptionalDouble.empty(); }
    }
    public double placeholder(Player player, String token) {
        String resolved = plugin.jobs().resolvePlaceholder(player, token);
        try { double value = Double.parseDouble(org.bukkit.ChatColor.stripColor(resolved).trim());
            if (!Double.isFinite(value)) throw new NumberFormatException(); return value;
        } catch (RuntimeException ex) { throw new IllegalArgumentException("Invalid numeric placeholder " + token); }
    }
    public String problem(Player player, JobDefinition job, JobDefinition.Ability skill, boolean ultimate) {
        if (KrRogueGuard.blocked(player) || !player.hasPermission("krskill.use")) return "当前无法操作职业技能";
        var data = plugin.data().get(player.getUniqueId());
        if (!job.id().equals(data.jobId())) return "请先选择该职业";
        int level = level(data, job, skill, ultimate);
        if (level >= maximum()) return "技能已满级";
        int required = requirement(level + 1);
        if (required < 0) return "管理员尚未配置该级升级门槛";
        var own = playerLevel(player);
        if (own.isEmpty()) return "玩家等级未配置或读取失败，请联系管理员";
        if (own.getAsDouble() < required) return "需要玩家等级 " + required;
        if (data.skillPoints() < 1) return "技能点不足";
        return "";
    }
    /** Called only on the server thread. A mutation consumes one point and advances one level together. */
    public String upgrade(Player player, JobDefinition job, JobDefinition.Ability skill, boolean ultimate) {
        if (plugin.gems() != null) return "职业技能请使用高等级技能宝石升级";
        String problem = problem(player, job, skill, ultimate);
        if (!problem.isEmpty()) return problem;
        var data = plugin.data().get(player.getUniqueId());
        data.jobSkillLevels().put(identity(job, skill, ultimate), level(data, job, skill, ultimate) + 1);
        data.skillPoints(data.skillPoints() - 1);
        plugin.data().save(player.getUniqueId());
        return "";
    }
}
