package cn.kr.skill.combat;

import io.lumine.mythic.bukkit.MythicBukkit;
import org.bukkit.entity.Player;

/** Keeps the caster and target as the rolling player. */
interface RollSkillBridge {
    boolean exists(String skill);
    boolean cast(Player player, String skill);
    static RollSkillBridge mythic() {
        return new RollSkillBridge() {
            public boolean exists(String skill) { return MythicBukkit.inst().getSkillManager().getSkill(skill).isPresent(); }
            public boolean cast(Player player, String skill) {
                return MythicBukkit.inst().getAPIHelper().castSkill(player, skill, player.getLocation(),
                        java.util.List.of(player), java.util.List.of(player.getLocation()), 1.0F);
            }
        };
    }
}
