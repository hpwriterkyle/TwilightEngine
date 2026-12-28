package cn.kr.skill.api.mechanism;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import java.util.UUID;
/** Notification after an action succeeds; HIT means contact, DAMAGE means positive settled damage. */
public final class MechanismEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();
    private final MechanismTrigger trigger;
    private final Player player;
    private final LivingEntity target;
    private final CastContext context;
    private final UUID occurrenceId;
    private final double damage;
    public MechanismEvent(MechanismTrigger trigger, Player player, LivingEntity target, CastContext context, UUID occurrenceId, double damage) {
        this.trigger=trigger; this.player=player; this.target=target; this.context=context; this.occurrenceId=occurrenceId; this.damage=damage;
    }
    public MechanismTrigger getTrigger(){return trigger;}
    public Player getPlayer(){return player;}
    public LivingEntity getTarget(){return target;}
    public CastContext getContext(){return context;}
    public UUID getOccurrenceId(){return occurrenceId;}
    public double getDamage(){return damage;}
    public HandlerList getHandlers(){return HANDLERS;}
    public static HandlerList getHandlerList(){return HANDLERS;}
}
