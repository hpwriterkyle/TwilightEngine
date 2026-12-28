package cn.kr.skill.model;

import org.bukkit.potion.PotionEffectType;

/** Configuration for an original Bukkit potion/status effect. */
public record PotionEffectDefinition(
        PotionEffectType type,
        int amplifier,
        int durationTicks,
        boolean ambient,
        boolean particles,
        boolean icon
) {
    public PotionEffectDefinition {
        amplifier = Math.max(0, amplifier);
        // The passive service checks once per second, so keep at least two
        // seconds to avoid a gap between refreshes.
        durationTicks = Math.max(40, durationTicks);
    }
}
