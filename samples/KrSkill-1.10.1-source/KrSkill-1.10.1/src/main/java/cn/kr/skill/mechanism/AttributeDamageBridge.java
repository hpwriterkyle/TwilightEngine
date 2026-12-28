package cn.kr.skill.mechanism;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.api.mechanism.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.serverct.ersha.api.AttributeAPI;
import org.serverct.ersha.attribute.AttributeHandle;
import org.serverct.ersha.api.component.SubAttribute;
import java.util.*;
import java.lang.reflect.*;

/** AP proxy events share a handler list. Always check event type and thread before reading it. */
final class AttributeDamageBridge implements Listener {
    private record Frame(UUID occurrence,boolean bukkit,CastContext context,List<MechanismService.Bound> crits) {}
    private final MechanismService engine;
    private final KrSkillPlugin plugin;
    private final Set<AttributeHandle> critUsed=Collections.newSetFromMap(new WeakHashMap<>());
    private final Map<AttributeHandle,Frame> frames=new WeakHashMap<>();
    AttributeDamageBridge(MechanismService engine,KrSkillPlugin plugin){this.engine=engine;this.plugin=plugin;}
    private interface Handler { void accept(Event event) throws ReflectiveOperationException; }
    private void hook(String name,EventPriority priority,Handler handler) throws ReflectiveOperationException {
        Class<? extends Event> type=Class.forName(name).asSubclass(Event.class);
        plugin.getServer().getPluginManager().registerEvent(type,this,priority,(listener,event)->{
            if(!type.isInstance(event))return;
            if(!Bukkit.isPrimaryThread()){engine.warn("AP sent asynchronous combat events; skipped to protect Bukkit state");return;}
            try{handler.accept(event);}catch(ReflectiveOperationException ex){throw new EventException(ex);}
        },plugin,false);
    }
    void register(){try{
        String base="org.serverct.ersha.api.event.";
        hook(base+"AttrEntityDamageBeforeEvent",EventPriority.HIGHEST,e->{var handle=(AttributeHandle)e.getClass().getMethod("getHandle").invoke(e);forceCrit(handle,frame(handle));});
        hook(base+"attribute.AttrAttributeTriggerEvent$After",EventPriority.MONITOR,e->{
            var handle=(AttributeHandle)e.getClass().getMethod("getAttributeHandle").invoke(e);
            var attr=(SubAttribute)e.getClass().getMethod("getSubAttribute").invoke(e);
            if(attr.getPlaceholder().equals("crit")&&attr.trigger)critUsed.add(handle);
            if(attr.getPlaceholder().equals("dodge")&&attr.trigger&&handle.isCancelled()&&handle.getEntity() instanceof Player p){
                Frame frame=frame(handle);engine.signal(MechanismTrigger.DODGE,p,handle.getAttackerOrKiller(),frame.occurrence().toString());
            }
        });
        hook(base+"AttrEntityAttackEvent",EventPriority.HIGHEST,e->{
            AttributeHandle handle=(AttributeHandle)e.getClass().getMethod("getAttributeHandle").invoke(e);Frame frame=frame(handle);
            if(!critUsed.remove(handle))engine.discard(frame.occurrence());
            if(frame.bukkit())return;
            if(handle.isCancelled()||e instanceof Cancellable cancelled&&cancelled.isCancelled()){engine.discard(frame.occurrence());return;}
            LivingEntity attacker=handle.getAttackerOrKiller(),target=handle.getEntity();double before=target.getHealth();
            var prepared=engine.prepareDamage(attacker,target,frame.context(),frame.occurrence(),handle.getDamage(attacker));
            handle.setDamage(attacker,prepared.isCancelled()?0:prepared.getDamage());
            if(prepared.isCancelled())handle.setCancelled(true);
            // Native AP commits after this event returns; flush at the enclosing synchronous skill boundary.
            if(prepared.getDamage()>0&&!prepared.isCancelled()){
                engine.nativeCredit(attacker,target,frame.context(),frame.occurrence());
                engine.afterScope(frame.context(),()->{
                    try { if(handle.isCancelled()||e instanceof Cancellable cancelled&&cancelled.isCancelled()||target.getHealth()>=before){engine.discard(frame.occurrence());return;}
                    engine.settleDamage(attacker,target,frame.context(),frame.occurrence(),Math.min(prepared.getDamage(),before-target.getHealth()));
                    } finally { engine.finishNative(target); }
                });
            }else engine.discard(frame.occurrence());
        });
    }catch(ReflectiveOperationException|LinkageError ex){engine.warn("AP mechanism bridge unavailable: "+ex.getMessage());}}
    private Frame frame(AttributeHandle handle){
        Frame old=frames.get(handle);if(old!=null)return old;
        UUID parent=engine.linkBukkit(handle.getAttackerOrKiller(),handle.getEntity());
        CastContext context=parent==null?engine.active():engine.bukkitContext(parent);if(context!=null&&!context.playerId().equals(handle.getAttackerOrKiller().getUniqueId()))context=null;
        List<MechanismService.Bound> crits=handle.getAttackerOrKiller() instanceof Player p?engine.critical(p,handle.getEntity(),context):List.of();
        Frame frame=new Frame(parent==null?UUID.randomUUID():parent,parent!=null,context,crits);frames.put(handle,frame);return frame;
    }
    private void forceCrit(AttributeHandle handle,Frame frame){
        if(frame.crits().isEmpty()||handle.isCancelled())return;
        var config=frame.crits().getFirst().rule().parameters();
        String crit=canonical(config.critAttribute()),resist=canonical(config.critResistAttribute()),dodge=canonical(config.critDodgeAttribute());
        if(crit==null||resist==null||dodge==null){engine.warn("Forced crit attribute mapping missing; check crit-attribute, crit-resist-attribute and crit-dodge-attribute");return;}
        var attacker=handle.getAttributeData().get(handle.getAttackerOrKiller().getUniqueId());
        var defender=handle.getAttributeData().get(handle.getEntity().getUniqueId());
        if(attacker==null||defender==null)return;
        double[] offsets=CriticalOffsets.force(attacker.getAttributeValue(crit),defender.getAttributeValue(resist),defender.getAttributeValue(dodge));
        if(!engine.reserveCrit(frame.occurrence(),handle.getAttackerOrKiller().getUniqueId(),frame.crits()))return;
        // AP temp attributes are ADDITIVE and indexed by the default name, not the server display name.
        // Install before AP builds its filtered attribute list so zero-base crit is included too.
        handle.updateTempAttributeValue(handle.getAttackerOrKiller(),defaultName(crit),offsets[0],true);
        handle.updateTempAttributeValue(handle.getEntity(),defaultName(resist),offsets[1],true);
        handle.updateTempAttributeValue(handle.getEntity(),defaultName(dodge),offsets[2],true);
    }
    private static String defaultName(String server){String value=AttributeAPI.getDefaultAttributeName(server);return value==null?server:value;}
    private static String canonical(String name){if(AttributeAPI.allServerKey().contains(name))return name;return AttributeAPI.getServerAttributeName(name);}
}
