package cn.kr.apmm;

import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.entity.EntityDamageEvent;
import org.serverct.ersha.api.AttributeAPI;
import org.serverct.ersha.attribute.AttributeHandle;
import org.serverct.ersha.attribute.data.*;
import java.util.*;

final class NativeDamage {
    static AttributeData snapshot(LivingEntity caster,AttributeData live,Map<String,Number[]> values) {
        AttributeData copy=new AttributeData(); copy.setSourceEntity(caster);
        copy.setCentral(new AttributeCentral(copy));
        copy.setVariable(live.getVariable()); copy.setPersistent(live.getPersistent());
        values.forEach((key,range)->copy.getCentral().setForceAttributeValue(key,range[0].doubleValue(),range[1].doubleValue()));
        return copy;
    }
    static boolean apply(LivingEntity caster,LivingEntity target,AttributeData live,Map<String,Number[]> values,String type,boolean pi) {
        return apply(caster,target,live,values,type,pi,1d);
    }
    static boolean apply(LivingEntity caster,LivingEntity target,AttributeData live,Map<String,Number[]> values,String type,boolean pi,double damageMultiplier) {
        if(target.isInvulnerable())return false;
        if(target instanceof org.bukkit.entity.Player player && (player.getGameMode()==org.bukkit.GameMode.CREATIVE||player.getGameMode()==org.bukkit.GameMode.SPECTATOR))return false;
        if(caster instanceof org.bukkit.entity.Player && target instanceof org.bukkit.entity.Player && !target.getWorld().getPVP())return false;
        if(!pi&&target.getNoDamageTicks()>target.getMaximumNoDamageTicks()/2)return false;
        AttributeHandle handle=new AttributeHandle(snapshot(caster,live,values),AttributeAPI.getAttrData(target))
                .noEventInit(0,false,true,true).handleAttackOrDefenseAttribute();
        if(handle.isCancelled())return false;
        double damage=handle.getDamage(caster)*damageMultiplier;
        if(!Double.isFinite(damage)||damage<0)throw new IllegalArgumentException("Invalid AP damage: "+damage);
        var event=new KrDamageAPEvent(caster,target,damage,type,handle);
        Bukkit.getPluginManager().callEvent(event);
        return DamageCommit.apply(event,finalDamage->{
        int oldTicks=target.getNoDamageTicks();
        try {
            if(pi)target.setNoDamageTicks(0);
            target.setLastDamageCause(event);
            // AttributePlus changes health directly. Set Bukkit's killer before the
            // health commit so a lethal hit still produces vanilla XP drops.
            ExperienceCredit.beforeCommit(target,caster);
            DamageFeedback.apply(target,caster,()->AttributeAPI.attackTo(target,caster,finalDamage));
            if(!pi&&!target.isDead())target.setNoDamageTicks(target.getMaximumNoDamageTicks());
            long now=System.currentTimeMillis();live.setLastAttackMillis(now);AttributeAPI.getAttrData(target).setLastDefenseMillis(now);
            double reflection=handle.getDamage(target);
            if(Double.isFinite(reflection)&&reflection>0&&!caster.isDead())DamageFeedback.apply(caster,target,()->AttributeAPI.attackTo(caster,target,reflection));
            handle.sendAttributeMessage();
        } finally { if(pi&&!target.isDead())target.setNoDamageTicks(oldTicks); }
        });
    }
}
