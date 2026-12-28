package cn.kr.skill.api.mechanism;
import org.bukkit.configuration.ConfigurationSection;
import java.util.*;
/** Validated configuration. chance is always a percentage [0,100]. */
public record MechanismRule(String id, MechanismTrigger trigger, Action action, Set<String> skillTypes,
        double chance, long intervalTicks, long cooldownTicks, Parameters parameters) {
    public enum Action { SKILL, REPEAT, MARK, GROWTH, CRIT, REDUCTION, GUARD }
    public record Parameters(long durationTicks,int maxStacks,double damagePerStack,String skill,String fullSkill,
        double spreadRadius,int spreadMaxTargets,boolean spreadTriggersFull,List<String> eliteContains,List<String> bossContains,
        boolean bossRefresh,int hits,long windowTicks,double reductionPercent,double healthPercent,boolean cancelDamage,
        String critAttribute,String critResistAttribute,String critDodgeAttribute,boolean includePlayers) {}
    public MechanismRule { skillTypes=SkillTypes.normalize(skillTypes); }
    public static MechanismRule parse(String id, ConfigurationSection s) {
        if(id==null||id.isBlank())throw new IllegalArgumentException("rule id required");
        MechanismTrigger trigger=MechanismTrigger.valueOf(s.getString("trigger","").toUpperCase(Locale.ROOT));
        Action action=Action.valueOf(s.getString("action","").toUpperCase(Locale.ROOT));
        if(action==Action.REPEAT&&trigger!=MechanismTrigger.CAST || action==Action.MARK&&trigger!=MechanismTrigger.DAMAGE
                || action==Action.GROWTH&&trigger!=MechanismTrigger.KILL || action==Action.GUARD&&trigger!=MechanismTrigger.HURT
                || action==Action.REDUCTION&&trigger!=MechanismTrigger.HURT)throw new IllegalArgumentException("action incompatible with trigger");
        long duration=integer(s,"duration-ticks",0,0,Long.MAX_VALUE/4);
        if(Set.of(Action.MARK,Action.GROWTH,Action.CRIT,Action.REDUCTION).contains(action)&&duration==0)throw new IllegalArgumentException("positive duration-ticks required");
        String skill=s.getString("skill","").trim();
        if(action==Action.SKILL&&skill.isBlank())throw new IllegalArgumentException("skill required");
        Set<String> types=SkillTypes.normalize(s.getStringList("skill-types"));
        if(action==Action.REPEAT&&!types.contains("projectile"))throw new IllegalArgumentException("REPEAT requires skill-types: [projectile]");
        long cooldown=integer(s,"cooldown-ticks",0,0,Long.MAX_VALUE/4);
        if(action==Action.GUARD&&cooldown==0)throw new IllegalArgumentException("GUARD requires positive cooldown-ticks");
        double radius=number(s,"spread.radius",0,0,128);
        var p=new Parameters(duration,(int)integer(s,"max-stacks",5,1,100000),number(s,"damage-per-stack",0,0,10000),skill,
            s.getString("full-stack-skill","").trim(),radius,(int)integer(s,"spread.max-targets",8,1,256),s.getBoolean("spread.trigger-full",false),
            List.copyOf(s.getStringList("elite-display-contains")),List.copyOf(s.getStringList("boss-display-contains")),s.getBoolean("boss-refresh-cooldowns",false),
            (int)integer(s,"hits",3,1,10000),integer(s,"window-ticks",60,1,Long.MAX_VALUE/4),number(s,"reduction-percent",0,0,100),
            number(s,"health-percent",30,0,100),s.getBoolean("cancel-damage",true),s.getString("crit-attribute","暴击几率"),
            s.getString("crit-resist-attribute","暴击抵抗"),s.getString("crit-dodge-attribute","暴击闪避"),s.getBoolean("include-players",false));
        return new MechanismRule(id,trigger,action,types,number(s,"chance",100,0,100),integer(s,"interval-ticks",0,0,Long.MAX_VALUE/4),cooldown,p);
    }
    private static double number(ConfigurationSection s,String key,double fallback,double min,double max){
        if(s.contains(key)&&!(s.get(key) instanceof Number))throw new IllegalArgumentException(key+" must be numeric");
        double n=s.getDouble(key,fallback);if(!Double.isFinite(n)||n<min||n>max)throw new IllegalArgumentException(key+" out of range");return n;
    }
    private static long integer(ConfigurationSection s,String key,long fallback,long min,long max){
        double n=number(s,key,fallback,min,max);if(n!=Math.rint(n))throw new IllegalArgumentException(key+" must be integral");return (long)n;
    }
}
