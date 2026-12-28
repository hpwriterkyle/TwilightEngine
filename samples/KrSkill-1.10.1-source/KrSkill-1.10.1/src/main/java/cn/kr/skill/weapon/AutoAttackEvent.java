package cn.kr.skill.weapon;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
public final class AutoAttackEvent extends Event implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Player player; private final LivingEntity target; private final WeaponDefinition weapon; private boolean cancelled;
    public AutoAttackEvent(Player player, LivingEntity target, WeaponDefinition weapon) { this.player=player; this.target=target; this.weapon=weapon; }
    public Player getPlayer(){return player;} public LivingEntity getTarget(){return target;} public WeaponDefinition getWeapon(){return weapon;}
    public boolean isCancelled(){return cancelled;} public void setCancelled(boolean value){cancelled=value;}
    public HandlerList getHandlers(){return HANDLERS;} public static HandlerList getHandlerList(){return HANDLERS;}
}
