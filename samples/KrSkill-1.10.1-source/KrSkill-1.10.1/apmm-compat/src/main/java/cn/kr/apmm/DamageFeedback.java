package cn.kr.apmm;

import org.bukkit.entity.LivingEntity;

/** Native AP health commits need the modern hurt animation in addition to health synchronization. */
final class DamageFeedback {
    private DamageFeedback() { }

    static void apply(LivingEntity target, LivingEntity attacker, Runnable damage) {
        double before = target.getHealth();
        damage.run();
        if (target.isDead()) return; // Lethal commits already enter the death animation.
        double after = target.getHealth();
        if (Double.isFinite(before) && Double.isFinite(after) && after < before) {
            var origin = target.getLocation();
            var source = attacker.getLocation();
            double dx = source.getX() - origin.getX(), dz = source.getZ() - origin.getZ();
            float yaw = (float) ((Math.toDegrees(Math.atan2(-dx, dz)) - origin.getYaw() + 360) % 360);
            target.playHurtAnimation(yaw);
        }
    }
}
