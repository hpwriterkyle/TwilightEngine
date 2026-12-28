package cn.kr.skill.combat;

/** Thresholds include their upper boundary. Damage is measured before shield reduction. */
public record ShieldTier(int cost, double damageTaken, boolean breaksShield) {
    public static ShieldTier forDamage(double damage, double maxHealth) {
        if (!Double.isFinite(damage) || damage <= 0 || !Double.isFinite(maxHealth) || maxHealth <= 0)
            throw new IllegalArgumentException("Invalid shield damage or maximum health");
        double ratio = damage / maxHealth;
        if (ratio <= 0.10) return new ShieldTier(20, 0, false);
        if (ratio <= 0.50) return new ShieldTier(45, 0.10, false);
        if (ratio <= 0.75) return new ShieldTier(60, 0.25, false);
        return new ShieldTier(100, 0.45, true);
    }
}
