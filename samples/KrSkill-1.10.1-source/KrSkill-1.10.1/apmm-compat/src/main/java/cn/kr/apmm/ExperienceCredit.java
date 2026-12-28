package cn.kr.apmm;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import java.lang.reflect.Method;

/**
 * Keeps Bukkit's vanilla kill/experience credit when AP commits health directly.
 * AttributePlus attackTo does not receive Bukkit's normal EntityHuman damage path,
 * so the server cannot infer the player killer from the custom event alone.
 */
final class ExperienceCredit {
    private ExperienceCredit() { }

    static Player playerOwner(LivingEntity attacker) {
        if (attacker instanceof Player player) return player;
        if (attacker instanceof Tameable tameable && tameable.getOwner() instanceof Player player) return player;
        return null;
    }

    static void beforeCommit(LivingEntity target, LivingEntity attacker) {
        Player player = playerOwner(attacker);
        if (player == null || target == player || target.isDead()) return;
        // setKiller is a Paper API method and is intentionally called through
        // reflection so the jar still links against the supplied Spigot API.
        try {
            Method method;
            try {
                method = target.getClass().getMethod("setKiller", Player.class);
            } catch (NoSuchMethodException ignored) {
                method = LivingEntity.class.getMethod("setKiller", Player.class);
            }
            method.invoke(target, player);
        } catch (ReflectiveOperationException ignored) {
            // On non-Paper servers the vanilla API has no setter. Damage remains
            // valid; only Paper's automatic player XP credit is unavailable.
        }
    }
}
