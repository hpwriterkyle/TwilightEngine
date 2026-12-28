package cn.kr.skill.mechanism;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.KrRogueGuard;
import cn.kr.skill.api.mechanism.*;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.bukkit.MythicBukkit;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.*;
import org.bukkit.scheduler.BukkitTask;
import java.util.*;
import java.util.function.*;

/** One main-thread engine shared by skill passives and external equipment providers. */
public final class MechanismService implements MechanismApi, Listener {
    private record Registration(Map<String,MechanismRule> rules, EquipmentProvider provider) {}
    record Bound(String namespace, EquipmentBinding binding, MechanismRule rule) {
        String token(){return namespace+":"+binding.token();}
        String ruleKey(){return namespace+":"+rule.id();}
        MechanismStateStore.Key key(UUID owner,UUID target,String suffix){return new MechanismStateStore.Key(owner,target,binding.equipmentId(),ruleKey()+suffix);}
    }
    private record Session(CastContext context,long expires,Consumer<SkillMetadata> variables) {}
    private record DamageInfo(LivingEntity attacker,CastContext context,UUID occurrence,boolean blocked) {}
    private record Credit(UUID player,CastContext context,long expires) {}
    private final KrSkillPlugin plugin;
    private final Map<Plugin,Registration> registrations=new LinkedHashMap<>();
    private final Map<UUID,Session> sessions=new HashMap<>();
    private final Map<UUID,Long> generations=new HashMap<>();
    private final Map<UUID,Object> scopes=new HashMap<>();
    private final Map<String,Long> seen=new HashMap<>();
    private final Map<UUID,List<Runnable>> scopeCompletions=new HashMap<>();
    private final Map<UUID,Integer> nativePending=new HashMap<>();
    private final Set<UUID> lifecyclePlayers=new HashSet<>();
    private final Map<UUID,EntityDeathEvent> pendingDeaths=new HashMap<>();
    private final Map<UUID,Credit> credits=new HashMap<>();
    private final Deque<EntityDamageEvent> bukkitFrames=new ArrayDeque<>();
    private final Set<EntityDamageEvent> linkedFrames=Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<EntityDamageEvent,DamageInfo> damageEvents=new IdentityHashMap<>();
    private final ThreadLocal<Deque<CastContext>> executing=ThreadLocal.withInitial(ArrayDeque::new);
    private final ThreadLocal<String> contactScope=new ThreadLocal<>();
    private final Map<UUID,String> damageContacts=new HashMap<>();
    private final Map<MechanismStateStore.Key,UUID> critClaims=new HashMap<>();
    private final Map<UUID,List<Bound>> reservedCrits=new HashMap<>();
    private final Set<String> warned=new HashSet<>();
    private final MechanismStateStore states;
    private BukkitTask task;
    private long tick;
    private int depth;

