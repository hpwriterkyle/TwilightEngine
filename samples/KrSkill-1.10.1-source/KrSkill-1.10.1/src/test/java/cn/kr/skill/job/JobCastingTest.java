package cn.kr.skill.job;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.data.*;
import cn.kr.skill.model.SkillTrigger;
import cn.kr.skill.service.SkillCastService;
import cn.kr.skill.weapon.WeaponService;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.bukkit.BukkitAPIHelper;
import org.bukkit.Server;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JobCastingTest {
    @TempDir Path dir;
    KrSkillPlugin plugin; Player player; JobService jobs; SkillCastService caster;
    PlayerSkillData data; PlayerDataStore store; AtomicInteger mana; List<Runnable> scheduled;
    @BeforeEach void setup() throws Exception {
        plugin = mock(KrSkillPlugin.class); when(plugin.getDataFolder()).thenReturn(dir.toFile());
        when(plugin.getLogger()).thenReturn(java.util.logging.Logger.getAnonymousLogger());
        var config = new YamlConfiguration(); config.set("resources.mana-source", "EXP_LEVEL");
        when(plugin.getConfig()).thenReturn(config); when(plugin.color(anyString())).thenAnswer(a -> a.getArgument(0));
        when(plugin.prefixed(anyString())).thenAnswer(a -> a.getArgument(0));
        store = mock(PlayerDataStore.class); when(plugin.data()).thenReturn(store);
        data = new PlayerSkillData(); data.jobId("guardian");
        player = mock(Player.class); var id = UUID.randomUUID(); when(player.getUniqueId()).thenReturn(id);
        when(store.get(id)).thenReturn(data); when(player.isOnline()).thenReturn(true);
        when(player.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
        mana = new AtomicInteger(50); when(player.getLevel()).thenAnswer(a -> mana.get());
        doAnswer(a -> { mana.set(a.getArgument(0)); return null; }).when(player).setLevel(anyInt());
        var folder = Files.createDirectories(dir.resolve("job/guardian"));
        for (String file : List.of("job.yml", "active.yml", "ultimate.yml"))
            Files.copy(Path.of("docs/job-example/guardian", file), folder.resolve(file));
        Files.writeString(folder.resolve("active.yml"), """
                skills:
                  guardian_command:
                    mythic-skill: TestJobCast
                    mana-cost: 20
                    cast-time: 0.4
                    cooldown: 10
                """);
        var server = mock(Server.class); var scheduler = mock(BukkitScheduler.class);
        when(plugin.getServer()).thenReturn(server); when(server.getScheduler()).thenReturn(scheduler);
        scheduled = new ArrayList<>();
        doAnswer(a -> { scheduled.add(a.getArgument(1)); assertEquals(8L, (long) a.getArgument(2)); return null; })
                .when(scheduler).runTaskLater(eq(plugin), any(Runnable.class), anyLong());
        caster = new SkillCastService(plugin); when(plugin.caster()).thenReturn(caster);
        jobs = new JobService(plugin); when(plugin.jobs()).thenReturn(jobs);
    }
    @Test void extractedDefaultsCannotCastOrBeRestoredByLegacyBindingsOrReload() {
        String row=cn.kr.skill.gem.GemService.defaultRow("guardian","guardian_command",false);
        data.extractedDefaults().add(row);
        assertFalse(jobs.trigger(player,SkillTrigger.R));assertTrue(scheduled.isEmpty());assertEquals(50,mana.get());
        when(player.hasPermission("krskill.use")).thenReturn(true);
        assertFalse(jobs.bind(player,"guardian",SkillTrigger.R,"guardian_command",false));
        plugin.getConfig().set("jobs.mode","multi");data.jobBindingsInitialized(false);jobs.reload();jobs.current(player);
        assertTrue(data.jobBinding(SkillTrigger.R).isEmpty());assertFalse(jobs.trigger(player,SkillTrigger.R));
    }
    @Test void careerAbilityAcceptsMainHandLoreRequirementLikeConfigSkill() throws Exception {
        Files.writeString(dir.resolve("job/guardian/active.yml"), "skills:\n  guardian_command:\n    mythic-skill: TestJobCast\n    main-hand-lore: '[守护武器]'\n");
        jobs.reload();
        assertEquals("[守护武器]", jobs.current(player).active().getFirst().mainHandLore());
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"TestJobCast", "BloodB"})
    void reequippedNativeGemUsesItemLevelInsteadOfOldDefaultLevel(String castName) throws Exception {
        Files.writeString(dir.resolve("job/guardian/active.yml"),"skills:\n  guardian_command:\n    mythic-skill: TestJobCast\n    damage: 'level * 10'\n");jobs.reload();
        var gemService=mock(cn.kr.skill.gem.GemService.class);when(plugin.gems()).thenReturn(gemService);
        var item=mock(org.bukkit.inventory.ItemStack.class);var skill=jobs.current(player).active().getFirst();
        when(gemService.bound(player,SkillTrigger.R)).thenReturn(item);when(gemService.definition(item)).thenReturn(new cn.kr.skill.gem.GemService.Definition("guardian",skill.id(),1,"native",skill));when(gemService.binding(player,SkillTrigger.R)).thenReturn("native-instance");when(gemService.item(player,"native-instance")).thenReturn(item);when(gemService.level(item)).thenReturn(8);
        when(gemService.mythicSkill(player,"native-instance","TestJobCast")).thenReturn(castName);
        when(gemService.injector(eq(player),eq("native-instance"),any())).thenAnswer(a->a.getArgument(2));
        data.extractedDefaults().add(cn.kr.skill.gem.GemService.defaultRow("guardian",skill.id(),false));
        var mythic=mock(MythicBukkit.class);var helper=mock(BukkitAPIHelper.class);when(mythic.getAPIHelper()).thenReturn(helper);
        var variables=mock(io.lumine.mythic.api.skills.SkillMetadata.class,RETURNS_DEEP_STUBS);
        doAnswer(call->{java.util.function.Consumer<io.lumine.mythic.api.skills.SkillMetadata> injector=call.getArgument(4);injector.accept(variables);return true;}).when(helper).castSkill(eq(player),eq(castName),any(),eq(1F),any());
        try(var mocked=mockStatic(MythicBukkit.class)){mocked.when(MythicBukkit::inst).thenReturn(mythic);assertTrue(jobs.trigger(player,SkillTrigger.R));verify(variables.getVariables()).putDouble("temp_0",80D);}
    }
    @Test void extractedRageStillRequiresRageBeforeInvokingMythic() {
        var gemService=mock(cn.kr.skill.gem.GemService.class);when(plugin.gems()).thenReturn(gemService);var item=mock(org.bukkit.inventory.ItemStack.class);var rage=jobs.current(player).ultimate();
        when(gemService.bound(player,SkillTrigger.T)).thenReturn(item);when(gemService.definition(item)).thenReturn(new cn.kr.skill.gem.GemService.Definition("guardian",rage.id(),1,"rage",rage));when(gemService.ultimate(item)).thenReturn(true);when(gemService.binding(player,SkillTrigger.T)).thenReturn("rage-instance");
        plugin.getConfig().set("resources.rage-placeholder","0");
        var mythic=mock(MythicBukkit.class);try(var mocked=mockStatic(MythicBukkit.class)){mocked.when(MythicBukkit::inst).thenReturn(mythic);assertTrue(jobs.trigger(player,SkillTrigger.T));verifyNoInteractions(mythic);assertTrue(scheduled.isEmpty());}
    }
    @Test void newRageGemUsesOwnDefinitionLevelAndRageCost() throws Exception {
        when(plugin.getName()).thenReturn("KrSkill");
        plugin.getConfig().set("resources.rage-attribute-source","job-rage");
        plugin.getConfig().set("resources.rage-placeholder","%ap_nuqi:max%");
        Files.writeString(dir.resolve("job/guardian/rage-gems.yml"),"""
                skills:
                  new_rage:
                    mythic-skill: TestNewRage
                    sx-item: NewRageItem
                    gem-level: 3
                    rage-cost: 75
                    mana-cost: 10
                    damage: 'level * 12'
                """);
        var current=jobs.current(player);
        for(var ability:current.active())data.extractedDefaults().add(cn.kr.skill.gem.GemService.defaultRow(current.id(),ability.id(),false));
        data.extractedDefaults().add(cn.kr.skill.gem.GemService.defaultRow(current.id(),current.ultimate().id(),true));
        var gemService=new cn.kr.skill.gem.GemService(plugin);when(plugin.gems()).thenReturn(gemService);
        var item=mock(org.bukkit.inventory.ItemStack.class);var meta=mock(org.bukkit.inventory.meta.ItemMeta.class);var pdc=mock(PersistentDataContainer.class);
        when(item.hasItemMeta()).thenReturn(true);when(item.getItemMeta()).thenReturn(meta);when(item.getType()).thenReturn(org.bukkit.Material.PAPER);when(meta.getPersistentDataContainer()).thenReturn(pdc);
        Map<String,Object> tags=Map.of("gem-kind","rage","gem-job","guardian","gem-skill","new_rage","gem-instance","new-rage-instance","gem-level",8);
        when(pdc.getOrDefault(any(),any(),any())).thenAnswer(a->tags.getOrDefault(a.<org.bukkit.NamespacedKey>getArgument(0).getKey(),a.getArgument(2)));
        data.gemItems().put("new-rage-instance",item);data.gemBindings().put("guardian:T","new-rage-instance");
        var rage=new java.util.concurrent.atomic.AtomicReference<Double>(100D);
        var mythic=mock(MythicBukkit.class);var helper=mock(BukkitAPIHelper.class);when(mythic.getAPIHelper()).thenReturn(helper);
        var metadata=mock(io.lumine.mythic.api.skills.SkillMetadata.class,RETURNS_DEEP_STUBS);
        doAnswer(a->{a.<java.util.function.Consumer<io.lumine.mythic.api.skills.SkillMetadata>>getArgument(4).accept(metadata);return true;}).when(helper).castSkill(eq(player),eq("TestNewRage"),isNull(),eq(1F),any());
        try(var attributes=mockStatic(cn.kr.skill.service.AttributePlusVariableService.class);var mocked=mockStatic(MythicBukkit.class)) {
            mocked.when(MythicBukkit::inst).thenReturn(mythic);
            attributes.when(()->cn.kr.skill.service.AttributePlusVariableService.read(player,"nuqi","max")).thenAnswer(a->Optional.of(rage.get()));
            attributes.when(()->cn.kr.skill.service.AttributePlusVariableService.writeAttributeSource(eq(player),eq("job-rage"),eq("nuqi"),anyDouble())).thenAnswer(a->{rage.set(a.getArgument(3));return true;});
            assertTrue(jobs.trigger(player,SkillTrigger.T));assertEquals(25D,rage.get());assertEquals(40,mana.get());
            verify(metadata.getVariables()).putDouble("temp_0",96D);
            assertTrue(jobs.trigger(player,SkillTrigger.T));assertEquals(25D,rage.get());assertEquals(40,mana.get());
            verify(helper,times(1)).castSkill(eq(player),eq("TestNewRage"),isNull(),eq(1F),any());
        }
    }
    @Test void delaysManaAndSkillAndLocksAttackUntilCompletion() {
        var mythic = mock(MythicBukkit.class); var helper = mock(BukkitAPIHelper.class); when(mythic.getAPIHelper()).thenReturn(helper);
        when(helper.castSkill(player, "TestJobCast", null, 1.0F)).thenReturn(true);
        try (var mocked = mockStatic(MythicBukkit.class)) {
            mocked.when(MythicBukkit::inst).thenReturn(mythic);
            assertTrue(jobs.trigger(player, SkillTrigger.R)); assertTrue(jobs.isCasting(player));
            assertEquals(50, mana.get()); verifyNoInteractions(helper);
            var weapons = mock(WeaponService.class); when(plugin.weapons()).thenReturn(weapons);
            assertTrue(caster.trigger(player, SkillTrigger.LEFT)); assertFalse(caster.trigger(player, SkillTrigger.SHIFT_LEFT));
            verifyNoInteractions(weapons);
            jobs.trigger(player, SkillTrigger.R); assertEquals(1, scheduled.size());
            scheduled.getFirst().run(); assertEquals(30, mana.get()); assertFalse(jobs.isCasting(player));
            verify(helper).castSkill(player, "TestJobCast", null, 1.0F);
            jobs.trigger(player, SkillTrigger.R); assertEquals(1, scheduled.size()); // Skill cooldown starts on completion.
        }
    }
    @Test void insufficientManaDoesNotScheduleAndRechecksAtCompletion() {
        mana.set(19); jobs.trigger(player, SkillTrigger.R); assertTrue(scheduled.isEmpty()); assertFalse(jobs.isCasting(player));
        mana.set(50); jobs.trigger(player, SkillTrigger.R); mana.set(10); scheduled.getFirst().run();
        assertEquals(10, mana.get()); assertFalse(jobs.isCasting(player));
        mana.set(50); jobs.trigger(player, SkillTrigger.R); assertEquals(2, scheduled.size());
    }
    @Test void synchronousBossRefreshAlsoClearsTheSkillThatDeliveredTheKill() {
        var mythic = mock(MythicBukkit.class); var helper = mock(BukkitAPIHelper.class); when(mythic.getAPIHelper()).thenReturn(helper);
        when(helper.castSkill(player, "TestJobCast", null, 1.0F)).thenAnswer(a -> { jobs.resetCooldowns(player.getUniqueId()); return true; });
        try (var mocked = mockStatic(MythicBukkit.class)) {
            mocked.when(MythicBukkit::inst).thenReturn(mythic);
            jobs.trigger(player, SkillTrigger.R); scheduled.getFirst().run();
            jobs.trigger(player, SkillTrigger.R); assertEquals(2, scheduled.size());
        }
    }
    @Test void failedMythicSkillRefundsManaAndUnlocks() {
        var mythic = mock(MythicBukkit.class); var helper = mock(BukkitAPIHelper.class); when(mythic.getAPIHelper()).thenReturn(helper);
        try (var mocked = mockStatic(MythicBukkit.class)) {
            mocked.when(MythicBukkit::inst).thenReturn(mythic);
            jobs.trigger(player, SkillTrigger.R); scheduled.getFirst().run();
            assertEquals(50, mana.get()); assertFalse(jobs.isCasting(player));
            jobs.trigger(player, SkillTrigger.R); assertEquals(2, scheduled.size());
        }
    }
    @Test void reloadScopeChangeQuitAndDeathCancelPendingWithoutCost() {
        for (int i = 0; i < 4; i++) {
            jobs.trigger(player, SkillTrigger.R); Runnable pending = scheduled.getLast();
            switch (i) {
                case 0 -> jobs.reload();
                case 1 -> caster.changeScope(player.getUniqueId());
                case 2 -> jobs.onQuit(new org.bukkit.event.player.PlayerQuitEvent(player, ""));
                case 3 -> { var event = mock(org.bukkit.event.entity.PlayerDeathEvent.class); when(event.getEntity()).thenReturn(player); jobs.onDeath(event); }
            }
            assertFalse(jobs.isCasting(player)); pending.run(); assertEquals(50, mana.get());
        }
    }
    @Test void changingJobOrGoingOfflinePreventsDelayedCast() {
        jobs.trigger(player, SkillTrigger.R); data.jobId("other"); scheduled.getFirst().run();
        assertEquals(50, mana.get()); assertFalse(jobs.isCasting(player));
        data.jobId("guardian"); jobs.trigger(player, SkillTrigger.R); when(player.isOnline()).thenReturn(false);
        scheduled.getLast().run(); assertEquals(50, mana.get()); assertFalse(jobs.isCasting(player));
    }
    @Test void parsesCostsAndRejectsNegativeCastTime() throws Exception {
        var skill = jobs.current(player).active().getFirst(); assertEquals(20, skill.manaCost()); assertEquals(0.4, skill.castTime());
        assertEquals(0, jobs.current(player).ultimate().manaCost());
        Files.writeString(dir.resolve("job/guardian/active.yml"), "skills:\n  guardian_command:\n    mythic-skill: Broken\n    cast-time: -1\n");
        jobs.reload(); assertTrue(jobs.ids().isEmpty());
    }
    @Test void injectsFormulaIntoPerCastMetadataAtCompletion() throws Exception {
        Files.writeString(dir.resolve("job/guardian/active.yml"), "skills:\n  guardian_command:\n    mythic-skill: TestJobCast\n    mana-cost: 20\n    cast-time: 0.4\n    damage: '(level*0.16+2)*%ap_bonus:max%'\n    damage1: '(level+1)*3'\n"); jobs.reload();
        var mythic = mock(MythicBukkit.class); var helper = mock(BukkitAPIHelper.class); when(mythic.getAPIHelper()).thenReturn(helper);
        var observed = new ArrayList<io.lumine.mythic.core.skills.variables.VariableRegistry>();
        when(helper.castSkill(eq(player), eq("TestJobCast"), isNull(), eq(1.0F), any())).thenAnswer(a -> {
            var metadata = mock(io.lumine.mythic.api.skills.SkillMetadata.class);
            var variables = mock(io.lumine.mythic.core.skills.variables.VariableRegistry.class); when(metadata.getVariables()).thenReturn(variables);
            java.util.function.Consumer<io.lumine.mythic.api.skills.SkillMetadata> callback = a.getArgument(4); callback.accept(metadata); observed.add(variables); return true;
        });
        try (var attributes = mockStatic(cn.kr.skill.service.AttributePlusVariableService.class); var mocked = mockStatic(MythicBukkit.class)) {
            mocked.when(MythicBukkit::inst).thenReturn(mythic);
            attributes.when(() -> cn.kr.skill.service.AttributePlusVariableService.resolveVariables(player, "%ap_bonus:max%")).thenReturn("10");
            jobs.trigger(player, SkillTrigger.R);
            data.jobSkillLevels().put(JobProgression.identity(jobs.current(player), jobs.current(player).active().getFirst(), false), 5);
            scheduled.getFirst().run(); verify(observed.getFirst()).putDouble(eq("temp_0"), doubleThat(value -> Math.abs(value - 28) < 1e-9));
            verify(observed.getFirst()).putDouble(eq("temp_1"), doubleThat(value -> Math.abs(value - 18) < 1e-9)); assertEquals(30, mana.get());
            jobs.trigger(player, SkillTrigger.R); scheduled.getLast().run();
            assertEquals(2, observed.size()); assertNotSame(observed.get(0), observed.get(1));
        }
    }
    @Test void invalidFormulaResultDoesNotConsumeResourcesOrStartCooldown() throws Exception {
        Files.writeString(dir.resolve("job/guardian/active.yml"), "skills:\n  guardian_command:\n    mythic-skill: TestJobCast\n    mana-cost: 20\n    cast-time: 0.4\n    damage: '1/(level-1)'\n"); jobs.reload();
        var mythic = mock(MythicBukkit.class); try (var mocked = mockStatic(MythicBukkit.class)) {
            mocked.when(MythicBukkit::inst).thenReturn(mythic);
            jobs.trigger(player, SkillTrigger.R); scheduled.getFirst().run(); assertEquals(50, mana.get()); verifyNoInteractions(mythic);
            jobs.trigger(player, SkillTrigger.R); assertEquals(2, scheduled.size());
        }
    }
    @Test void ultimateConsumesBothManaAndRageAfterCastTime() throws Exception {
        plugin.getConfig().set("resources.rage-attribute-source", "job-rage");
        plugin.getConfig().set("resources.rage-placeholder", "%ap_nuqi:max%");
        Files.writeString(dir.resolve("job/guardian/ultimate.yml"), """
                skills:
                  ultimate:
                    mythic-skill: TestUltimate
                    rage-cost: 100
                    mana-cost: 25
                    cast-time: 0.4
                """);
        var jobYaml = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(dir.resolve("job/guardian/job.yml").toFile());
        jobYaml.set("rage-skill", "ultimate"); jobYaml.save(dir.resolve("job/guardian/job.yml").toFile()); jobs.reload();
        var rage = new java.util.concurrent.atomic.AtomicReference<Double>(100.0);
        var mythic = mock(MythicBukkit.class); var helper = mock(BukkitAPIHelper.class); when(mythic.getAPIHelper()).thenReturn(helper);
        when(helper.castSkill(player, "TestUltimate", null, 1.0F)).thenReturn(true);
        try (var attributes = mockStatic(cn.kr.skill.service.AttributePlusVariableService.class);
             var mocked = mockStatic(MythicBukkit.class)) {
            attributes.when(() -> cn.kr.skill.service.AttributePlusVariableService.read(player, "nuqi", "max"))
                    .thenAnswer(a -> Optional.of(rage.get()));
            attributes.when(() -> cn.kr.skill.service.AttributePlusVariableService.writeAttributeSource(eq(player), eq("job-rage"), eq("nuqi"), anyDouble()))
                    .thenAnswer(a -> { rage.set(a.getArgument(3)); return true; });
            mocked.when(MythicBukkit::inst).thenReturn(mythic);
            jobs.trigger(player, SkillTrigger.T); assertTrue(jobs.isCasting(player));
            assertEquals(100.0, rage.get()); assertEquals(50, mana.get());
            scheduled.getFirst().run(); assertEquals(0.0, rage.get()); assertEquals(25, mana.get());
            verify(helper).castSkill(player, "TestUltimate", null, 1.0F); assertFalse(jobs.isCasting(player));
        }
    }

    @Test void uniqueReplacementCastsBWithOriginalManaCooldownAndCastTime() {
        var gems=mock(cn.kr.skill.gem.GemService.class);when(plugin.gems()).thenReturn(gems);
        String row=cn.kr.skill.gem.GemService.defaultRow("guardian","guardian_command",false);
        when(gems.mythicSkill(player,row,"TestJobCast")).thenReturn("BloodB");
        var mythic=mock(MythicBukkit.class);var helper=mock(BukkitAPIHelper.class);when(mythic.getAPIHelper()).thenReturn(helper);
        when(helper.castSkill(player,"BloodB",null,1F)).thenReturn(true);
        try(var mocked=mockStatic(MythicBukkit.class)) {
            mocked.when(MythicBukkit::inst).thenReturn(mythic);
            jobs.trigger(player,SkillTrigger.R);assertEquals(1,scheduled.size());assertEquals(50,mana.get());verifyNoInteractions(helper);
            scheduled.getFirst().run();verify(helper).castSkill(player,"BloodB",null,1F);verify(helper,never()).castSkill(player,"TestJobCast",null,1F);assertEquals(30,mana.get());
            jobs.trigger(player,SkillTrigger.R);assertEquals(1,scheduled.size());
        }
    }
    @Test void failedReplacementRefundsOriginalManaAndAllowsRetry() {
        var gems=mock(cn.kr.skill.gem.GemService.class);when(plugin.gems()).thenReturn(gems);
        when(gems.mythicSkill(eq(player),anyString(),eq("TestJobCast"))).thenReturn("MissingB");
        var mythic=mock(MythicBukkit.class);var helper=mock(BukkitAPIHelper.class);when(mythic.getAPIHelper()).thenReturn(helper);
        try(var mocked=mockStatic(MythicBukkit.class)) {
            mocked.when(MythicBukkit::inst).thenReturn(mythic);jobs.trigger(player,SkillTrigger.R);scheduled.getFirst().run();
            assertEquals(50,mana.get());jobs.trigger(player,SkillTrigger.R);assertEquals(2,scheduled.size());
        }
    }

    @Test void uniqueReplacementAlsoPassesThroughMechanismsWithOriginalSkillIdentity() {
        var gems=mock(cn.kr.skill.gem.GemService.class);when(plugin.gems()).thenReturn(gems);
        when(gems.mythicSkill(eq(player),anyString(),eq("TestJobCast"))).thenReturn("BloodB");
        var mechanisms=mock(cn.kr.skill.mechanism.MechanismService.class);when(plugin.mechanisms()).thenReturn(mechanisms);
        when(mechanisms.cast(eq(player),eq("guardian:guardian_command"),eq("BloodB"),eq("JOB"),eq(""),anySet(),isNull())).thenReturn(true);
        jobs.trigger(player,SkillTrigger.R);scheduled.getFirst().run();
        verify(mechanisms).cast(eq(player),eq("guardian:guardian_command"),eq("BloodB"),eq("JOB"),eq(""),anySet(),isNull());assertEquals(30,mana.get());
    }

    @Test void normalSkillOnVActuallyCastsAndHudUsesItsIconAfterRageRemoval() throws Exception {
        plugin.getConfig().set("jobs.rage.enabled",false);plugin.getConfig().set("jobs.mode","multi");jobs.reload();
        when(player.hasPermission("krskill.use")).thenReturn(true);assertTrue(jobs.bind(player,"guardian",SkillTrigger.V,"guardian_command",false));
        var views = mock(dev.twilight.bukkit.api.TwilightModules.Endpoint.class);
        when(plugin.views()).thenReturn(views); when(views.ready(player)).thenReturn(true);
        var hud=new cn.kr.skill.service.SkillHudService(plugin);var send=hud.getClass().getDeclaredMethod("send",Player.class);send.setAccessible(true);send.invoke(hud,player);
        var snapshot=org.mockito.ArgumentCaptor.forClass(com.google.gson.JsonObject.class);
        verify(views).publish(eq(player),eq("skills"),snapshot.capture());
        var slots=snapshot.getValue().getAsJsonArray("slots");
        var v=slots.asList().stream().map(com.google.gson.JsonElement::getAsJsonObject).filter(s->s.get("trigger").getAsString().equals("V")).findFirst().orElseThrow();
        assertEquals("guardian_command",v.get("id").getAsString());assertFalse(v.has("empty"));
        var mythic=mock(MythicBukkit.class);var helper=mock(BukkitAPIHelper.class);when(mythic.getAPIHelper()).thenReturn(helper);when(helper.castSkill(player,"TestJobCast",null,1F)).thenReturn(true);
        try(var mocked=mockStatic(MythicBukkit.class)) {
            mocked.when(MythicBukkit::inst).thenReturn(mythic);assertTrue(jobs.trigger(player,SkillTrigger.V));scheduled.getFirst().run();
            verify(helper).castSkill(player,"TestJobCast",null,1F);assertEquals(30,mana.get());
        }
    }
}
