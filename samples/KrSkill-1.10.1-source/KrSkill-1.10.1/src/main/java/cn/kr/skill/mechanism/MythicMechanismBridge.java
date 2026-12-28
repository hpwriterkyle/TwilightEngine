package cn.kr.skill.mechanism;
import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.api.mechanism.*;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.*;
import io.lumine.mythic.api.skills.placeholders.PlaceholderString;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.bukkit.events.*;
import io.lumine.mythic.core.skills.*;
import org.bukkit.Bukkit;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import java.util.*;

final class MythicMechanismBridge implements Listener {
    private final MechanismService engine;
    private final KrSkillPlugin plugin;
    private final Map<Object,UUID> projectiles=new WeakHashMap<>();
    MythicMechanismBridge(MechanismService engine,KrSkillPlugin plugin){this.engine=engine;this.plugin=plugin;}
    @EventHandler public void load(MythicMechanicLoadEvent e){
        String name=e.getMechanicName().toLowerCase(Locale.ROOT);
        if(name.equals("krskillhit")||name.equals("krskilldodge"))e.register(new Callback(e.getContainer().getManager(),e.getConfig().getLine(),e.getConfig(),name.equals("krskilldodge")));
    }
    @EventHandler(priority=EventPriority.MONITOR) public void projectile(MythicProjectileHitEvent e){
        if(e.isCancelled()||e.getEntity()==null||!(e.getEntity().getBukkitEntity() instanceof LivingEntity target))return;
        Runnable work=()->{
            var data=e.getProjectile().getData();CastContext c=engine.fromMetadata(data);if(c==null)return;
            String id=projectiles.computeIfAbsent(e.getProjectile(),ignored->UUID.randomUUID())+":"+engine.tickNow();
            // The onHit callback inherits this identity; an explicit callback does not create a second contact.
            data.getVariables().putString("kr_hit_id",id);engine.hit(c,target,id);
        };
        if(Bukkit.isPrimaryThread())work.run();else plugin.getServer().getScheduler().runTask(plugin,work);
    }
    private final class Callback extends SkillMechanic implements ITargetedEntitySkill {
        private final boolean dodge;
        private final String child;
        private final PlaceholderString hitId;
        Callback(SkillExecutor executor,String line,MythicLineConfig config,boolean dodge){
            super(executor,line,config);this.dodge=dodge;this.child=config.getString("skill","").trim();
            hitId=config.getPlaceholderString("hit-id","");setAsyncSafe(false);
        }
        public SkillResult castAtEntity(SkillMetadata data,AbstractEntity target){
            if(!Bukkit.isPrimaryThread())return SkillResult.ERROR;
            if(!(data.getCaster().getEntity().getBukkitEntity() instanceof Player p)||!(target.getBukkitEntity() instanceof LivingEntity living))return SkillResult.INVALID_TARGET;
            String id=hitId.get(data,target);
            if(id==null||id.isBlank())id=data.getVariables().has("kr_hit_id")?data.getVariables().getString("kr_hit_id"):UUID.randomUUID().toString();
            if(dodge){engine.signal(MechanismTrigger.DODGE,p,living,id);return SkillResult.SUCCESS;}
            CastContext c=engine.fromMetadata(data);if(c==null)return SkillResult.CONDITION_FAILED;
            engine.hit(c,living,id);
            if(!child.isEmpty()){
                var skill=MythicBukkit.inst().getSkillManager().getSkill(child);if(skill.isEmpty())return SkillResult.CONDITION_FAILED;
                SkillMetadata nested=data.deepClone();nested.setEntityTarget(target);String contact=id;
                engine.withinHit(c,contact,()->{skill.get().execute(nested);return true;});
            }
            return SkillResult.SUCCESS;
        }
    }
}
