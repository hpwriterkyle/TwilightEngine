package cn.kr.skill.api.mechanism;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import java.util.UUID;
/** Final damage adjustment before the underlying damage provider commits. */
public final class MechanismDamageEvent extends Event implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final LivingEntity attacker, target;
    private final CastContext context;
    private final UUID occurrenceId;
    private double damage;
    private boolean cancelled;
    public MechanismDamageEvent(LivingEntity attacker, LivingEntity target, CastContext context, UUID occurrenceId, double damage) {
        this.attacker=attacker;this.target=target;this.context=context;this.occurrenceId=occurrenceId;setDamage(damage);
    }
    public LivingEntity getAttacker(){return attacker;}
    public LivingEntity getTarget(){return target;}
    public CastContext getContext(){return context;}
    public UUID getOccurrenceId(){return occurrenceId;}
    public double getDamage(){return damage;}
    public void setDamage(double value){if(!Double.isFinite(value)||value<0)throw new IllegalArgumentException("damage must be finite and nonnegative");damage=value;}
    public boolean isCancelled(){return cancelled;}
    public void setCancelled(boolean value){cancelled=value;}
    public HandlerList getHandlers(){return HANDLERS;}
    public static HandlerList getHandlerList(){return HANDLERS;}
}
