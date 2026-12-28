package cn.kr.apmm;

import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.*;
import io.lumine.mythic.api.skills.placeholders.PlaceholderString;
import io.lumine.mythic.bukkit.events.MythicMechanicLoadEvent;
import io.lumine.mythic.core.skills.*;
import org.bukkit.Bukkit;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.plugin.java.JavaPlugin;
import org.serverct.ersha.api.AttributeAPI;
import java.util.*;

public final class KrDamageAP extends JavaPlugin implements Listener {
    private int depth;
    private java.util.function.BiFunction<SkillMetadata, LivingEntity, List<String>> supportProvider;
    /** Registered by KrSkill; provider returns an immutable, per-cast lore snapshot. */
    public void setSupportProvider(java.util.function.BiFunction<SkillMetadata, LivingEntity, List<String>> provider) { supportProvider = provider; }
    @Override public void onEnable() {
        saveDefaultConfig(); getServer().getPluginManager().registerEvents(this,this);
        getLogger().info("Registered krdamageap / krdap (MythicMobs 5.13, AttributePlus 3.3.3.5)");
    }
    @EventHandler public void load(MythicMechanicLoadEvent event) {
        String name=event.getMechanicName().toLowerCase(Locale.ROOT);
        if(!name.equals("krdamageap")&&!name.equals("krdap"))return;
        try { event.register(new Damage(event.getContainer().getManager(),event.getConfig().getLine(),event.getConfig())); }
        catch(RuntimeException ex){getLogger().severe("Invalid KrDamageAP: "+ex.getMessage()+" | "+event.getConfig().getLine());}
    }
    final class Damage extends SkillMechanic implements ITargetedEntitySkill {
        private final Map<String,String> factors,additions;
        private final ThreadLocal<org.serverct.ersha.attribute.data.AttributeData> attackAttributes = new ThreadLocal<>();
        private final boolean basic,ignoreImmunity,debug;
        private final String multiplier,type,line,flags;
        private final Map<String,String> flagAttributes;
        Damage(SkillExecutor executor,String line,MythicLineConfig config) {
            super(executor,line,config); this.line=line; setAsyncSafe(false);
            // Shared mechanic parameters belong to MythicMobs (parsed by super),
            // including delay, repeat, cooldown, conditions, targeters and future additions.
            basic=config.getBoolean(new String[]{"basic","b"},true);
            ignoreImmunity=config.getBoolean(new String[]{"pi","preventimmunity"},false);
            debug=config.getBoolean("debug",KrDamageAP.this.getConfig().getBoolean("debug"));
            type=config.getString(new String[]{"type","t"},"spell");
            flags=config.getString("flags","");
            flagAttributes=DamageFlags.read(KrDamageAP.this.getConfig());
            multiplier=config.getString(new String[]{"bam","baseattributemultiple"},"1");
            factors=Formulas.attributes(config.getString(new String[]{"baml","baseattributemultiplelist"},null));
            additions=Formulas.attributes(config.getString(new String[]{"al","attributelist"},null));
        }
        private String resolve(String token,SkillMetadata meta,AbstractEntity target) {
            String value;
            if(token.startsWith("<skill.var.")&&token.endsWith(">")) {
                String key=token.substring(11,token.length()-1);
                var variable=meta.getVariables().get(key);
                if(variable==null)throw new IllegalArgumentException("Missing skill variable: "+key);
                value=String.valueOf(variable.get());
            } else if(token.startsWith("%")) {
                if(!Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI"))throw new IllegalArgumentException("PlaceholderAPI is required for "+token);
                if(!(meta.getCaster().getEntity().getBukkitEntity() instanceof Player player))throw new IllegalArgumentException("PAPI requires a player caster: "+token);
                value=me.clip.placeholderapi.PlaceholderAPI.setPlaceholders(player,token);
            } else if(token.matches("<(caster|target|trigger)\\.ap3?\\..+\\.(min|max|random)>")) {
                String body=token.substring(1,token.length()-1);int first=body.indexOf('.'),second=body.indexOf('.',first+1),last=body.lastIndexOf('.');
                var entity=switch(body.substring(0,first)){case "caster"->meta.getCaster().getEntity();case "trigger"->meta.getTrigger();default->target;};
                if(entity==null||!(entity.getBukkitEntity() instanceof LivingEntity living))throw new IllegalArgumentException("AP placeholder requires a living entity: "+token);
                var ap=body.startsWith("caster.") && attackAttributes.get()!=null ? attackAttributes.get() : AttributeAPI.getAttrData(living);String attribute=canonical(body.substring(second+1,last));
                value=switch(body.substring(last+1)){case "min"->ap.getAttributeValue(attribute)[0].toString();case "max"->ap.getAttributeValue(attribute)[1].toString();default->ap.getRandomValue(attribute).toString();};
            } else value=PlaceholderString.of(token).get(meta,target);
            if(debug)getLogger().info(token+" -> "+value);
            return value;
        }
        private double eval(String formula,SkillMetadata meta,AbstractEntity target) {
            double value=Formulas.evaluate(formula,token->resolve(token,meta,target));
            if(debug)getLogger().info("Formula: "+formula+" = "+value);
            return value;
        }
        private Map<String,Double> evaluate(Map<String,String> expressions,SkillMetadata meta,AbstractEntity target) {
            Map<String,Double> values=new LinkedHashMap<>();
            expressions.forEach((key,formula)->values.put(canonical(key),eval(formula,meta,target)));
            return values;
        }
        private double flagMultiplier(org.serverct.ersha.attribute.data.AttributeData live) {
            double result=DamageFlags.multiplier(flags,flagAttributes,attribute -> {
                try {
                    String resolved=canonical(attribute);
                    return live.getRandomValue(resolved).doubleValue();
                } catch (RuntimeException ex) {
                    if(debug)getLogger().warning("Ignoring unavailable damage flag attribute: "+attribute);
                    return 0d;
                }
            });
            if(debug&&!flags.isBlank())getLogger().info("Damage flags: "+flags+" -> x"+result);
            return result;
        }
        public SkillResult castAtEntity(SkillMetadata meta,AbstractEntity abstractTarget) {
            if(!Bukkit.isPrimaryThread())return SkillResult.ERROR;
            if(!(meta.getCaster().getEntity().getBukkitEntity() instanceof LivingEntity caster)
                    || !(abstractTarget.getBukkitEntity() instanceof LivingEntity target))return SkillResult.INVALID_TARGET;
            if(caster.equals(target)||caster.isDead()||target.isDead()||!target.isValid())return SkillResult.INVALID_TARGET;
            if(depth>=Math.max(1,KrDamageAP.this.getConfig().getInt("max-depth",8))) {
                getLogger().warning("KrDamageAP recursion limit exceeded: "+line);return SkillResult.ERROR;
            }
            depth++;
            var previousAttributes = attackAttributes.get();
            attackAttributes.remove();
            try {
                var live=AttributeAPI.getAttrData(caster);
                Map<String,Number[]> baseline=new LinkedHashMap<>();
                for(String key:AttributeAPI.allServerKey())baseline.put(key,live.getAttributeValue(key).clone());
                List<String> supports = supportProvider == null ? List.of() : supportProvider.apply(meta, caster);
                Set<String> excluded = basic ? Set.of() : excludedBaseDamage();
                if (!supports.isEmpty()) {
                    var formulaAttributes = SupportAttributes.combine(caster, baseline, Set.of(), supports);
                    attackAttributes.set(formulaAttributes);
                    var combined = excluded.isEmpty() ? formulaAttributes : SupportAttributes.combine(caster, baseline, excluded, supports);
                    baseline.clear();
                    for (String key : AttributeAPI.allServerKey()) baseline.put(key, combined.getAttributeValue(key).clone());
                    excluded = Set.of();
                }
                var values=Formulas.compose(baseline,excluded,eval(multiplier,meta,abstractTarget),evaluate(factors,meta,abstractTarget),evaluate(additions,meta,abstractTarget));
                if(debug)values.forEach((key,range)->{if(range[0].doubleValue()!=0||range[1].doubleValue()!=0)getLogger().info("Attack attribute: "+key+" = "+Arrays.toString(range));});
                return NativeDamage.apply(caster,target,live,values,PlaceholderString.of(type).get(meta,abstractTarget),ignoreImmunity,flagMultiplier(live))
                        ?SkillResult.SUCCESS:SkillResult.CONDITION_FAILED;
            } catch(RuntimeException|LinkageError ex) {
                getLogger().log(java.util.logging.Level.WARNING,"KrDamageAP failed: "+line,ex);return SkillResult.ERROR;
            } finally { if (previousAttributes == null) attackAttributes.remove(); else attackAttributes.set(previousAttributes); depth--; }
        }
    }
    private Set<String> excludedBaseDamage() {
        Set<String> excluded=new HashSet<>();
        for(String configured:getConfig().isSet("basic-excluded-attributes")
                ?getConfig().getStringList("basic-excluded-attributes"):List.of("物理伤害","魔法伤害")) {
            if(AttributeAPI.allServerKey().contains(configured))excluded.add(configured);
            else {
                String mapped=AttributeAPI.getServerAttributeName(configured);
                if(mapped!=null&&AttributeAPI.allServerKey().contains(mapped))excluded.add(mapped);
            }
        }
        return excluded;
    }
    static String canonical(String name) {
        if(AttributeAPI.allServerKey().contains(name))return name;
        String canonical=AttributeAPI.getServerAttributeName(name);
        if(canonical==null||!AttributeAPI.allServerKey().contains(canonical))throw new IllegalArgumentException("Unknown AP attribute: "+name);
        return canonical;
    }
}
