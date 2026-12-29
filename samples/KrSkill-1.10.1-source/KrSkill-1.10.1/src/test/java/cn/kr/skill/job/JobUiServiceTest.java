package cn.kr.skill.job;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.data.*;
import com.google.gson.*;
import org.bukkit.Server;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import dev.twilight.bukkit.api.TwilightModules;
import java.util.function.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JobUiServiceTest {
    @TempDir Path dir;
    KrSkillPlugin plugin; Player player; PlayerSkillData data; PlayerDataStore store; JobUiService ui; JobService jobs;
    TwilightModules.Endpoint views = mock(TwilightModules.Endpoint.class);
    Map<String, BiConsumer<Player, JsonObject>> actions;
    Consumer<Player> reset;
    JsonObject state; AtomicLong clock = new AtomicLong(1000);
    @BeforeEach void setup() throws Exception {
        plugin = mock(KrSkillPlugin.class); when(plugin.getDataFolder()).thenReturn(dir.toFile()); when(plugin.getLogger()).thenReturn(java.util.logging.Logger.getAnonymousLogger());
        var config = new YamlConfiguration(); config.set("jobs.mode", "multi"); config.set("jobs.leveling.max-level", 10);
        config.set("jobs.leveling.player-level-placeholder", "100"); config.set("jobs.leveling.required-player-levels.2", 10); config.set("jobs.leveling.required-player-levels.3", 20);
        when(plugin.getConfig()).thenReturn(config); when(plugin.color(anyString())).thenAnswer(a -> a.getArgument(0));
        var server = mock(Server.class); when(plugin.getServer()).thenReturn(server);
        player = mock(Player.class); when(player.getUniqueId()).thenReturn(UUID.randomUUID()); when(player.hasPermission("krskill.use")).thenReturn(true);
        when(player.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class)); when(server.getPlayer(player.getUniqueId())).thenReturn(player);
        store = mock(PlayerDataStore.class); when(plugin.data()).thenReturn(store);
        data = new PlayerSkillData(); data.jobId("guardian"); data.skillPoints(5); when(store.get(player.getUniqueId())).thenAnswer(a -> data);
        var folder = Files.createDirectories(dir.resolve("job/guardian"));
        for (String file : List.of("job.yml", "active.yml", "ultimate.yml")) Files.copy(Path.of("docs/job-example/guardian",file),folder.resolve(file));
        jobs = new JobService(plugin); when(plugin.jobs()).thenReturn(jobs);
        ui = new JobUiService(plugin, clock::get);
        TwilightModules modules = mock(TwilightModules.class);
        when(modules.registerHtml(eq(plugin), eq("krskill"), eq(2), anyMap(), any(), any(), any())).thenAnswer(call -> {
            actions = call.getArgument(3); reset = call.getArgument(5); return views;
        });
        var endpoint = ui.register(modules); when(plugin.views()).thenReturn(endpoint);
        when(views.ready(player)).thenReturn(true);
        when(views.publish(eq(player), eq("jobs"), any())).thenAnswer(call -> { state = call.getArgument(2); return true; });
        assertTrue(ui.open(player));
    }
    void send(JsonObject json) {
        clock.addAndGet(100);
        actions.get("press".equals(json.get("action").getAsString()) ? "press" : "job").accept(player, json);
    }
    @Test void revocationInvalidatesOldJobsEvenAfterReactivation() {
        var stale = request(1);
        reset.accept(player);
        when(views.ready(player)).thenReturn(false);
        assertFalse(ui.open(player));
        when(views.ready(player)).thenReturn(true);
        send(stale);
        assertEquals(5, data.skillPoints());
        assertTrue(ui.open(player));
        send(stale);
        assertEquals(5, data.skillPoints());
    }
    @Test void rollOnlyAcceptsKnownDirections() {
        var combat = mock(cn.kr.skill.combat.CombatService.class);
        when(plugin.combat()).thenReturn(combat);
        var args = new JsonObject();
        args.addProperty("direction", "unexpected"); actions.get("roll").accept(player, args);
        verifyNoInteractions(combat);
        args.addProperty("direction", "left"); actions.get("roll").accept(player, args);
        verify(combat).roll(player, "left");
    }
    JsonObject request(long number) {
        JsonObject request=new JsonObject(); request.addProperty("action","upgrade"); request.addProperty("session",state.get("session").getAsString());
        request.addProperty("revision",state.get("revision").getAsLong()); request.addProperty("request",number); request.addProperty("job","guardian"); request.addProperty("skill","guardian_command"); request.addProperty("ultimate",false); return request;
    }
    @Test void standaloneCareerCommandUsesSeparateViewWithoutChangingCareer() {
        assertTrue(ui.openJobs(player));assertEquals("jobs",state.get("view").getAsString());
        assertEquals("guardian",data.jobId());
        assertTrue(ui.open(player));assertEquals("",state.get("view").getAsString());
        assertEquals("guardian",data.jobId());
    }
    @Test void rejectsDuplicatesAndOldVersionsEvenWithEnoughPoints() {
        var first=request(1); send(first); assertEquals(4,data.skillPoints()); send(first); assertEquals(4,data.skillPoints());
        var stale=request(2); stale.addProperty("revision",0); send(stale); assertEquals(4,data.skillPoints());
        send(request(3)); assertEquals(3,data.skillPoints());
    }
    @Test void externalPointChangeInvalidatesDisplayedRevision() {
        var before=request(1); data.skillPoints(9); send(before); assertEquals(9,data.skillPoints());
        assertTrue(state.get("message").getAsString().contains("更新"));
        send(request(2)); assertEquals(8,data.skillPoints());
    }
    @Test void profileReplacementAndPermissionLossRejectOldSession() {
        var before=request(1); var previous=data; data=new PlayerSkillData(); data.jobId("guardian"); data.skillPoints(50);
        send(before); assertTrue(state.get("closed").getAsBoolean()); assertEquals(50,data.skillPoints()); assertEquals(5,previous.skillPoints());
        when(player.hasPermission("krskill.use")).thenReturn(false); assertFalse(ui.open(player));
    }
    @Test void validatesJobSkillAndSlotBeforeMutation() {
        var unknown=request(1); unknown.addProperty("job","missing"); send(unknown); assertEquals(5,data.skillPoints());
        var invalid=request(2); invalid.addProperty("skill","missing"); send(invalid); assertEquals(5,data.skillPoints());
        var bind=request(3); bind.addProperty("action","bind"); bind.addProperty("trigger","V"); send(bind);
        assertNotEquals("guardian_command",data.jobBinding(cn.kr.skill.model.SkillTrigger.V).orElse(""));
    }
    @Test void unifiedLearnedWeaponAndJobBindingsReplaceOneAnother() {
        var registry=mock(cn.kr.skill.config.SkillRegistry.class); when(plugin.skills()).thenReturn(registry);
        var learned=mock(cn.kr.skill.model.SkillDefinition.class); var weapon=mock(cn.kr.skill.model.SkillDefinition.class);
        for(var skill:List.of(learned,weapon)) {
            when(skill.mode()).thenReturn(cn.kr.skill.model.SkillMode.ACTIVE); when(skill.lore()).thenReturn(List.of("说明"));
        }
        when(learned.id()).thenReturn("learned"); when(learned.display()).thenReturn("学习技能");
        when(weapon.id()).thenReturn("weapon"); when(weapon.display()).thenReturn("武器技能");
        when(registry.get("learned")).thenReturn(Optional.of(learned)); when(registry.get("weapon")).thenReturn(Optional.of(weapon));
        data.learnedSkills().add("learned");
        try(var scanner=mockStatic(cn.kr.skill.service.EquipmentSkillScanner.class)) {
            scanner.when(()->cn.kr.skill.service.EquipmentSkillScanner.scan(plugin,player)).thenReturn(Set.of("weapon"));
            ui.open(player); assertEquals(7,state.getAsJsonArray("slots").size());
            assertTrue(state.getAsJsonArray("skills").asList().stream().anyMatch(value->value.getAsJsonObject().get("source").getAsString().equals("LEARNED")));
            assertTrue(state.getAsJsonArray("skills").asList().stream().anyMatch(value->value.getAsJsonObject().get("source").getAsString().equals("EQUIPMENT")));
            var bind=request(1); bind.addProperty("action","bind"); bind.addProperty("source","LEARNED"); bind.addProperty("skill","learned"); bind.addProperty("trigger","Q"); send(bind);
            assertEquals("learned",data.binding(cn.kr.skill.model.SkillSource.LEARNED,cn.kr.skill.model.SkillTrigger.Q).orElseThrow());
            bind=request(2); bind.addProperty("action","bind"); bind.addProperty("source","EQUIPMENT"); bind.addProperty("skill","weapon"); bind.addProperty("trigger","Q"); send(bind);
            assertTrue(data.binding(cn.kr.skill.model.SkillSource.LEARNED,cn.kr.skill.model.SkillTrigger.Q).isEmpty());
            assertEquals("weapon",data.binding(cn.kr.skill.model.SkillSource.EQUIPMENT,cn.kr.skill.model.SkillTrigger.Q).orElseThrow());
            bind=request(3); bind.addProperty("action","bind"); bind.addProperty("source","JOB"); bind.addProperty("trigger","Q"); send(bind);
            assertEquals("guardian_command",data.jobBinding(cn.kr.skill.model.SkillTrigger.Q).orElseThrow());
            assertTrue(data.binding(cn.kr.skill.model.SkillSource.EQUIPMENT,cn.kr.skill.model.SkillTrigger.Q).isEmpty());
            bind=request(4); bind.addProperty("action","bind"); bind.addProperty("source","LEARNED"); bind.addProperty("skill","learned"); bind.addProperty("trigger","R"); send(bind);
            assertTrue(data.jobBinding(cn.kr.skill.model.SkillTrigger.R).isEmpty());
            assertEquals("LEARNED",state.getAsJsonObject("bindings").getAsJsonObject("R").get("source").getAsString());
            var clear=request(5); clear.addProperty("action","unbind"); clear.addProperty("trigger","R"); send(clear);
            assertFalse(state.getAsJsonObject("bindings").has("R")); assertTrue(data.jobBinding(cn.kr.skill.model.SkillTrigger.R).isEmpty());
        }
    }
    @Test void rejectsUnownedRemovedEquipmentAndRetiredSlots() {
        var registry=mock(cn.kr.skill.config.SkillRegistry.class); when(plugin.skills()).thenReturn(registry);
        try(var scanner=mockStatic(cn.kr.skill.service.EquipmentSkillScanner.class)) {
            scanner.when(()->cn.kr.skill.service.EquipmentSkillScanner.scan(plugin,player)).thenReturn(Set.of()); ui.open(player);
            for(String source:List.of("LEARNED","EQUIPMENT")) {
                var bind=request(source.equals("LEARNED")?1:2); bind.addProperty("action","bind"); bind.addProperty("source",source); bind.addProperty("skill","not_owned"); bind.addProperty("trigger","Q"); send(bind);
                assertTrue(data.binding(cn.kr.skill.model.SkillSource.LEARNED,cn.kr.skill.model.SkillTrigger.Q).isEmpty());
                assertTrue(data.binding(cn.kr.skill.model.SkillSource.EQUIPMENT,cn.kr.skill.model.SkillTrigger.Q).isEmpty());
            }
            long sequence=3;
            for(String retired:List.of("LEFT","RIGHT","SHIFT_LEFT","SHIFT_RIGHT","SWITCH_F")) {
                var bind=request(sequence++); bind.addProperty("action","bind"); bind.addProperty("trigger",retired); send(bind);
                assertTrue(data.jobBinding(cn.kr.skill.model.SkillTrigger.valueOf(retired)).isEmpty());
            }
        }
    }
    @Test void gemOperationsRequireCurrentRevisionAndCannotReplayOrRunWithoutConsent() {
        var gems=mock(cn.kr.skill.gem.GemService.class); when(plugin.gems()).thenReturn(gems);when(gems.state(player)).thenReturn(Map.of("rows",List.of(),"catalog",List.of(),"inventory",List.of(),"levels",List.of()));when(gems.operate(any(),anyString(),anyString(),anyInt(),anyInt(),anyInt(),anyString(),anyString())).thenReturn("更新完成");ui.open(player);
        var exchange=request(1);exchange.addProperty("action","gem-redeem");exchange.addProperty("gemLevel",8);exchange.addProperty("trigger","R");send(exchange);verify(gems).operate(player,"gem-redeem","",-1,-1,8,"guardian_command","R");send(exchange);verify(gems,times(1)).operate(any(),anyString(),anyString(),anyInt(),anyInt(),anyInt(),anyString(),anyString());
        var old=request(2);old.addProperty("action","gem-redeem");when(views.ready(player)).thenReturn(false);send(old);when(views.ready(player)).thenReturn(true);verify(gems,times(1)).operate(any(),anyString(),anyString(),anyInt(),anyInt(),anyInt(),anyString(),anyString());
        var stale=request(3);stale.addProperty("action","gem-redeem");stale.addProperty("revision",-1);send(stale);verify(gems,times(1)).operate(any(),anyString(),anyString(),anyInt(),anyInt(),anyInt(),anyString(),anyString());
    }
    @Test void attackScreenUsesTheExistingSessionRevisionAndRejectsReplayAndProfileReplacement() {
        var attacks=mock(cn.kr.skill.weapon.BasicAttackService.class);when(plugin.basicAttacks()).thenReturn(attacks);when(attacks.state(player)).thenReturn(Map.of("types",List.of(),"attacks",List.of(),"heldType",""));when(attacks.equip(player,"slash")).thenReturn("装配完成");
        assertTrue(ui.openAttacks(player));assertEquals("attacks",state.get("view").getAsString());
        var equip=request(1);equip.addProperty("action","attack-equip");equip.addProperty("attack","slash");send(equip);verify(attacks).equip(player,"slash");send(equip);verify(attacks,times(1)).equip(player,"slash");
        var stale=request(2);stale.addProperty("action","attack-equip");stale.addProperty("attack","slash");stale.addProperty("revision",-1);send(stale);verify(attacks,times(1)).equip(player,"slash");
        var pending=request(3);pending.addProperty("action","attack-equip");pending.addProperty("attack","slash");data=new PlayerSkillData();send(pending);verify(attacks,times(1)).equip(player,"slash");assertTrue(state.get("closed").getAsBoolean());
    }
    @Test void chunksLargeSnapshotsAndDoesNotAutoReequipClearedSlots() throws Exception {
        var yaml=YamlConfiguration.loadConfiguration(dir.resolve("job/guardian/job.yml").toFile());
        yaml.set("description",List.of("长介绍".repeat(12000))); yaml.save(dir.resolve("job/guardian/job.yml").toFile()); jobs.reload();
        data.clearJobBindings(); data.jobBindingsInitialized(true); assertTrue(ui.open(player));
        assertTrue(state.getAsJsonArray("jobs").get(0).getAsJsonObject().getAsJsonArray("description").get(0).getAsString().length()>24000);
        assertTrue(data.jobBindings().isEmpty());
    }

    @Test void disablingRageRemovesStaleSlotAndAllowsNormalVBindingInSnapshot() {
        assertTrue(data.jobBinding(cn.kr.skill.model.SkillTrigger.V).isPresent());
        plugin.getConfig().set("jobs.rage.enabled",false);jobs.reload();ui.open(player);
        assertFalse(state.get("rageEnabled").getAsBoolean());assertEquals("",state.get("rageTrigger").getAsString());
        assertFalse(state.getAsJsonObject("bindings").has("V"));assertTrue(data.jobBinding(cn.kr.skill.model.SkillTrigger.V).isEmpty());
        assertTrue(state.getAsJsonArray("skills").asList().stream().noneMatch(v->v.getAsJsonObject().get("ultimate").getAsBoolean()));
        assertTrue(state.getAsJsonArray("slots").asList().stream().anyMatch(v->v.getAsString().equals("V")));
        var bind=request(1);bind.addProperty("action","bind");bind.addProperty("trigger","V");send(bind);
        assertEquals("guardian_command",data.jobBinding(cn.kr.skill.model.SkillTrigger.V).orElseThrow());
        assertFalse(state.getAsJsonObject("bindings").getAsJsonObject("V").get("ultimate").getAsBoolean());
    }
    @Test void deletingUltimateFileKeepsProfessionAndFreesVWithoutPlaceholder() throws Exception {
        Files.delete(dir.resolve("job/guardian/ultimate.yml"));jobs.reload();ui.open(player);
        assertNotNull(jobs.current(player));assertNull(jobs.current(player).ultimate());assertFalse(jobs.isRageKey(player,cn.kr.skill.model.SkillTrigger.V));
        assertFalse(state.get("rageEnabled").getAsBoolean());assertFalse(state.getAsJsonObject("bindings").has("V"));
        var bind=request(1);bind.addProperty("action","bind");bind.addProperty("trigger","V");send(bind);
        assertEquals("guardian_command",data.jobBinding(cn.kr.skill.model.SkillTrigger.V).orElseThrow());
    }
    @Test void disabledUltimateEntryAndExplicitNoneBothFreeV() throws Exception {
        var file=dir.resolve("job/guardian/ultimate.yml");var yaml=YamlConfiguration.loadConfiguration(file.toFile());
        yaml.set("skills.guardian_bombardment.enabled",false);yaml.save(file.toFile());jobs.reload();ui.open(player);
        assertFalse(state.get("rageEnabled").getAsBoolean());assertNull(jobs.current(player).ultimate());
        var jobFile=dir.resolve("job/guardian/job.yml");yaml=YamlConfiguration.loadConfiguration(jobFile.toFile());yaml.set("rage-skill","none");yaml.save(jobFile.toFile());
        jobs.reload();ui.open(player);assertFalse(state.get("rageEnabled").getAsBoolean());assertFalse(jobs.rageEnabled("guardian"));
    }
    @Test void ordinarySkillOnVSurvivesReloadAndCareerRoundTripWithRageOff() {
        plugin.getConfig().set("jobs.rage.enabled",false);jobs.reload();jobs.current(player);
        assertTrue(jobs.bind(player,"guardian",cn.kr.skill.model.SkillTrigger.V,"guardian_command",false));
        jobs.reload();assertEquals("guardian_command",jobs.current(player).active().getFirst().id());
        var yaml=new YamlConfiguration();PlayerSkillCodec.write(yaml,data);data=PlayerSkillCodec.read(yaml);ui.open(player);
        assertEquals("guardian_command",state.getAsJsonObject("bindings").getAsJsonObject("V").get("id").getAsString());
        assertFalse(state.getAsJsonObject("bindings").getAsJsonObject("V").get("ultimate").getAsBoolean());
    }

    @Test void directPressBypassesChatAndServerLimitsBursts() {
        var caster = mock(cn.kr.skill.service.SkillCastService.class);
        when(plugin.caster()).thenReturn(caster);
        var first = new JsonObject(); first.addProperty("action", "press"); first.addProperty("trigger", "R"); send(first);
        verify(caster).trigger(player, cn.kr.skill.model.SkillTrigger.R);
        for (int i = 0; i < 9; i++) { clock.addAndGet(90); var next = new JsonObject(); next.addProperty("action", "press"); next.addProperty("trigger", "R"); actions.get("press").accept(player, next); }
        var overflow = new JsonObject(); overflow.addProperty("action", "press"); overflow.addProperty("trigger", "R"); clock.addAndGet(90); actions.get("press").accept(player, overflow);
        verify(caster, times(10)).trigger(player, cn.kr.skill.model.SkillTrigger.R);
    }
}
