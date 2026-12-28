package cn.kr.skill.combat;

import cn.kr.skill.KrSkillPlugin;
import org.bukkit.entity.Player;
import org.bukkit.event.*;

/** The event's TabooLib superclass is provided dynamically by AP at runtime. */
public final class AttributeShieldListener implements Listener {
    private final CombatService combat;
    public AttributeShieldListener(CombatService combat) { this.combat = combat; }
    public void register(KrSkillPlugin plugin) {
        try {
            var type = Class.forName("org.serverct.ersha.api.event.AttrShieldBlockEvent").asSubclass(Event.class);
            var entity = type.getMethod("getEntity");
            var damage = type.getMethod("getDamage");
            var offset = type.getMethod("setOffset", double.class);
            plugin.getServer().getPluginManager().registerEvent(type, this, EventPriority.HIGHEST, (listener, event) -> {
                try {
                    if (!combat.enabled() || !(entity.invoke(event) instanceof Player player)) return;
                    ShieldTier tier = combat.preview(player, ((Number) damage.invoke(event)).doubleValue());
                    offset.invoke(event, tier == null ? 0 : (1 - tier.damageTaken()) * 100);
                } catch (ReflectiveOperationException ex) { throw new EventException(ex); }
            }, plugin, true);
        } catch (ReflectiveOperationException ex) {
            plugin.getLogger().warning("AP shield event is unavailable; Bukkit shield settlement remains active: " + ex.getMessage());
        }
    }
}
