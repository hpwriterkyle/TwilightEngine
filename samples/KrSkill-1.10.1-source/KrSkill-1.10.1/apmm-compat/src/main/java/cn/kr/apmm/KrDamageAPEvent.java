package cn.kr.apmm;

import org.bukkit.entity.LivingEntity;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.serverct.ersha.attribute.AttributeHandle;

/** Shares Bukkit damage handlers so protection plugins can cancel the final hit. */
public final class KrDamageAPEvent extends EntityDamageByEntityEvent {
    private final String type;
    private final AttributeHandle handle;
    @SuppressWarnings("deprecation")
    public KrDamageAPEvent(LivingEntity caster,LivingEntity target,double damage,String type,AttributeHandle handle) {
        this(caster,target,damage,type,handle,org.bukkit.damage.DamageSource.builder(org.bukkit.damage.DamageType.MAGIC).withCausingEntity(caster).withDirectEntity(caster).build());
    }
    KrDamageAPEvent(LivingEntity caster,LivingEntity target,double damage,String type,AttributeHandle handle,org.bukkit.damage.DamageSource source) {
        super(caster,target,DamageCause.CUSTOM,source,damage);this.type=type;this.handle=handle;
    }
    public String getSkillType(){return type;}
    public AttributeHandle getAttributeHandle(){return handle;}
}
