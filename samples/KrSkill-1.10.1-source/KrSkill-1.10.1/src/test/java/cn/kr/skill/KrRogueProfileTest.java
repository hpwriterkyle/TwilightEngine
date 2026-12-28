package cn.kr.skill;
import cn.kr.skill.data.*;
import cn.kr.skill.model.*;
import cn.kr.skill.service.EquipmentSkillScanner;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class KrRogueProfileTest {
    @TempDir Path dir;
    KrSkillPlugin plugin;PlayerDataStore store;Player player;UUID id;boolean isolated;
    @BeforeEach void setup(){
        plugin=mock(KrSkillPlugin.class);when(plugin.getDataFolder()).thenReturn(dir.toFile());when(plugin.getLogger()).thenReturn(java.util.logging.Logger.getAnonymousLogger());
        Server server=mock(Server.class);when(plugin.getServer()).thenReturn(server);when(plugin.getConfig()).thenReturn(new YamlConfiguration());when(plugin.color(anyString())).thenAnswer(a->a.getArgument(0));
        id=UUID.randomUUID();player=mock(Player.class);when(player.getUniqueId()).thenReturn(id);when(server.getPlayer(id)).thenReturn(player);
        when(player.hasMetadata("krrogue-isolated")).thenAnswer(a->isolated);when(player.getPersistentDataContainer()).thenReturn(mock(org.bukkit.persistence.PersistentDataContainer.class));
        store=new PlayerDataStore(plugin);when(plugin.data()).thenReturn(store);
    }
    @AfterEach void cleanup(){store.endRun(id);}
    @Test void runSkillsBindingsAndCooldownsNeverOverwriteOutsideProfile() throws Exception {
        var outside=store.get(id);outside.learnedSkills().add("outside");outside.bind(SkillSource.LEARNED,SkillTrigger.Q,"outside");store.save(id);store.save();
        isolated=true;assertTrue(KrRogueGuard.blocked(player));assertTrue(store.get(id).learnedSkills().isEmpty());
        var state=new YamlConfiguration();UUID instance=UUID.randomUUID();var saves=new java.util.concurrent.atomic.AtomicInteger();store.beginRun(id,instance,state,saves::incrementAndGet);
        assertFalse(KrRogueGuard.blocked(player));assertTrue(store.get(id).learnedSkills().isEmpty());assertFalse(store.syncDefaults(id));
        var profile=new YamlConfiguration();profile.set("learned",List.of("local"));profile.set("bindings.learned.Q","local");profile.set("equipment-auto-trigger","RIGHT");store.grantClass(id,profile);
        store.runCooldown(id,"EQUIPMENT:staff",123456789L);store.get(id).learnedSkills().add("local_upgrade");store.save(id);store.save();
        assertEquals("local",store.get(id).binding(SkillSource.LEARNED,SkillTrigger.Q).orElseThrow());assertEquals("RIGHT",store.equipmentAutoTrigger(id));assertTrue(saves.get()>=3);
        var disk=YamlConfiguration.loadConfiguration(dir.resolve("player-data-v2.yml").toFile());assertEquals(List.of("outside"),disk.getStringList("players."+id+".learned"));
        store.endRun(id);assertTrue(KrRogueGuard.blocked(player));isolated=false;assertSame(outside,store.get(id));
        isolated=true;var restored=new YamlConfiguration();restored.loadFromString(state.saveToString());store.beginRun(id,instance,restored,()->{});
        assertTrue(store.get(id).learnedSkills().contains("local_upgrade"));assertEquals(123456789L,store.runCooldown(id,"EQUIPMENT:staff"));assertEquals("RIGHT",store.equipmentAutoTrigger(id));
        store.endRun(id);store.beginRun(id,UUID.randomUUID(),new YamlConfiguration(),()->{});assertTrue(store.get(id).learnedSkills().isEmpty());assertEquals(0,store.runCooldown(id,"EQUIPMENT:staff"));
    }
    @Test void skillPointsAndJobLevelsStayInsideTheirProfile() throws Exception {
        var outside=store.get(id); outside.skillPoints(7); outside.jobSkillLevels().put("outside:key",3); store.save(id); store.save();
        isolated=true; var state=new YamlConfiguration(); UUID instance=UUID.randomUUID(); store.beginRun(id,instance,state,()->{});
        store.get(id).skillPoints(20); store.get(id).jobSkillLevels().put("inside:key",8); store.save(id); store.save();
        var disk=YamlConfiguration.loadConfiguration(dir.resolve("player-data-v2.yml").toFile());
        assertEquals(7,disk.getInt("players."+id+".job.skill-points"));
        store.endRun(id); isolated=false; assertEquals(7,store.get(id).skillPoints()); assertFalse(store.get(id).jobSkillLevels().containsKey("inside:key"));
        isolated=true; var restored=new YamlConfiguration(); restored.loadFromString(state.saveToString()); store.beginRun(id,instance,restored,()->{});
        assertEquals(20,store.get(id).skillPoints()); assertEquals(8,store.get(id).jobSkillLevels().get("inside:key"));
    }
    @Test void newStorageDoesNotReadOrOverwriteLegacyPlayersFile() throws Exception {
        var legacy=new YamlConfiguration(); legacy.set("players."+id+".job.skill-points",99); legacy.save(dir.resolve("players.yml").toFile());
        var fresh=new PlayerDataStore(plugin); assertEquals(0,fresh.get(id).skillPoints());
        fresh.get(id).skillPoints(3); fresh.save(id); fresh.save();
        assertEquals(99,YamlConfiguration.loadConfiguration(dir.resolve("players.yml").toFile()).getInt("players."+id+".job.skill-points"));
        var disk=YamlConfiguration.loadConfiguration(dir.resolve("player-data-v2.yml").toFile()); assertEquals(3,disk.getInt("players."+id+".job.skill-points")); assertEquals(2,disk.getInt("schema-version"));
    }
    @Test void repeatLoadPreservesCurrentProfileAndRejectsDifferentActiveInstance(){
        var state=new YamlConfiguration();UUID instance=UUID.randomUUID();store.beginRun(id,instance,state,()->{});store.get(id).learnedSkills().add("local");
        store.beginRun(id,instance,new YamlConfiguration(),()->{});assertTrue(store.get(id).learnedSkills().contains("local"));
        assertThrows(IllegalStateException.class,()->store.beginRun(id,UUID.randomUUID(),state,()->{}));
    }
    @Test void weaponLoreGrantsSkillsInRunWithoutLegacyMainHandMarker(){
        var inv=mock(PlayerInventory.class);when(player.getInventory()).thenReturn(inv);when(inv.getArmorContents()).thenReturn(new ItemStack[4]);
        var weapon=mock(ItemStack.class);when(weapon.getType()).thenReturn(mock(Material.class));when(weapon.hasItemMeta()).thenReturn(true);when(inv.getItemInMainHand()).thenReturn(weapon);
        var meta=mock(ItemMeta.class);when(weapon.getItemMeta()).thenReturn(meta);when(meta.hasLore()).thenReturn(true);when(meta.getLore()).thenReturn(List.of("获得技能：staff_basic"));
        assertTrue(EquipmentSkillScanner.scan(plugin,player).isEmpty());
        store.beginRun(id,UUID.randomUUID(),new YamlConfiguration(),()->{});assertEquals(Set.of("staff_basic"),EquipmentSkillScanner.scan(plugin,player));
        store.endRun(id);assertTrue(EquipmentSkillScanner.scan(plugin,player).isEmpty());
    }
    @Test void codecRoundTripPreservesPassiveBindingsAndScrollProgress(){
        var data=new PlayerSkillData();data.learnedSkills().add("local");data.mainPassive("local");data.associatePassive(0,"ally");data.soulPassive(2,"soul");data.bind(SkillSource.EQUIPMENT,SkillTrigger.F,"staff");data.setScrollTaskProgress("task",7);data.deathSpectatorEnabled(false);
        var yaml=new YamlConfiguration();PlayerSkillCodec.write(yaml,data);var restored=PlayerSkillCodec.read(yaml);
        assertEquals("local",restored.mainPassive());assertEquals("ally",restored.associatePassive(0));assertEquals("soul",restored.soulPassive(2));assertEquals(Optional.of("staff"),restored.binding(SkillSource.EQUIPMENT,SkillTrigger.F));assertEquals(data.scrollProgress(),restored.scrollProgress());assertFalse(restored.deathSpectatorEnabled());
    }
    private void connectBridge() throws Exception {
        var services=mock(org.bukkit.plugin.ServicesManager.class);
        var plugins=mock(org.bukkit.plugin.PluginManager.class);
        when(plugin.getServer().getServicesManager()).thenReturn(services);
        when(plugin.getServer().getPluginManager()).thenReturn(plugins);
        when(plugins.isPluginEnabled("KrRogue")).thenReturn(true);
        var field=KrSkillPlugin.class.getDeclaredField("dataStore");field.setAccessible(true);field.set(plugin,store);
        doCallRealMethod().when(plugin).reconnectKrRogueHook();plugin.reconnectKrRogueHook();
    }
    private cn.kr.rogue.api.ProfessionHook professionBridge() {
        var capture=org.mockito.ArgumentCaptor.forClass(cn.kr.rogue.api.ProfessionHook.class);
        verify(plugin.getServer().getServicesManager()).register(eq(cn.kr.rogue.api.ProfessionHook.class),capture.capture(),eq(plugin),any());
        return capture.getValue();
    }
    @Test void professionExportOnlyCopiesJobSelectionAndBindings() throws Exception {
        var jobs=mock(cn.kr.skill.job.JobService.class);when(plugin.jobs()).thenReturn(jobs);
        var job=mock(cn.kr.skill.job.JobDefinition.class);when(job.id()).thenReturn("warrior");when(job.name()).thenReturn("Warrior");when(job.description()).thenReturn(List.of("description"));
        when(jobs.ids()).thenReturn(List.of("warrior"));when(jobs.get("warrior")).thenReturn(Optional.of(job));when(jobs.current(player)).thenReturn(job);when(jobs.set(player,"warrior")).thenReturn(true);
        var outside=store.get(id);outside.jobId("warrior");outside.jobActive("slash");outside.clearJobBindings();
        outside.skillPoints(99);outside.jobSkillLevels().put("outside:slash",10);outside.learnedSkills().add("outside");outside.mainPassive("outside");outside.bind(SkillSource.LEARNED,SkillTrigger.Q,"outside");outside.setScrollTaskProgress("outside",5);
        connectBridge();var bridge=professionBridge();
        assertEquals("warrior",bridge.professions().getFirst().id());assertEquals("warrior",bridge.selected(player));assertTrue(bridge.select(player,"warrior"));
        var profile=new YamlConfiguration();profile.set("stale","value");bridge.exportSelected(player,profile);var exported=PlayerSkillCodec.read(profile);
        assertEquals("warrior",exported.jobId());assertEquals("slash",exported.jobActive());assertTrue(exported.jobBindingsInitialized());assertTrue(exported.jobBindings().isEmpty());
        assertEquals(0,exported.skillPoints());assertTrue(exported.jobSkillLevels().isEmpty());assertTrue(exported.learnedSkills().isEmpty());assertTrue(exported.boundSkillIds().isEmpty());assertTrue(exported.equippedPassiveSkillIds().isEmpty());assertTrue(exported.scrollProgress().isEmpty());assertFalse(exported.deathSpectatorEnabled());assertFalse(profile.contains("stale"));
        outside.jobBind(SkillTrigger.R,"slash");bridge.exportSelected(player,profile);assertEquals("slash",PlayerSkillCodec.read(profile).jobBinding(SkillTrigger.R).orElseThrow());
        isolated=true;assertThrows(IllegalStateException.class,()->bridge.exportSelected(player,profile));
    }
    @Test void reconnectKeepsOneProviderForEachHook() {
        var services=new org.bukkit.plugin.SimpleServicesManager();
        var plugins=mock(org.bukkit.plugin.PluginManager.class);
        when(plugin.getServer().getServicesManager()).thenReturn(services);when(plugin.getServer().getPluginManager()).thenReturn(plugins);
        when(plugins.isPluginEnabled("KrRogue")).thenReturn(true);
        doCallRealMethod().when(plugin).reconnectKrRogueHook();
        var server=plugin.getServer();
        try(var bukkit=mockStatic(Bukkit.class)) {
        bukkit.when(Bukkit::getServer).thenReturn(server);
        plugin.reconnectKrRogueHook();plugin.reconnectKrRogueHook();
        assertEquals(1,services.getRegistrations(cn.kr.rogue.api.RunSkillHook.class).size());
        assertEquals(1,services.getRegistrations(cn.kr.rogue.api.ProfessionHook.class).size());
        assertEquals(1,services.getRegistrations(cn.kr.rogue.api.QueDPIsolationHook.class).size());
        }
    }
    @Test void persistentMarkerBlocksUntilRunProfileLoaded() {
        when(player.getPersistentDataContainer().has(new NamespacedKey("krrogue","isolated"),org.bukkit.persistence.PersistentDataType.BYTE)).thenReturn(true);
        assertTrue(KrRogueGuard.blocked(player));
        store.beginRun(id,UUID.randomUUID(),new YamlConfiguration(),()->{});assertFalse(KrRogueGuard.blocked(player));
        store.endRun(id);assertTrue(KrRogueGuard.blocked(player));
    }
    @Test void missingKrRogueDoesNotRegisterServices() {
        var plugins=mock(org.bukkit.plugin.PluginManager.class);when(plugin.getServer().getPluginManager()).thenReturn(plugins);
        var services=mock(org.bukkit.plugin.ServicesManager.class);when(plugin.getServer().getServicesManager()).thenReturn(services);
        doCallRealMethod().when(plugin).reconnectKrRogueHook();plugin.reconnectKrRogueHook();verifyNoInteractions(services);
    }
    @Test void legacyIsolationMarkerNoLongerBlocksSkillProfile() {
        when(player.hasMetadata("nightcity-isolated")).thenReturn(true);
        assertFalse(KrRogueGuard.isolated(player));assertFalse(KrRogueGuard.blocked(player));
    }
    @Test void actualBridgeRehydratesMissingProfileAndRetainsItOnNextOpen() throws Exception {
        var services=mock(org.bukkit.plugin.ServicesManager.class);var plugins=mock(org.bukkit.plugin.PluginManager.class);
        when(plugin.getServer().getServicesManager()).thenReturn(services);when(plugin.getServer().getPluginManager()).thenReturn(plugins);when(plugins.isPluginEnabled("KrRogue")).thenReturn(true);
        var gui=mock(cn.kr.skill.gui.SkillGuiService.class);var caster=mock(cn.kr.skill.service.SkillCastService.class);
        for(var pair:Map.of("dataStore",(Object)store,"guiService",gui,"castService",caster).entrySet()){
            var field=KrSkillPlugin.class.getDeclaredField(pair.getKey());field.setAccessible(true);field.set(plugin,pair.getValue());
        }
        doCallRealMethod().when(plugin).reconnectKrRogueHook();plugin.reconnectKrRogueHook();
        var capture=org.mockito.ArgumentCaptor.forClass(cn.kr.rogue.api.RunSkillHook.class);
        verify(services).register(eq(cn.kr.rogue.api.RunSkillHook.class),capture.capture(),eq(plugin),any());var bridge=capture.getValue();
        var state=new YamlConfiguration();state.set("data.learned",List.of("inside"));UUID instance=UUID.randomUUID();
        assertFalse(store.hasRun(id));bridge.openMenu(id,instance,state,()->{});assertTrue(store.get(id).learnedSkills().contains("inside"));
        store.get(id).learnedSkills().add("new_local");bridge.openMenu(id,instance,state,()->{});assertTrue(store.get(id).learnedSkills().contains("new_local"));verify(gui,times(2)).openMain(player);
        assertThrows(IllegalStateException.class,()->bridge.openMenu(id,UUID.randomUUID(),state,()->{}));
    }

}
