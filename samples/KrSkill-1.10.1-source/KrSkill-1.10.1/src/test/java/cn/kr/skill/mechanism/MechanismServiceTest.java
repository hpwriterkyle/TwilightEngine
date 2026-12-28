package cn.kr.skill.mechanism;
import cn.kr.skill.*;
import cn.kr.skill.api.mechanism.*;
import cn.kr.skill.data.PlayerDataStore;
import cn.kr.skill.service.SkillCastService;
import cn.kr.skill.weapon.WeaponService;
import cn.kr.skill.job.JobService;
import io.lumine.mythic.bukkit.*;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.core.skills.variables.VariableRegistry;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.plugin.*;
import org.junit.jupiter.api.*;
import org.mockito.MockedStatic;
import java.util.*;
import java.util.function.Consumer;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class MechanismServiceTest {
    KrSkillPlugin plugin;MechanismService engine;Player player;LivingEntity target;World world;Plugin acp;
    BukkitAPIHelper helper;List<CastContext> casts;List<Double> formulaValues;List<Event> events;MockedStatic<Bukkit> bukkit;MockedStatic<MythicBukkit> mythicStatic;MockedStatic<BukkitAdapter> adapterStatic;
    List<EquipmentBinding> equipment;AtomicReference<Object> scope;
    @BeforeEach void setup(){
        bukkit=mockStatic(Bukkit.class);bukkit.when(Bukkit::isPrimaryThread).thenReturn(true);
        adapterStatic=mockStatic(BukkitAdapter.class,CALLS_REAL_METHODS);adapterStatic.when(()->BukkitAdapter.adapt(any(Location.class))).thenReturn(mock(io.lumine.mythic.api.adapters.AbstractLocation.class));
        plugin=mock(KrSkillPlugin.class);when(plugin.getName()).thenReturn("KrSkill");when(plugin.getLogger()).thenReturn(java.util.logging.Logger.getAnonymousLogger());when(plugin.getConfig()).thenReturn(new YamlConfiguration());
        var server=mock(Server.class);var pm=mock(PluginManager.class);when(plugin.getServer()).thenReturn(server);when(server.getPluginManager()).thenReturn(pm);
        world=mock(World.class);when(world.getUID()).thenReturn(UUID.randomUUID());
        player=mock(Player.class);when(player.getUniqueId()).thenReturn(UUID.randomUUID());when(player.getWorld()).thenReturn(world);when(player.isOnline()).thenReturn(true);when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(player.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));when(player.getHealth()).thenReturn(100D);when(player.getMaxHealth()).thenReturn(100D);
        when(server.getPlayer(player.getUniqueId())).thenReturn(player);doReturn(List.of(player)).when(server).getOnlinePlayers();
        target=mock(LivingEntity.class);when(target.getUniqueId()).thenReturn(UUID.randomUUID());when(target.getWorld()).thenReturn(world);when(target.isValid()).thenReturn(true);when(target.getName()).thenReturn("骷髅");when(target.getLocation()).thenReturn(new Location(world,0,0,0));
        var data=mock(PlayerDataStore.class);when(plugin.data()).thenReturn(data);scope=new AtomicReference<>();when(data.scope(any())).thenAnswer(a->scope.get());
        when(plugin.caster()).thenReturn(mock(SkillCastService.class));when(plugin.jobs()).thenReturn(mock(JobService.class));when(plugin.weapons()).thenReturn(mock(WeaponService.class));
        acp=mock(Plugin.class);when(acp.getName()).thenReturn("ACP");equipment=new ArrayList<>();engine=new MechanismService(plugin);
        events=new ArrayList<>();doAnswer(a->{events.add(a.getArgument(0));return null;}).when(pm).callEvent(any());
        var mythic=mock(MythicBukkit.class);helper=mock(BukkitAPIHelper.class);when(mythic.getAPIHelper()).thenReturn(helper);mythicStatic=mockStatic(MythicBukkit.class);mythicStatic.when(MythicBukkit::inst).thenReturn(mythic);casts=new ArrayList<>();formulaValues=new ArrayList<>();
        when(helper.castSkill(eq(player),anyString(),any(),eq(1F),any())).thenAnswer(a->{
            SkillMetadata m=mock(SkillMetadata.class);var variables=mock(VariableRegistry.class);Map<String,String> values=new HashMap<>();when(m.getVariables()).thenReturn(variables);
            doAnswer(v->{values.put(v.getArgument(0),v.getArgument(1));return null;}).when(variables).putString(anyString(),anyString());
            doAnswer(v->{formulaValues.add(v.getArgument(1));return null;}).when(variables).putDouble(eq("temp_0"),anyDouble());
            when(variables.has(anyString())).thenAnswer(v->values.containsKey(v.getArgument(0)));when(variables.getString(anyString())).thenAnswer(v->values.get(v.getArgument(0)));
            Consumer<SkillMetadata> callback=a.getArgument(4);callback.accept(m);casts.add(engine.fromMetadata(m));return true;
        });
    }
    @AfterEach void teardown(){mythicStatic.close();adapterStatic.close();bukkit.close();}
    MechanismRule rule(String id,String yaml) throws Exception {var s=new YamlConfiguration();s.loadFromString(yaml);return MechanismRule.parse(id,s);}
    void register(MechanismRule... rules){engine.register(acp,List.of(rules),p->List.copyOf(equipment));for(var r:rules)equipment.add(new EquipmentBinding(r.id(),"blade"));}
    CastContext cast(Set<String> types){assertTrue(engine.cast(player,"bolt","Bolt","JOB","",types,m->m.getVariables().putDouble("temp_0",28)));return casts.getFirst();}
    UUID damage(CastContext c,double amount){UUID id=UUID.randomUUID();var prepared=engine.prepareDamage(player,target,c,id,amount);engine.settleDamage(player,target,c,id,prepared.isCancelled()?0:prepared.getDamage());return id;}
    @Test void repeatIsFreeSecondaryKeepsTypesAndFormulaAndDoesNotRecurse() throws Exception {
        register(rule("echo","trigger: CAST\naction: REPEAT\nskill-types: [projectile]\nchance: 100\n"));
        var c=cast(Set.of("projectile"));assertEquals(2,casts.size());assertTrue(casts.get(1).secondary());assertEquals(c.castId(),casts.get(1).parentCastId());assertEquals(c.skillTypes(),casts.get(1).skillTypes());assertEquals(List.of(28D,28D),formulaValues);
        verifyNoInteractions(plugin.caster(),plugin.jobs(),plugin.weapons());
    }
    @Test void failureAndUntypedCastCannotEcho() throws Exception {
        register(rule("echo","trigger: CAST\naction: REPEAT\nskill-types: [projectile]\nchance: 100\n"));cast(Set.of());assertEquals(1,casts.size());
        when(helper.castSkill(eq(player),eq("Missing"),any(),eq(1F),any())).thenReturn(false);
        assertFalse(engine.cast(player,"missing","Missing","JOB","",Set.of("projectile"),null));assertEquals(1,casts.size());
    }
    @Test void contactDeduplicatesByCastTargetAndHitIdButPreservesSegments() throws Exception {
        register();var c=cast(Set.of("projectile"));engine.hit(c,target,"projectile:first");engine.hit(c,target,"projectile:first");engine.hit(c,target,"projectile:second");
        assertEquals(2,events.stream().filter(e->e instanceof MechanismEvent m&&m.getTrigger()==MechanismTrigger.HIT).count());
        engine.withinHit(c,"projectile:second",()->{damage(c,5);return null;});
        assertEquals(2,events.stream().filter(e->e instanceof MechanismEvent m&&m.getTrigger()==MechanismTrigger.HIT).count());
    }
    @Test void marksUseExistingStacksThenConsumeAtFullAndDoNotLeakAcrossTargets() throws Exception {
        register(rule("mark","trigger: DAMAGE\naction: MARK\nduration-ticks: 200\nmax-stacks: 5\ndamage-per-stack: 2\nfull-stack-skill: Explosion\n"));var c=cast(Set.of());
        for(int i=0;i<4;i++){assertEquals(1+i*.02,engine.outgoing(player,target,c),1e-9);damage(c,10);}
        assertEquals(1.08,engine.outgoing(player,target,c),1e-9);damage(c,10);assertEquals(1,engine.outgoing(player,target,c));
        verify(helper).castSkill(eq(player),eq("Explosion"),any(),eq(1F),any());
        engine.settleDamage(player,target,c,UUID.randomUUID(),0);assertEquals(1,engine.outgoing(player,target,c));
    }
    @Test void newEquipmentCannotAffectOldProjectileAndUninstallImmediatelyStopsGrowth() throws Exception {
        var mark=rule("mark","trigger: DAMAGE\naction: MARK\nduration-ticks: 200\ndamage-per-stack: 2\n");register(mark);
        equipment.clear();var c=cast(Set.of("projectile"));equipment.add(new EquipmentBinding("mark","blade"));damage(c,10);assertEquals(1,engine.outgoing(player,target,null));
        var fresh=casts.size();engine.cast(player,"bolt","Bolt","JOB","",Set.of("projectile"),null);var next=casts.get(fresh);damage(next,10);assertEquals(1.02,engine.outgoing(player,target,next),1e-9);
        equipment.clear();assertEquals(1,engine.outgoing(player,target,next));engine.tick();engine.tick();engine.tick();engine.tick();engine.tick();assertTrue(engine.states().snapshot().isEmpty());
    }
    @Test void scopeChangeAndWorldChangeInvalidateOutstandingCast() throws Exception {
        register();var c=cast(Set.of("projectile"));scope.set(UUID.randomUUID());assertFalse(engine.valid(c));assertTrue(engine.context(c.castId()).isEmpty());
        assertFalse(engine.prepareDamage(player,target,c,UUID.randomUUID(),10).getDamage()>0);
    }
    @Test void growthRenewsAtCapThenExpiresInsteadOfDecaying() throws Exception {
        register(rule("hunt","trigger: KILL\naction: GROWTH\nduration-ticks: 10\nmax-stacks: 5\ndamage-per-stack: 1\nelite-display-contains: [精英]\nboss-display-contains: [首领]\nboss-refresh-cooldowns: true\n"));
        when(target.getCustomName()).thenReturn("§c精英骷髅");when(target.getKiller()).thenReturn(player);var death=mock(EntityDeathEvent.class);when(death.getEntity()).thenReturn(target);engine.death(death);
        assertEquals(1.05,engine.outgoing(player,target,null),1e-9);
        for(int i=0;i<9;i++)engine.tick();var second=mock(LivingEntity.class);when(second.getUniqueId()).thenReturn(UUID.randomUUID());when(second.getName()).thenReturn("骷髅");when(second.getKiller()).thenReturn(player);var death2=mock(EntityDeathEvent.class);when(death2.getEntity()).thenReturn(second);engine.death(death2);
        for(int i=0;i<9;i++)engine.tick();assertEquals(1.05,engine.outgoing(player,target,null),1e-9);engine.tick();assertEquals(1,engine.outgoing(player,target,null));
    }
    @Test void bossDisplayWinsAndDuplicateDeathCannotRefreshTwice() throws Exception {
        register(rule("hunt","trigger: KILL\naction: GROWTH\nduration-ticks: 20\nmax-stacks: 5\nboss-display-contains: [首领]\nelite-display-contains: [精英]\nboss-refresh-cooldowns: true\n"));
        when(target.getCustomName()).thenReturn("精英首领");when(target.getKiller()).thenReturn(player);var death=mock(EntityDeathEvent.class);when(death.getEntity()).thenReturn(target);engine.death(death);engine.death(death);
        verify(plugin.caster(),times(1)).resetCooldowns(player.getUniqueId());verify(plugin.jobs()).resetCooldowns(player.getUniqueId());verify(plugin.weapons()).resetCooldown(player.getUniqueId());verify(plugin.data()).resetRunCooldowns(player.getUniqueId());
    }
    @Test void lowHealthProtectionHasIndependentCooldownThatSurvivesCleanup() throws Exception {
        register(rule("guard","trigger: HURT\naction: GUARD\nhealth-percent: 30\ncooldown-ticks: 100\ncancel-damage: true\n"));
        assertEquals(0,engine.prepareDamage(target,player,null,UUID.randomUUID(),80).getDamage());
        engine.clearPlayer(player.getUniqueId());assertEquals(80,engine.prepareDamage(target,player,null,UUID.randomUUID(),80).getDamage());
        for(int i=0;i<100;i++)engine.tick();assertEquals(0,engine.prepareDamage(target,player,null,UUID.randomUUID(),80).getDamage());
    }
    @Test void deathSpreadsOneMarkToNearestEligibleTargetAndKeepsEquipmentScope() throws Exception {
        register(rule("mark","trigger: DAMAGE\naction: MARK\nduration-ticks: 200\nmax-stacks: 5\ndamage-per-stack: 2\nspread.radius: 6\nspread.max-targets: 1\n"));var c=cast(Set.of());damage(c,10);
        var nearby=mock(LivingEntity.class);when(nearby.getUniqueId()).thenReturn(UUID.randomUUID());when(nearby.isValid()).thenReturn(true);when(nearby.getLocation()).thenReturn(new Location(world,1,0,0));
        var farther=mock(LivingEntity.class);when(farther.getUniqueId()).thenReturn(UUID.randomUUID());when(farther.isValid()).thenReturn(true);when(farther.getLocation()).thenReturn(new Location(world,4,0,0));
        when(target.getLocation()).thenReturn(new Location(world,0,0,0));doReturn(List.of(farther,nearby,player)).when(target).getNearbyEntities(6D,6D,6D);
        var death=mock(EntityDeathEvent.class);when(death.getEntity()).thenReturn(target);engine.death(death);
        assertEquals(1.02,engine.outgoing(player,nearby,null),1e-9);assertEquals(1,engine.outgoing(player,farther,null));assertEquals(1,engine.outgoing(player,target,null));
    }
    @Test void cancelledOrZeroDamageKeepsOneShotCritAndConcurrentAttacksCannotShareIt() throws Exception {
        register(rule("crit","trigger: DODGE\naction: CRIT\nduration-ticks: 100\n"));engine.signal(MechanismTrigger.DODGE,player,target,"confirmed");
        var bindings=engine.critical(player,target,null);assertEquals(1,bindings.size());UUID first=UUID.randomUUID();assertTrue(engine.reserveCrit(first,player.getUniqueId(),bindings));
        assertTrue(engine.critical(player,target,null).isEmpty());assertFalse(engine.reserveCrit(UUID.randomUUID(),player.getUniqueId(),bindings));
        engine.settleDamage(player,target,null,first,0);assertEquals(1,engine.critical(player,target,null).size());
        UUID next=UUID.randomUUID();assertTrue(engine.reserveCrit(next,player.getUniqueId(),bindings));engine.settleDamage(player,target,null,next,5);assertTrue(engine.critical(player,target,null).isEmpty());
    }
    @Test void nativeLethalDamageDefersDeathUntilDamageAndMarksHaveSettled() throws Exception {
        register(rule("mark","trigger: DAMAGE\naction: MARK\nduration-ticks: 200\ndamage-per-stack: 2\n"));var c=cast(Set.of());UUID occurrence=UUID.randomUUID();
        engine.nativeCredit(player,target,c,occurrence);var death=mock(EntityDeathEvent.class);when(death.getEntity()).thenReturn(target);engine.death(death);
        assertFalse(events.stream().anyMatch(e->e instanceof MechanismEvent m&&m.getTrigger()==MechanismTrigger.KILL));
        engine.settleDamage(player,target,c,occurrence,10);engine.finishNative(target);
        var ordered=events.stream().filter(e->e instanceof MechanismEvent).map(e->((MechanismEvent)e).getTrigger()).toList();
        assertTrue(ordered.indexOf(MechanismTrigger.DAMAGE)<ordered.indexOf(MechanismTrigger.KILL));assertTrue(engine.states().snapshot().isEmpty());
    }
    @Test void consecutiveHurtCreatesTemporaryReduction() throws Exception {
        register(rule("armor","trigger: HURT\naction: REDUCTION\nhits: 3\nwindow-ticks: 10\nduration-ticks: 20\nreduction-percent: 20\n"));
        for(int i=0;i<3;i++)engine.settleDamage(target,player,null,UUID.randomUUID(),5);
        assertEquals(8,engine.prepareDamage(target,player,null,UUID.randomUUID(),10).getDamage(),1e-9);
        for(int i=0;i<20;i++)engine.tick();assertEquals(10,engine.prepareDamage(target,player,null,UUID.randomUUID(),10).getDamage());
    }
}