    public MechanismService(KrSkillPlugin plugin){this.plugin=plugin;states=new MechanismStateStore(()->tick);}
    public void start(){
        plugin.getServer().getPluginManager().registerEvents(this,plugin);
        plugin.getServer().getServicesManager().register(MechanismApi.class,this,plugin,ServicePriority.Normal);
        task=plugin.getServer().getScheduler().runTaskTimer(plugin,this::tick,1,1);
        plugin.getServer().getPluginManager().registerEvents(new MythicMechanismBridge(this,plugin),plugin);
        if(plugin.getServer().getPluginManager().isPluginEnabled("AttributePlus"))new AttributeDamageBridge(this,plugin).register();
        reloadSkillRules();
    }
    public void reloadSkillRules(){
        var configured=plugin.skills().mechanisms();List<MechanismRule> rules=configured.values().stream().flatMap(Collection::stream).toList();
        register(plugin,rules,p->{
            Set<String> installed=plugin.passives().installedMechanismSkills(p);List<EquipmentBinding> bindings=new ArrayList<>();
            for(var entry:configured.entrySet())if(installed.contains(entry.getKey()))for(var rule:entry.getValue()){
                var skill=plugin.skills().get(entry.getKey()).orElse(null);String equipment=skill==null||skill.equipmentId().isBlank()?"skill:"+entry.getKey():skill.equipmentId();
                bindings.add(new EquipmentBinding(rule.id(),equipment));
            }return bindings;
        });
    }
    public void stop(){if(task!=null)task.cancel();plugin.getServer().getServicesManager().unregister(MechanismApi.class,this);registrations.clear();reset();}
    public void reset(){sessions.clear();states.clearStates();seen.clear();credits.clear();scopeCompletions.clear();nativePending.clear();pendingDeaths.clear();reservedCrits.clear();critClaims.clear();damageContacts.clear();damageEvents.clear();bukkitFrames.clear();linkedFrames.clear();executing.remove();contactScope.remove();generations.replaceAll((id,v)->v+1);}
    public long tickNow(){return tick;}
    public MechanismStateStore states(){return states;}
    public void register(Plugin owner,Collection<MechanismRule> rules,EquipmentProvider equipment){
        requireMain();Objects.requireNonNull(equipment);Map<String,MechanismRule> map=new LinkedHashMap<>();
        for(var rule:rules)if(map.putIfAbsent(rule.id(),rule)!=null)throw new IllegalArgumentException("Duplicate rule "+rule.id());
        unregister(owner);registrations.put(owner,new Registration(Map.copyOf(map),equipment));
    }
    public void unregister(Plugin owner){
        requireMain();registrations.remove(owner);String prefix=owner.getName()+":";
        states.removeIf(k->k.mechanism().startsWith(prefix));
        sessions.values().removeIf(s->s.context().equipmentTokens().stream().anyMatch(token->token.startsWith(prefix)));
    }
    private void requireMain(){if(!Bukkit.isPrimaryThread())throw new IllegalStateException("Mechanism API requires the server thread");}
    private boolean allowed(Player p){return p!=null&&p.isOnline()&&!p.isDead()&&p.getGameMode()!=GameMode.SPECTATOR&&!KrRogueGuard.blocked(p);}
    private void scope(Player p){Object current=List.of(p.getWorld().getUID(),Optional.ofNullable(plugin.data().scope(p.getUniqueId())));
        if(!Objects.equals(scopes.put(p.getUniqueId(),current),current))clearPlayer(p.getUniqueId());}
    List<Bound> bindings(Player p){
        if(!allowed(p))return List.of();scope(p);List<Bound> result=new ArrayList<>();Set<String> added=new HashSet<>();
        for(var entry:registrations.entrySet())try{
            for(var binding:entry.getValue().provider().bindings(p)){
                var rule=entry.getValue().rules().get(binding.ruleId());if(rule==null)continue;
                Bound b=new Bound(entry.getKey().getName(),binding,rule);if(added.add(b.token()))result.add(b);
            }
        }catch(RuntimeException ex){warn("Equipment provider "+entry.getKey().getName()+": "+ex.getMessage());}
        return result;
    }
    private List<Bound> applicable(Player p,CastContext ctx){
        if(ctx!=null&&!valid(ctx))return List.of();
        return bindings(p).stream().filter(b->ctx==null||ctx.equipmentTokens().contains(b.token())).toList();
    }
    public boolean valid(CastContext c){
        Player p=plugin.getServer().getPlayer(c.playerId());if(!allowed(p))return false;scope(p);
        Session session=sessions.get(c.castId());return generations.getOrDefault(c.playerId(),0L)==c.generation()&&p.getWorld().getUID().equals(c.worldId())&&session!=null&&session.expires()>tick;
    }
    public Optional<CastContext> context(UUID id){Session s=sessions.get(id);return s!=null&&s.expires()>tick&&valid(s.context())?Optional.of(s.context()):Optional.empty();}
    public String contact(){return contactScope.get();}
    public <T> T withinHit(CastContext c,String id,Supplier<T> action){String old=contactScope.get();contactScope.set(id);try{return within(c,action);}finally{if(old==null)contactScope.remove();else contactScope.set(old);}}
    public CastContext active(){return executing.get().peek();}
    public <T> T within(CastContext c,Supplier<T> action){
        executing.get().push(c);try{return action.get();}finally{
            List<Runnable> completions=scopeCompletions.remove(c.castId());
            try{if(completions!=null)for(Runnable completion:completions)completion.run();}finally{executing.get().pop();}
        }
    }
    void afterScope(CastContext c,Runnable completion){
        if(c!=null&&executing.get().contains(c))scopeCompletions.computeIfAbsent(c.castId(),ignored->new ArrayList<>()).add(completion);
        else plugin.getServer().getScheduler().runTask(plugin,completion);
    }
    public boolean cast(Player player,String skill,String mythic,String source,String equipment,Set<String> types,Consumer<SkillMetadata> variables){
        return cast(player,skill,mythic,source,equipment,types,variables,null,false,false);
    }
    private boolean cast(Player p,String skill,String mythic,String source,String equipment,Set<String> types,Consumer<SkillMetadata> variables,CastContext parent,boolean secondary,boolean proc){
        if(!allowed(p)||depth>=8)return false;
        Set<String> tokens=new HashSet<>();for(Bound b:bindings(p))tokens.add(b.token());
        if(parent!=null)tokens.retainAll(parent.equipmentTokens());
        CastContext c=new CastContext(UUID.randomUUID(),p.getUniqueId(),skill,mythic,source,equipment,types,parent==null?null:parent.castId(),secondary,proc,tokens,p.getWorld().getUID(),generations.getOrDefault(p.getUniqueId(),0L));
        if(sessions.size()>=16384){warn("Mechanism cast context capacity reached; refusing cast until contexts expire");return false;}
        sessions.put(c.castId(),new Session(c,tick+Math.max(20,plugin.getConfig().getLong("mechanisms.context-lifetime-ticks",1200)),variables));
        depth++;
        try{
            boolean success=within(c,()->MythicBukkit.inst().getAPIHelper().castSkill(p,mythic,p.getLocation(),1F,m->{
                if(variables!=null)variables.accept(m);inject(m,c);
            }));
            if(success)dispatch(MechanismTrigger.CAST,p,null,c,c.castId(),0);else sessions.remove(c.castId());
            return success;
        }catch(RuntimeException ex){sessions.remove(c.castId());throw ex;}finally{depth--;}
    }
    public static void inject(SkillMetadata m,CastContext c){m.getVariables().putString("kr_cast_id",c.castId().toString());m.getVariables().putString("kr_skill_id",c.skillId());m.getVariables().putString("kr_equipment_id",c.equipmentId());}
    public CastContext fromMetadata(SkillMetadata m){
        if(m==null||!m.getVariables().has("kr_cast_id"))return null;
        try{return context(UUID.fromString(m.getVariables().getString("kr_cast_id"))).orElse(null);}catch(IllegalArgumentException ex){return null;}
    }
    public void hit(CastContext c,LivingEntity target,String hitId){reportHit(c,target,hitId,false);}
    private void reportHit(CastContext c,LivingEntity target,String hitId,boolean settled){
        requireMain();if(c==null||target==null||!settled&&target.isDead()||!valid(c)||!target.getWorld().getUID().equals(c.worldId())||hitId==null||hitId.isBlank())return;
        String key="hit:"+c.castId()+":"+target.getUniqueId()+":"+hitId;
        if(!once(key))return;
        dispatch(MechanismTrigger.HIT,plugin.getServer().getPlayer(c.playerId()),target,c,occurrence(key),0);
    }
    public void signal(MechanismTrigger type,Player p,LivingEntity target,String occurrence){
        requireMain();if(!Set.of(MechanismTrigger.ROLL,MechanismTrigger.DODGE,MechanismTrigger.BLOCK).contains(type))throw new IllegalArgumentException("Only confirmed BLOCK, DODGE, ROLL signals accepted");
        if(allowed(p)&&once(type+":"+p.getUniqueId()+":"+occurrence))dispatch(type,p,target,null,occurrence(type+":"+p.getUniqueId()+":"+occurrence),0);
    }
    private boolean once(String key){if(seen.containsKey(key))return false;seen.put(key,tick+1200);return true;}
    public static UUID occurrence(String key){return UUID.nameUUIDFromBytes(key.getBytes(java.nio.charset.StandardCharsets.UTF_8));}
    private void dispatch(MechanismTrigger trigger,Player p,LivingEntity target,CastContext c,UUID id,double damage){
        if(!allowed(p)||depth>=8)return;
        plugin.getServer().getPluginManager().callEvent(new MechanismEvent(trigger,p,target,c,id,damage));
        depth++;
        try{for(Bound b:applicable(p,c)){
            MechanismRule r=b.rule();if(r.trigger()!=trigger||r.action()==MechanismRule.Action.GUARD)continue;
            if(!SkillTypes.matches(r.skillTypes(),c==null?Set.of():c.skillTypes()))continue;
            if(c!=null&&((trigger==MechanismTrigger.CAST&&c.secondary())||c.proc()))continue;
            if(!eligibleTarget(p,target,r))continue;
            if(!gate(p,b))continue;
            try { activate(p,target,c,b); } catch(RuntimeException ex) { warn("Mechanism "+b.ruleKey()+": "+ex.getMessage()); }
        }}finally{depth--;}
    }
    private boolean gate(Player p,Bound b){
        var key=b.key(p.getUniqueId(),null,"#cooldown");var interval=b.key(p.getUniqueId(),null,"#interval");
        if(!states.ready(key)||!states.ready(interval))return false;states.cooldown(interval,b.rule().intervalTicks());
        if(Math.random()*100>=b.rule().chance())return false;
        states.cooldown(key,b.rule().cooldownTicks());return true;
    }
    private boolean eligibleTarget(Player p,LivingEntity target,MechanismRule rule){
        return target==null||target.getUniqueId().equals(p.getUniqueId())||!(target instanceof Player)||rule.parameters().includePlayers();
    }
    private void activate(Player p,LivingEntity target,CastContext c,Bound b){
        var r=b.rule();var a=r.parameters();var key=b.key(p.getUniqueId(),null,"");
        switch(r.action()){
            case SKILL -> proc(p,target,c,b,a.skill());
            case REPEAT -> {if(c==null||!c.skillTypes().contains("projectile")||!valid(c))return;
                Session s=sessions.get(c.castId());if(s!=null)cast(p,c.skillId(),c.mythicSkill(),c.source(),c.equipmentId(),c.skillTypes(),s.variables(),c,true,false);}
            case MARK -> {if(target==null||target.equals(p))return;var mark=b.key(p.getUniqueId(),target.getUniqueId(),"");
                if(states.add(mark,1,a.maxStacks(),a.durationTicks())>=a.maxStacks()&&!a.fullSkill().isBlank()){
                    states.consume(mark);proc(p,target,c,b,a.fullSkill());}}
            case GROWTH -> {String display=display(target);MobTier tier=MobTier.classify(display,a.eliteContains(),a.bossContains());
                states.add(key,tier==MobTier.ELITE?a.maxStacks():1,a.maxStacks(),a.durationTicks());
                if(tier==MobTier.BOSS&&a.bossRefresh())refresh(p);}
            case CRIT -> states.add(key,1,1,a.durationTicks());
            case REDUCTION -> {var counter=b.key(p.getUniqueId(),null,"#hits");
                if(states.add(counter,1,a.hits(),a.windowTicks())>=a.hits()){states.consume(counter);states.add(key,1,1,a.durationTicks());}}
            case GUARD -> { }
        }
    }
    private void proc(Player p,LivingEntity target,CastContext parent,Bound b,String mythic){
        if(mythic.isBlank()||depth>=8)return;
        cast(p,b.ruleKey(),mythic,"MECHANISM",b.binding().equipmentId(),Set.of(),m->{if(target!=null){var adapted=io.lumine.mythic.bukkit.BukkitAdapter.adapt(target);m.setEntityTarget(adapted);m.setTrigger(adapted);m.setOrigin(io.lumine.mythic.bukkit.BukkitAdapter.adapt(target.getLocation()));}},parent,true,true);
    }
    public double outgoing(Player p,LivingEntity target,CastContext c){double bonus=0;
        for(Bound b:applicable(p,c)){
            var a=b.rule().parameters();if(!SkillTypes.matches(b.rule().skillTypes(),c==null?Set.of():c.skillTypes())||!eligibleTarget(p,target,b.rule()))continue;
            if(b.rule().action()==MechanismRule.Action.MARK)bonus+=states.stacks(b.key(p.getUniqueId(),target.getUniqueId(),""))*a.damagePerStack();
            if(b.rule().action()==MechanismRule.Action.GROWTH)bonus+=states.stacks(b.key(p.getUniqueId(),null,""))*a.damagePerStack();
        }return 1+bonus/100D;
    }
    public List<Bound> critical(Player p,LivingEntity target,CastContext c){
        return applicable(p,c).stream().filter(b->b.rule().action()==MechanismRule.Action.CRIT&&states.stacks(b.key(p.getUniqueId(),null,""))>0&&!critClaims.containsKey(b.key(p.getUniqueId(),null,""))
            &&eligibleTarget(p,target,b.rule())&&SkillTypes.matches(b.rule().skillTypes(),c==null?Set.of():c.skillTypes())).toList();
    }
    boolean reserveCrit(UUID occurrence,UUID owner,List<Bound> crits){
        List<Bound> claimed=new ArrayList<>();for(var b:crits){var key=b.key(owner,null,"");if(states.stacks(key)>0&&critClaims.putIfAbsent(key,occurrence)==null)claimed.add(b);}
        if(claimed.isEmpty())return false;reservedCrits.put(occurrence,List.copyOf(claimed));return true;
    }
    public MechanismDamageEvent prepareDamage(LivingEntity attacker,LivingEntity target,CastContext c,UUID id,double damage){
        requireMain();if(contact()!=null)damageContacts.put(id,contact());if(!Double.isFinite(damage)||damage<0)throw new IllegalArgumentException("invalid damage");
        if(c!=null&&!valid(c))damage=0;
        if(attacker instanceof Player p&&allowed(p)&&target!=null)damage*=outgoing(p,target,c);
        if(target instanceof Player p&&allowed(p)&&damage>0){
            for(Bound b:bindings(p)){
                var r=b.rule();var a=r.parameters();if(!eligibleTarget(p,attacker,r))continue;
                if(r.action()==MechanismRule.Action.REDUCTION&&states.stacks(b.key(p.getUniqueId(),null,""))>0)damage*=1-a.reductionPercent()/100;
            }
            for(Bound b:bindings(p)){
                var r=b.rule();var a=r.parameters();
                if(r.action()==MechanismRule.Action.GUARD&&damage>0&&eligibleTarget(p,attacker,r)&&SkillTypes.matches(r.skillTypes(),c==null?Set.of():c.skillTypes())
                    &&(p.getHealth()-damage)*100<=p.getMaxHealth()*a.healthPercent()&&gate(p,b)){
                    damage=a.cancelDamage()?0:damage*(1-a.reductionPercent()/100);proc(p,attacker,null,b,a.skill());
                }
            }
        }
        var event=new MechanismDamageEvent(attacker,target,c,id,damage);
        plugin.getServer().getPluginManager().callEvent(event);return event;
    }
    public void settleDamage(LivingEntity attacker,LivingEntity target,CastContext c,UUID id,double damage){
        requireMain();List<Bound> crits=reservedCrits.remove(id);critClaims.values().removeIf(id::equals);String contact=damageContacts.remove(id);
        if(!Double.isFinite(damage)||damage<=0||target==null||c!=null&&!valid(c)||!once("damage:"+id))return;
        if(crits!=null&&attacker!=null)for(var b:crits)states.consume(b.key(attacker.getUniqueId(),null,""));
        if(attacker instanceof Player p&&allowed(p)){
            credits.put(target.getUniqueId(),new Credit(p.getUniqueId(),c,tick+200));
            if(c!=null)reportHit(c,target,contact==null?"damage:"+id:contact,true);
            dispatch(MechanismTrigger.DAMAGE,p,target,c,id,damage);
        }
        if(target instanceof Player p)dispatch(MechanismTrigger.HURT,p,attacker,null,id,damage);
    }
    void nativeCredit(LivingEntity attacker,LivingEntity target,CastContext ctx,UUID occurrence){
        nativePending.merge(target.getUniqueId(),1,Integer::sum);
        if(attacker instanceof Player p)credits.put(target.getUniqueId(),new Credit(p.getUniqueId(),ctx,tick+2));
    }
    void finishNative(LivingEntity target){
        UUID id=target.getUniqueId();Integer count=nativePending.get(id);if(count==null)return;
        if(count>1){nativePending.put(id,count-1);return;}nativePending.remove(id);
        EntityDeathEvent death=pendingDeaths.remove(id);if(death!=null)processDeath(death);
    }
    public void discard(UUID occurrence){reservedCrits.remove(occurrence);critClaims.values().removeIf(occurrence::equals);damageContacts.remove(occurrence); }
    public void refresh(Player p){plugin.caster().resetCooldowns(p.getUniqueId());if(plugin.jobs()!=null)plugin.jobs().resetCooldowns(p.getUniqueId());if(plugin.weapons()!=null)plugin.weapons().resetCooldown(p.getUniqueId());plugin.data().resetRunCooldowns(p.getUniqueId());}
    public static String display(LivingEntity target){return target==null?"":ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&',target.getCustomName()==null?target.getName():target.getCustomName()));}
    public enum MobTier { NORMAL, ELITE, BOSS;
        public static MobTier classify(String display,List<String> elite,List<String> boss){
            String text=ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&',display==null?"":display));
            if(contains(text,boss))return BOSS;if(contains(text,elite))return ELITE;return NORMAL;
        }
        private static boolean contains(String display,List<String> words){return words.stream().map(s->ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&',s))).anyMatch(s->!s.isBlank()&&display.contains(s));}
    }
    @EventHandler(priority=EventPriority.MONITOR) public void death(EntityDeathEvent e){
        if(nativePending.containsKey(e.getEntity().getUniqueId())){pendingDeaths.put(e.getEntity().getUniqueId(),e);return;}
        processDeath(e);
    }
    private void processDeath(EntityDeathEvent e){
        UUID target=e.getEntity().getUniqueId();if(!once("death:"+target))return;
        Credit credit=credits.remove(target);Player killer=e.getEntity().getKiller();CastContext ctx=null;
        if(credit!=null&&credit.expires()>tick&&(killer==null||killer.getUniqueId().equals(credit.player()))){killer=plugin.getServer().getPlayer(credit.player());ctx=credit.context();}
        if(killer!=null&&allowed(killer))dispatch(MechanismTrigger.KILL,killer,e.getEntity(),ctx,occurrence("death:"+target),0);
        for(var entry:states.snapshot().entrySet()){
            var k=entry.getKey();if(!target.equals(k.target()))continue;
            Player p=plugin.getServer().getPlayer(k.player());if(!allowed(p))continue;
            for(Bound b:bindings(p))if(b.rule().action()==MechanismRule.Action.MARK&&b.key(p.getUniqueId(),target,"").equals(k))spread(p,e.getEntity(),b);
        }
        states.removeIf(k->target.equals(k.target()));if(e.getEntity() instanceof Player p)clearPlayer(p.getUniqueId());
    }
    private void spread(Player p,LivingEntity dead,Bound b){var a=b.rule().parameters();if(a.spreadRadius()<=0)return;
        var targets=dead.getNearbyEntities(a.spreadRadius(),a.spreadRadius(),a.spreadRadius()).stream().filter(e->e instanceof LivingEntity)
            .map(e->(LivingEntity)e).filter(e->!e.isDead()&&e.isValid()&&!e.equals(p)&&eligibleTarget(p,e,b.rule())&&e.getLocation().distanceSquared(dead.getLocation())<=a.spreadRadius()*a.spreadRadius())
            .sorted(Comparator.comparingDouble((LivingEntity e)->e.getLocation().distanceSquared(dead.getLocation())).thenComparing(Entity::getUniqueId)).limit(a.spreadMaxTargets()).toList();
        for(LivingEntity target:targets){var key=b.key(p.getUniqueId(),target.getUniqueId(),"");
            if(states.add(key,1,a.maxStacks(),a.durationTicks())>=a.maxStacks()&&a.spreadTriggersFull()&&!a.fullSkill().isBlank()){states.consume(key);proc(p,target,null,b,a.fullSkill());}}
    }
    @EventHandler(priority=EventPriority.LOWEST) public void capture(EntityDamageEvent e){
        if(!(e.getEntity() instanceof LivingEntity))return;
        CastContext c=active();
        if(e instanceof EntityDamageByEntityEvent hit&&hit.getDamager() instanceof Projectile projectile){String id=projectile.getPersistentDataContainer().get(new NamespacedKey(plugin,"cast-id"),org.bukkit.persistence.PersistentDataType.STRING);if(id!=null)try{c=context(UUID.fromString(id)).orElse(null);}catch(IllegalArgumentException ignored){}}
        bukkitFrames.push(e);damageEvents.put(e,new DamageInfo(e instanceof EntityDamageByEntityEvent hit?attacker(hit.getDamager()):null,c,UUID.randomUUID(),false));
    }
    CastContext bukkitContext(UUID occurrence){return damageEvents.values().stream().filter(d->d.occurrence().equals(occurrence)).map(DamageInfo::context).filter(Objects::nonNull).findFirst().orElse(null);}
    UUID linkBukkit(LivingEntity attacker,LivingEntity target){
        for(var event:bukkitFrames)if(!linkedFrames.contains(event)&&event.getEntity().equals(target)&&event instanceof EntityDamageByEntityEvent hit&&Objects.equals(attacker(hit.getDamager()),attacker)){
            linkedFrames.add(event);return damageEvents.get(event).occurrence();
        }return null;
    }
    @SuppressWarnings("deprecation") @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void before(EntityDamageEvent e){
        if(!(e.getEntity() instanceof LivingEntity target))return;
        LivingEntity attacker=e instanceof EntityDamageByEntityEvent hit?attacker(hit.getDamager()):null;
        CastContext c=active();if(c!=null&&attacker!=null&&!c.playerId().equals(attacker.getUniqueId()))c=null;
        if(e instanceof EntityDamageByEntityEvent hit&&hit.getDamager() instanceof Projectile projectile){
            String cast=projectile.getPersistentDataContainer().get(new NamespacedKey(plugin,"cast-id"),org.bukkit.persistence.PersistentDataType.STRING);
            if(cast!=null)try{c=context(UUID.fromString(cast)).orElse(null);if(c==null){e.setCancelled(true);return;}}catch(IllegalArgumentException ex){e.setCancelled(true);return;}
        }
        UUID id=damageEvents.containsKey(e)?damageEvents.get(e).occurrence():UUID.randomUUID();boolean blocked=e.isApplicable(EntityDamageEvent.DamageModifier.BLOCKING)&&e.getDamage(EntityDamageEvent.DamageModifier.BLOCKING)<0;
        damageEvents.put(e,new DamageInfo(attacker,c,id,blocked));
        if(e instanceof EntityDamageByEntityEvent hit&&hit.getDamager() instanceof Projectile projectile)damageContacts.put(id,projectile.getUniqueId()+":"+tick);
        if(e.getFinalDamage()<=0)return;
        var prepared=prepareDamage(attacker,target,c,id,e.getFinalDamage());
        if(prepared.isCancelled()||prepared.getDamage()==0){e.setCancelled(true);return;}
        double ratio=prepared.getDamage()/e.getFinalDamage();
        if(ratio!=1){Map<EntityDamageEvent.DamageModifier,Double> values=new EnumMap<>(EntityDamageEvent.DamageModifier.class);
            for(var mod:EntityDamageEvent.DamageModifier.values())if(e.isApplicable(mod))values.put(mod,e.getDamage(mod)*ratio);
            for(var mod:EntityDamageEvent.DamageModifier.values())if(values.containsKey(mod))e.setDamage(mod,values.get(mod));}
    }
    @EventHandler(priority=EventPriority.MONITOR) public void after(EntityDamageEvent e){
        DamageInfo info=damageEvents.remove(e);bukkitFrames.remove(e);linkedFrames.remove(e);if(info==null)return;
        LivingEntity target=(LivingEntity)e.getEntity();
        if(!e.isCancelled()&&info.blocked()&&target instanceof Player p)signal(MechanismTrigger.BLOCK,p,info.attacker(),info.occurrence().toString());
        if(e.isCancelled()||e.getFinalDamage()<=0){discard(info.occurrence());return;}
        settleDamage(info.attacker(),target,info.context(),info.occurrence(),e.getFinalDamage());
    }
    public static LivingEntity attacker(Entity entity){if(entity instanceof LivingEntity living)return living;if(entity instanceof Projectile p&&p.getShooter() instanceof LivingEntity living)return living;return null;}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void launch(ProjectileLaunchEvent e){CastContext c=active();if(c!=null&&e.getEntity().getShooter() instanceof Player p&&c.playerId().equals(p.getUniqueId()))e.getEntity().getPersistentDataContainer().set(new NamespacedKey(plugin,"cast-id"),org.bukkit.persistence.PersistentDataType.STRING,c.castId().toString());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void projectileHit(ProjectileHitEvent e){
        if(!(e.getHitEntity() instanceof LivingEntity target))return;
        String value=e.getEntity().getPersistentDataContainer().get(new NamespacedKey(plugin,"cast-id"),org.bukkit.persistence.PersistentDataType.STRING);
        if(value!=null)try{context(UUID.fromString(value)).ifPresent(c->hit(c,target,e.getEntity().getUniqueId()+":"+tick));}catch(IllegalArgumentException ignored){}
    }
    @EventHandler public void quit(PlayerQuitEvent e){clearPlayer(e.getPlayer().getUniqueId());scopes.remove(e.getPlayer().getUniqueId());lifecyclePlayers.remove(e.getPlayer().getUniqueId());}
    @EventHandler public void world(PlayerChangedWorldEvent e){clearPlayer(e.getPlayer().getUniqueId());}
    @EventHandler public void disabled(PluginDisableEvent e){unregister(e.getPlugin());}
    public void clearPlayer(UUID id){states.clearPlayer(id);critClaims.keySet().removeIf(k->k.player().equals(id));generations.merge(id,1L,Long::sum);sessions.values().removeIf(s->s.context().playerId().equals(id));}
    void tick(){tick++;if(tick%5==0)for(Player p:plugin.getServer().getOnlinePlayers()){
        if(!allowed(p)){if(lifecyclePlayers.remove(p.getUniqueId()))clearPlayer(p.getUniqueId());continue;}
        lifecyclePlayers.add(p.getUniqueId());
        Set<String> active=new HashSet<>();for(Bound b:bindings(p))active.add(b.ruleKey()+"\0"+b.binding().equipmentId());
        states.removeIf(k->k.player().equals(p.getUniqueId())&&!active.contains(k.mechanism().split("#",2)[0]+"\0"+k.equipment()));
    }
        if(tick%20==0){states.prune();sessions.values().removeIf(s->s.expires()<=tick);seen.values().removeIf(expiry->expiry<=tick);credits.values().removeIf(c->c.expires()<=tick);}
    }
    void warn(String text){if(warned.add(text))plugin.getLogger().warning(text);}
}
