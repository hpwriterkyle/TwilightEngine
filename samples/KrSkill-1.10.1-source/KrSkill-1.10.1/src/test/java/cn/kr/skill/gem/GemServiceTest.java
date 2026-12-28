package cn.kr.skill.gem;
import cn.kr.skill.*;
import cn.kr.skill.data.*;
import cn.kr.skill.job.*;
import cn.kr.skill.model.*;
import cn.kr.skill.service.SkillCastService;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GemServiceTest {
    @TempDir Path dir;
    KrSkillPlugin plugin; Player p; PlayerSkillData data; PlayerDataStore store; JobService jobs; PlayerInventory bag; GemService service;
    @BeforeEach void setup() {
        plugin=mock(KrSkillPlugin.class);when(plugin.getName()).thenReturn("KrSkill");when(plugin.getDataFolder()).thenReturn(dir.toFile());when(plugin.getConfig()).thenReturn(new YamlConfiguration());
        jobs=mock(JobService.class);when(plugin.jobs()).thenReturn(jobs);when(jobs.rageEnabled(anyString())).thenReturn(true);when(jobs.rageAvailable(any())).thenReturn(true);when(jobs.isRageKey(any(),any())).thenAnswer(a -> a.getArgument(1) == (jobs.multiMode() ? jobs.rageTrigger() : SkillTrigger.T));when(jobs.ids()).thenReturn(List.of());var progression=mock(JobProgression.class);when(jobs.progression()).thenReturn(progression);when(progression.maximum()).thenReturn(10);
        var current=mock(JobDefinition.class);when(current.id()).thenReturn("mage");when(current.active()).thenReturn(List.of());when(jobs.current(any())).thenReturn(current);
        store=mock(PlayerDataStore.class);when(plugin.data()).thenReturn(store);data=new PlayerSkillData();data.jobId("mage");when(store.get(any())).thenReturn(data);
        when(plugin.caster()).thenReturn(mock(SkillCastService.class));p=mock(Player.class);when(p.getUniqueId()).thenReturn(UUID.randomUUID());when(p.hasPermission("krskill.use")).thenReturn(true);when(p.getGameMode()).thenReturn(GameMode.SURVIVAL);when(p.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
        bag=mock(PlayerInventory.class);when(p.getInventory()).thenReturn(bag);when(bag.firstEmpty()).thenReturn(0);service=spy(new GemService(plugin));
    }
    ItemStack item(String instance,String job,int level) {
        var stack=mock(ItemStack.class);var meta=mock(ItemMeta.class);var pdc=mock(PersistentDataContainer.class);Map<NamespacedKey,Object> values=new HashMap<>();values.put(new NamespacedKey("krskill","gem-instance"),instance);values.put(new NamespacedKey("krskill","gem-job"),job);values.put(new NamespacedKey("krskill","gem-level"),level);
        when(stack.getType()).thenReturn(Material.PAPER);when(stack.hasItemMeta()).thenReturn(true);when(stack.getItemMeta()).thenReturn(meta);when(stack.getAmount()).thenReturn(1);when(meta.getPersistentDataContainer()).thenReturn(pdc);when(meta.getLore()).thenReturn(List.of("random roll: 42"));when(meta.hasLore()).thenReturn(true);
        when(pdc.getOrDefault(any(),any(),any())).thenAnswer(a->values.getOrDefault(a.getArgument(0),a.getArgument(2)));doAnswer(a->{values.put(a.getArgument(0),a.getArgument(2));return null;}).when(pdc).set(any(),any(),any());when(stack.clone()).thenReturn(stack);return stack;
    }
    String operation(String action,String row,int slot,int socket) {return service.operate(p,action,row,slot,socket,8,"missing","R");}
    @Test @SuppressWarnings("unchecked") void plainStacksAreVisibleButCannotBeSocketed() {
        var logs=mock(ItemStack.class);
        when(logs.getType()).thenReturn(Material.OAK_LOG); when(logs.getAmount()).thenReturn(32);
        when(bag.getItem(1)).thenReturn(logs);
        var items=(List<Map<String,Object>>) service.state(p).get("inventory");
        assertEquals("oak_log",items.get(1).get("material")); assertEquals(32,items.get(1).get("count"));
        assertEquals(false,items.get(1).get("empty")); assertEquals(false,items.get(1).get("skillGem"));
        assertEquals(true,items.get(2).get("empty")); assertNull(service.definition(logs));
        verify(bag,never()).setItem(anyInt(),any());
    }
    @Test void unknownAndForgedActionsCannotConsumeMaterials() {
        assertEquals("未知宝石操作",operation("gem-forged","",0,0));assertEquals("宝石等级不符合要求",operation("gem-redeem","",0,0));verify(bag,never()).setItem(anyInt(),any());verify(store,never()).save(any());
    }
    @Test void defaultCoreAndFullBagCannotBeRemoved() {
        data.defaultGemItems().put("d:default",item("d:default","mage",4));assertTrue(operation("gem-remove","d:default",-1,-1).contains("配置 sx-item"));
        var core=item("instance","mage",4);data.gemItems().put("instance",core);when(bag.firstEmpty()).thenReturn(-1);assertEquals("背包已满",operation("gem-remove","instance",-1,-1));assertSame(core,data.gemItems().get("instance"));verify(bag,never()).addItem(any(ItemStack.class));
    }
    @Test void removalTransfersOriginalItemAndClearsEveryBinding() {
        try(var bukkit=mockStatic(Bukkit.class)){var pm=mock(org.bukkit.plugin.PluginManager.class);bukkit.when(Bukkit::getPluginManager).thenReturn(pm);var core=item("instance","mage",4);data.gemItems().put("instance",core);data.gemBindings().put("mage:R","instance");data.gemBindings().put("mage:T","instance");assertEquals("技能已取回背包",operation("gem-remove","instance",-1,-1));assertTrue(data.gemItems().isEmpty());assertTrue(data.gemBindings().isEmpty());verify(bag).addItem(core);verify(store).save(p.getUniqueId());}
    }
    void tag(ItemStack item,String key,String value) { item.getItemMeta().getPersistentDataContainer().set(new NamespacedKey("krskill","gem-"+key),PersistentDataType.STRING,value); }
    void tag(ItemStack item,String key,int value) { item.getItemMeta().getPersistentDataContainer().set(new NamespacedKey("krskill","gem-"+key),PersistentDataType.INTEGER,value); }
    String text(ItemStack item,String key) { return item.getItemMeta().getPersistentDataContainer().getOrDefault(new NamespacedKey("krskill","gem-"+key),PersistentDataType.STRING,""); }
    void defaultConfig(String id, boolean ultimate) throws Exception {
        var ability=mock(JobDefinition.Ability.class);when(ability.id()).thenReturn(id);when(ability.level()).thenReturn(1);when(ability.material()).thenReturn(Material.PAPER);when(ability.lore()).thenReturn(List.of());
        var job=mock(JobDefinition.class);when(job.id()).thenReturn("mage");when(job.active()).thenReturn(ultimate?List.of():List.of(ability));when(job.ultimate()).thenReturn(ultimate?ability:null);
        when(jobs.ids()).thenReturn(List.of("mage"));when(jobs.get("mage")).thenReturn(Optional.of(job));when(jobs.current(p)).thenReturn(job);when(jobs.rageTrigger()).thenReturn(SkillTrigger.V);when(jobs.multiMode()).thenReturn(true);
        var folder=java.nio.file.Files.createDirectories(dir.resolve("job/mage"));java.nio.file.Files.writeString(folder.resolve(ultimate?"ultimate.yml":"active.yml"),"skills:\n  "+id+":\n    sx-item: NativeTemplate\n");service.reload();
    }
    @Test void extractionGeneratesOneSxItemPreservesSocketsAndNeverRegeneratesDefault() throws Exception {
        defaultConfig("native",false);String row=GemService.defaultRow("mage","native",false);
        var source=item(row,"mage",8);tag(source,"skill","native");tag(source,"slots",5);tag(source,"support-0","saved-support-a");tag(source,"support-4","saved-support-e");data.defaultGemItems().put(row,source);data.jobBind(SkillTrigger.R,"native");data.jobBind(SkillTrigger.T,"native");
        var generated=item("generated","mage",1);doReturn(generated).when(service).generate(any(),eq(p));
        try(var bukkit=mockStatic(Bukkit.class)){var pm=mock(org.bukkit.plugin.PluginManager.class);bukkit.when(Bukkit::getPluginManager).thenReturn(pm);
            assertEquals("技能已取回背包",operation("gem-unequip","forged-row",-1,-1));
            verify(service,times(1)).generate(any(),eq(p));verify(bag,times(1)).addItem(generated);
            assertEquals(8,service.level(generated));assertEquals(5,service.slots(generated));assertEquals("saved-support-a",text(generated,"support-0"));assertEquals("saved-support-e",text(generated,"support-4"));assertEquals("active",text(generated,"default-kind"));
            assertTrue(data.defaultGemItems().isEmpty());assertTrue(data.extractedDefaults().contains(row));assertTrue(data.jobBindings().isEmpty());
            service.ensureDefaults(p);assertTrue(data.defaultGemItems().isEmpty());assertTrue(operation("gem-remove",row,-1,-1).contains("不存在"));verify(service,times(1)).generate(any(),eq(p));
            var yaml=new YamlConfiguration();PlayerSkillCodec.write(yaml,data);assertTrue(PlayerSkillCodec.read(yaml).extractedDefaults().contains(row));
            when(bag.getItem(0)).thenReturn(generated);String instance=text(generated,"instance");assertEquals("技能已装入",operation("gem-equip","",0,-1));assertSame(generated,data.gemItems().get(instance));
            assertEquals("技能已取回背包",operation("gem-unequip","",-1,-1));verify(service,times(1)).generate(any(),eq(p));assertEquals(8,service.level(generated));
        }
    }
    @Test void extractionFailureOrFullBagPreservesDefaultAndBinding() throws Exception {
        defaultConfig("native",false);String row=GemService.defaultRow("mage","native",false);var source=item(row,"mage",4);tag(source,"skill","native");data.defaultGemItems().put(row,source);data.jobBind(SkillTrigger.R,"native");
        when(bag.firstEmpty()).thenReturn(-1);assertEquals("背包已满",operation("gem-remove",row,-1,-1));verify(service,never()).generate(any(),any());
        when(bag.firstEmpty()).thenReturn(0);when(plugin.getLogger()).thenReturn(java.util.logging.Logger.getAnonymousLogger());doThrow(new ReflectiveOperationException("missing")).when(service).generate(any(),eq(p));
        assertTrue(operation("gem-remove",row,-1,-1).contains("技能未取下"));assertFalse(data.extractedDefaults().contains(row));assertSame(source,data.defaultGemItems().get(row));assertEquals("native",data.jobBinding(SkillTrigger.R).orElseThrow());verify(bag,never()).addItem(any(ItemStack.class));
    }
    @Test void extractedRageItemRetainsRageIdentityAndRejectsActiveKey() throws Exception {
        defaultConfig("rage",true);String row=GemService.defaultRow("mage","rage",true);var source=item(row,"mage",6);tag(source,"skill","rage");data.defaultGemItems().put(row,source);data.jobBind(SkillTrigger.V,"rage");var output=item("generated","mage",1);doReturn(output).when(service).generate(any(),eq(p));
        try(var bukkit=mockStatic(Bukkit.class)){var pm=mock(org.bukkit.plugin.PluginManager.class);bukkit.when(Bukkit::getPluginManager).thenReturn(pm);
            assertEquals("技能已取回背包",operation("gem-remove",row,-1,-1));assertTrue(service.ultimate(output));assertNotNull(service.definition(output));when(bag.getItem(0)).thenReturn(output);
            assertTrue(operation("gem-equip","",0,-1).contains("怒气"));verify(bag,never()).setItem(anyInt(),any());assertEquals("技能已装入",service.operate(p,"gem-equip","",0,-1,0,"","V"));assertSame(output,service.bound(p,SkillTrigger.V));
        }
    }
    @Test void foreignProfessionAndLockedSocketAreRejected() {
        var core=item("foreign","warrior",3);data.gemItems().put("foreign",core);assertTrue(operation("gem-remove","foreign",-1,-1).contains("职业不匹配"));
        data.gemItems().put("valid",item("valid","mage",3));assertEquals("辅助槽无效",operation("gem-support-remove","valid",-1,2));assertEquals("辅助槽无效",operation("gem-support-remove","valid",-1,-1));verify(store,never()).save(any());
    }
    @Test void onlyLoreMarkerAcceptsSupportWithoutRegistry() {
        var support=item("","",1);when(support.getItemMeta().getLore()).thenReturn(List.of("§a辅助宝石", "物理伤害: 20"));assertTrue(GemService.support(support));when(support.getItemMeta().getLore()).thenReturn(List.of("普通物品"));assertFalse(GemService.support(support));when(support.getItemMeta().hasDisplayName()).thenReturn(true);when(support.getItemMeta().getDisplayName()).thenReturn("辅助宝石");assertFalse(GemService.support(support));
    }
    @Test void upgradeJumpsToMaterialLevelAndExpansionNeverConsumesInferiorMaterials() {
        plugin.getConfig().set("gems.materials.8","Gem8");plugin.getConfig().set("gems.expansions.3","Socket3");plugin.getConfig().set("gems.expansions.5","Socket5");service.reload();
        var core=item("instance","mage",3);var high=item("","",1);var expansion=item("","",1);data.gemItems().put("instance",core);when(bag.getItem(0)).thenReturn(high);when(bag.getItem(1)).thenReturn(expansion);doReturn("Gem8").when(service).mmId(high);doReturn("Socket5").when(service).mmId(expansion);
        try(var bukkit=mockStatic(Bukkit.class)){var pm=mock(org.bukkit.plugin.PluginManager.class);bukkit.when(Bukkit::getPluginManager).thenReturn(pm);
            assertEquals("技能已升至 8 级",operation("gem-modify","instance",0,-1));assertEquals(8,service.level(core));assertEquals(List.of("random roll: 42"),core.getItemMeta().getLore());verify(bag).setItem(0,null);
            clearInvocations(bag);assertTrue(operation("gem-modify","instance",0,-1).contains("高于"));verify(bag,never()).setItem(anyInt(),any());
            assertEquals("辅助槽已扩容至 5",operation("gem-modify","instance",1,-1));assertEquals(5,service.slots(core));clearInvocations(bag);doReturn("Socket3").when(service).mmId(expansion);assertEquals("材料无效或辅助槽数未增加",operation("gem-modify","instance",1,-1));verify(bag,never()).setItem(anyInt(),any());
        }
    }
    @Test void redemptionFailureDoesNotSpendAndSuccessfulGenerationUsesChosenLevel() throws Exception {
        var folder=java.nio.file.Files.createDirectories(dir.resolve("job/mage"));java.nio.file.Files.writeString(folder.resolve("gems.yml"),"skills:\n  fire:\n    gem-level: 3\n    sx-item: fire_item\n");
        when(jobs.ids()).thenReturn(List.of("mage"));when(jobs.ability(eq("fire"),any())).thenReturn(mock(JobDefinition.Ability.class));plugin.getConfig().set("gems.materials.8","Gem8");service.reload();
        var material=item("","",1);when(bag.getItem(0)).thenReturn(material);doReturn("Gem8").when(service).mmId(material);
        doThrow(new ReflectiveOperationException("missing template")).when(service).generate(any(),eq(p));when(plugin.getLogger()).thenReturn(java.util.logging.Logger.getAnonymousLogger());assertTrue(service.operate(p,"gem-redeem","",-1,-1,8,"fire","R").contains("未消耗"));verify(bag,never()).setItem(anyInt(),any());
        var output=item("generated","mage",1);doReturn(output).when(service).generate(any(),eq(p));try(var bukkit=mockStatic(Bukkit.class)){var pm=mock(org.bukkit.plugin.PluginManager.class);bukkit.when(Bukkit::getPluginManager).thenReturn(pm);assertEquals("兑换成功",service.operate(p,"gem-redeem","",-1,-1,8,"fire","R"));assertEquals(8,service.level(output));verify(bag).setItem(0,null);verify(bag).addItem(output);}
    }
    @Test void rageCatalogIsSeparateAndSameIdResolvesToItsOwnDefinition() throws Exception {
        var folder=java.nio.file.Files.createDirectories(dir.resolve("job/mage"));
        java.nio.file.Files.writeString(folder.resolve("gems.yml"),"skills:\n  burst:\n    gem-level: 1\n    sx-item: ActiveTemplate\n");
        java.nio.file.Files.writeString(folder.resolve("rage-gems.yml"),"skills:\n  burst:\n    gem-level: 3\n    sx-item: RageTemplate\n");
        var ability=mock(JobDefinition.Ability.class);when(ability.material()).thenReturn(Material.PAPER);when(ability.lore()).thenReturn(List.of());when(ability.rageCost()).thenReturn(75D);
        when(jobs.ids()).thenReturn(List.of("mage"));when(jobs.ability(eq("burst"),any())).thenReturn(ability);
        plugin.getConfig().set("gems.materials.8","Gem8");service.reload();
        var material=item("","",1);when(bag.getItem(0)).thenReturn(material);doReturn("Gem8").when(service).mmId(material);
        var active=item("active","mage",1);var rage=item("rage","mage",1);tag(active,"skill","burst");tag(rage,"skill","burst");
        doAnswer(a->a.<GemService.Definition>getArgument(0).template().equals("RageTemplate")?rage:active).when(service).generate(any(),eq(p));
        try(var bukkit=mockStatic(Bukkit.class)) {
            var pm=mock(org.bukkit.plugin.PluginManager.class);bukkit.when(Bukkit::getPluginManager).thenReturn(pm);
            var state=service.state(p);
            var normal=(List<Map<String,Object>>)state.get("catalog");var ultimates=(List<Map<String,Object>>)state.get("rageCatalog");
            assertEquals(1,normal.size());assertEquals(1,ultimates.size());assertEquals(1,normal.getFirst().get("minimum"));assertEquals(3,ultimates.getFirst().get("minimum"));assertEquals(true,ultimates.getFirst().get("ultimate"));assertEquals(75D,ultimates.getFirst().get("rage"));
            assertEquals("兑换成功",service.operate(p,"gem-redeem","",-1,-1,8,"burst","R"));assertFalse(service.ultimate(active));assertEquals("ActiveTemplate",service.definition(active).template());
            assertEquals("兑换成功",service.operate(p,"gem-rage-redeem","",-1,-1,8,"burst","R"));assertTrue(service.ultimate(rage));assertEquals("RageTemplate",service.definition(rage).template());assertEquals(8,service.level(rage));assertEquals(2,service.slots(rage));
            when(bag.getItem(1)).thenReturn(rage);when(jobs.multiMode()).thenReturn(true);when(jobs.rageTrigger()).thenReturn(SkillTrigger.V);
            assertTrue(service.operate(p,"gem-equip","",1,-1,0,"","R").contains("怒气"));
            assertEquals("技能已装入",service.operate(p,"gem-equip","",1,-1,0,"","V"));assertSame(rage,service.bound(p,SkillTrigger.V));
            service.reload();assertEquals("RageTemplate",service.definition(rage).template());
        }
    }
    @Test void rageRedemptionCannotUseOrdinaryCatalogOrInsufficientGems() throws Exception {
        var folder=java.nio.file.Files.createDirectories(dir.resolve("job/mage"));
        java.nio.file.Files.writeString(folder.resolve("rage-gems.yml"),"skills:\n  rage:\n    gem-level: 5\n    sx-item: RageTemplate\n");
        when(jobs.ids()).thenReturn(List.of("mage"));when(jobs.ability(eq("rage"),any())).thenReturn(mock(JobDefinition.Ability.class));service.reload();
        assertEquals("宝石等级不符合要求",service.operate(p,"gem-redeem","",-1,-1,8,"rage","R"));
        assertEquals("宝石等级不符合要求",service.operate(p,"gem-rage-redeem","",-1,-1,3,"rage","R"));
        assertEquals("缺少选定等级的技能宝石",service.operate(p,"gem-rage-redeem","",-1,-1,8,"rage","R"));
        verify(bag,never()).setItem(anyInt(),any());verify(service,never()).generate(any(),any());
    }
    @Test void tenSocketsIncludeDefaultsKeepPositionsAndSeparateSkillFromItemLore() throws Exception {
        defaultConfig("native",false);var job=jobs.current(p);var ability=job.active().getFirst();when(ability.name()).thenReturn("技能名称");when(ability.lore()).thenReturn(List.of("技能说明"));when(plugin.color(any())).thenAnswer(a->a.getArgument(0));
        String nativeRow=GemService.defaultRow("mage","native",false);var nativeItem=item(nativeRow,"mage",1);tag(nativeItem,"skill","native");data.defaultGemItems().put(nativeRow,nativeItem);
        var gem=item("gem","mage",4);tag(gem,"position",7);when(gem.getItemMeta().hasDisplayName()).thenReturn(true);when(gem.getItemMeta().getDisplayName()).thenReturn("随机物品名");doReturn(new GemService.Definition("mage","other",1,"template",ability)).when(service).definition(gem);data.gemItems().put("gem",gem);
        var state=service.state(p);var rows=(List<Map<String,Object>>)state.get("socketRows");assertEquals(10,rows.size());assertEquals(nativeRow,rows.get(0).get("row"));assertEquals("gem",rows.get(7).get("row"));assertEquals(true,rows.get(1).get("empty"));
        assertEquals("随机物品名",rows.get(7).get("name"));assertEquals(List.of("random roll: 42"),rows.get(7).get("lore"));var description=(Map<String,Object>)rows.get(7).get("description");assertEquals("技能名称",description.get("name"));assertTrue(((List<String>)description.get("lore")).contains("技能说明"));
        data.defaultGemItems().remove(nativeRow);data.extractedDefaults().add(nativeRow);var next=(List<Map<String,Object>>)service.state(p).get("socketRows");assertEquals("gem",next.get(7).get("row"));assertEquals(true,next.get(0).get("empty"));
        var yaml=new YamlConfiguration();PlayerSkillCodec.write(yaml,data);assertSame(gem,PlayerSkillCodec.read(yaml).gemItems().get("gem"));assertEquals(7,gem.getItemMeta().getPersistentDataContainer().getOrDefault(new NamespacedKey("krskill","gem-position"),PersistentDataType.INTEGER,-1));
    }
    @Test void socketEquipSupportsTenWithoutBindingAndRejectsOccupiedOrInvalidSlots() {
        var core=item("new","mage",4);var ability=mock(JobDefinition.Ability.class);doReturn(new GemService.Definition("mage","skill",1,"template",ability)).when(service).definition(core);when(bag.getItem(0)).thenReturn(core);
        for(int i=0;i<9;i++){var owned=item("owned"+i,"mage",1);tag(owned,"position",i);data.defaultGemItems().put("legacy"+i,owned);}
        assertEquals("技能槽无效或已被占用",operation("gem-socket-equip","",0,2));assertEquals("技能槽无效或已被占用",operation("gem-socket-equip","",0,10));verify(bag,never()).setItem(anyInt(),any());
        try(var bukkit=mockStatic(Bukkit.class)) {var pm=mock(org.bukkit.plugin.PluginManager.class);bukkit.when(Bukkit::getPluginManager).thenReturn(pm);
            assertEquals("技能已装入",operation("gem-socket-equip","",0,9));assertTrue(data.gemBindings().isEmpty());assertSame(core,data.gemItems().get("new"));verify(bag).setItem(0,null);
            assertEquals("十个技能槽已满",operation("gem-socket-equip","",0,9));
            assertEquals("技能已取回背包",operation("gem-remove","new",-1,-1));assertTrue(data.gemItems().isEmpty());verify(bag).addItem(core);
        }
    }
    @Test void castSnapshotKeepsOnlyItsOwnSupportsAndRejectsOtherPlayersOrProfiles() {
        var core=item("instance","mage",3);var support=item("","",1);var lore=new ArrayList<>(List.of("辅助宝石","physical: 12"));when(support.getItemMeta().getLore()).thenReturn(lore);data.gemItems().put("instance",core);doReturn(support).when(service).child(core,0);doReturn(null).when(service).child(core,1);
        var injection=service.injector(p,"instance",null);var metadata=mock(io.lumine.mythic.api.skills.SkillMetadata.class,RETURNS_DEEP_STUBS);injection.accept(metadata);var token=org.mockito.ArgumentCaptor.forClass(String.class);verify(metadata.getVariables()).putString(eq("kr_gem_cast"),token.capture());when(metadata.getVariables().has("kr_gem_cast")).thenReturn(true);when(metadata.getVariables().getString("kr_gem_cast")).thenReturn(token.getValue());lore.set(1,"physical: 999");data.gemItems().clear();assertEquals(List.of("辅助宝石","physical: 12"),service.supportLore(metadata,p));
        var other=mock(Player.class);when(other.getUniqueId()).thenReturn(UUID.randomUUID());assertTrue(service.supportLore(metadata,other).isEmpty());when(store.get(p.getUniqueId())).thenReturn(new PlayerSkillData());assertTrue(service.supportLore(metadata,p).isEmpty());
    }
    @Test void duplicateMaterialIdsFailClosed() {
        plugin.getConfig().set("gems.materials.1","same");plugin.getConfig().set("gems.materials.2","same");assertThrows(IllegalArgumentException.class,()->new GemService(plugin));
    }
    @Test void bindingsAndOwnedItemsSurviveCodecAndLegacyAssignmentsReplaceOnlyCurrentJob() {
        var core=item("instance","mage",4);data.gemItems().put("instance",core);data.gemBindings().put("mage:R","instance");data.gemBindings().put("warrior:R","other");var yaml=new YamlConfiguration();PlayerSkillCodec.write(yaml,data);var restored=PlayerSkillCodec.read(yaml);assertSame(core,restored.gemItems().get("instance"));assertEquals(data.gemBindings(),restored.gemBindings());restored.jobBind(SkillTrigger.R,"default");assertNull(restored.gemBindings().get("mage:R"));assertEquals("other",restored.gemBindings().get("warrior:R"));restored.gemBindings().put("mage:R","instance");restored.bind(SkillSource.LEARNED,SkillTrigger.R,"learned");assertNull(restored.gemBindings().get("mage:R"));
    }

    void uniqueConfig() {
        plugin.getConfig().set("gems.unique-inscriptions.x.mythic-item", "UniqueX");
        plugin.getConfig().set("gems.unique-inscriptions.x.targets", List.of(Map.of("job","mage","skill","blood","kind","active","mythic-skill","BloodB")));
        service.reload();
    }
    @Test void uniqueOnlyAffectsItsAllowedSkillAndRemovalRestoresOriginal() {
        uniqueConfig(); var core=item("blood-instance","mage",4);tag(core,"skill","blood"); data.gemItems().put("blood-instance",core);
        var rune=item("","",1);doReturn("UniqueX").when(service).mmId(rune);doReturn(rune).when(service).child(core,0);
        assertEquals("BloodB",service.mythicSkill(p,"blood-instance","BloodA"));
        tag(core,"skill","fire");assertEquals("BloodA",service.mythicSkill(p,"blood-instance","BloodA"));
        tag(core,"skill","blood");tag(core,"kind","rage");assertEquals("BloodA",service.mythicSkill(p,"blood-instance","BloodA"));
        tag(core,"kind","");data.jobId("other");assertEquals("BloodA",service.mythicSkill(p,"blood-instance","BloodA"));data.jobId("mage");
        doReturn(null).when(service).child(core,0);assertEquals("BloodA",service.mythicSkill(p,"blood-instance","BloodA"));
        assertEquals("BloodA",service.mythicSkill(p,"missing","BloodA"));
    }
    @Test void incompatibleUniqueInsertionCannotConsumeOrSave() {
        uniqueConfig();var core=item("core","mage",2);tag(core,"skill","fire");data.gemItems().put("core",core);
        var rune=item("","",1);when(bag.getItem(1)).thenReturn(rune);doReturn("UniqueX").when(service).mmId(rune);
        assertTrue(operation("gem-support-insert","core",1,0).contains("配置允许"));
        tag(core,"skill","blood");tag(core,"kind","rage");assertTrue(operation("gem-support-insert","core",1,0).contains("配置允许"));
        assertTrue(operation("gem-support-insert","core",1,4).contains("已解锁"));
        verify(bag,never()).setItem(anyInt(),any());verify(store,never()).save(any());
    }
    @Test void duplicateUniqueInsertionAndCorruptMultipleUniquesDoNotStack() {
        uniqueConfig();var core=item("core","mage",2);tag(core,"skill","blood");data.gemItems().put("core",core);
        var rune=item("","",1);when(bag.getItem(1)).thenReturn(rune);doReturn("UniqueX").when(service).mmId(rune);doReturn(rune).when(service).child(core,0);
        assertTrue(operation("gem-support-insert","core",1,1).contains("最多"));verify(bag,never()).setItem(anyInt(),any());
        doReturn(rune).when(service).child(core,1);assertEquals("BloodA",service.mythicSkill(p,"core","BloodA"));
    }
    @Test void uniqueInsertionAndRemovalTransferExactlyOneItem() {
        uniqueConfig();var core=item("core","mage",2);tag(core,"skill","blood");data.gemItems().put("core",core);
        var rune=item("","",1);when(rune.getAmount()).thenReturn(4);when(bag.getItem(1)).thenReturn(rune);doReturn("UniqueX").when(service).mmId(rune);
        Map<Integer,ItemStack> children=new HashMap<>();
        doAnswer(a->children.get(a.<Integer>getArgument(1))).when(service).child(eq(core),anyInt());
        doAnswer(a->{children.put(a.getArgument(1),a.getArgument(2));return null;}).when(service).child(eq(core),anyInt(),any());
        try(var bukkit=mockStatic(Bukkit.class)) {
            var pm=mock(org.bukkit.plugin.PluginManager.class);bukkit.when(Bukkit::getPluginManager).thenReturn(pm);
            assertEquals("独特刻印已镶嵌",operation("gem-support-insert","core",1,0));verify(rune).setAmount(1);verify(rune).setAmount(3);
            assertEquals("BloodB",service.mythicSkill(p,"core","BloodA"));
            assertTrue(operation("gem-support-remove","core",-1,0).contains("已取回"));verify(bag).addItem(rune);
            assertEquals("BloodA",service.mythicSkill(p,"core","BloodA"));verify(store,times(2)).save(p.getUniqueId());
        }
    }
    @Test void uniqueReloadChangesMappingAndDoesNotBecomeGenericSupportDamage() {
        uniqueConfig();var core=item("core","mage",2);tag(core,"skill","blood");data.gemItems().put("core",core);
        var rune=item("","",1);when(rune.getItemMeta().getLore()).thenReturn(List.of("辅助宝石","独特刻印"));doReturn("UniqueX").when(service).mmId(rune);doReturn(rune).when(service).child(core,0);
        assertNull(service.injector(p,"core",null));
        var view=service.view(rune);assertEquals(true,view.get("uniqueInscription"));assertTrue(view.get("lore").toString().contains("mage/blood"));
        plugin.getConfig().set("gems.unique-inscriptions.x.targets",List.of(Map.of("job","mage","skill","blood","kind","active","mythic-skill","BloodC")));service.reload();
        assertEquals("BloodC",service.mythicSkill(p,"core","BloodA"));
        plugin.getConfig().set("gems.unique-inscriptions",null);service.reload();assertEquals("BloodA",service.mythicSkill(p,"core","BloodA"));
    }
    @Test void defaultRageCarrierRecognizesRageAllowlistBeforeExtraction() throws Exception {
        defaultConfig("blood",true);String row=GemService.defaultRow("mage","blood",true);
        var core=item(row,"mage",4);tag(core,"skill","blood");data.defaultGemItems().put(row,core);
        plugin.getConfig().set("gems.unique-inscriptions.x.mythic-item","UniqueX");
        plugin.getConfig().set("gems.unique-inscriptions.x.targets",List.of(Map.of("job","mage","skill","blood","kind","rage","mythic-skill","RageB")));service.reload();
        var rune=item("","",1);doReturn("UniqueX").when(service).mmId(rune);doReturn(rune).when(service).child(core,0);
        assertEquals("RageB",service.mythicSkill(p,row,"RageA"));
    }

    @Test void disabledRageHidesPersistedDefaultAndGemRowsWithoutDeletingItems() throws Exception {
        defaultConfig("rage",true);String row=GemService.defaultRow("mage","rage",true);
        var old=item(row,"mage",1);tag(old,"skill","rage");data.defaultGemItems().put(row,old);
        var core=item("rage-gem","mage",4);tag(core,"skill","rage");tag(core,"kind","rage");data.gemItems().put("rage-gem",core);
        when(jobs.rageEnabled(anyString())).thenReturn(false);when(jobs.rageAvailable(any())).thenReturn(false);doReturn(false).when(jobs).isRageKey(any(),any());service.reload();
        var state=service.state(p);assertTrue(((List<?>)state.get("rows")).isEmpty());assertTrue(((List<?>)state.get("rageCatalog")).isEmpty());assertNull(service.definition(core));
        assertSame(old,data.defaultGemItems().get(row));assertSame(core,data.gemItems().get("rage-gem"));
        assertTrue(service.operate(p,"gem-rage-redeem","",-1,-1,8,"rage","V").contains("不符合"));verify(bag,never()).setItem(anyInt(),any());
    }
    @Test void ordinaryGemCanBindVWhenRageDisabled() {
        when(jobs.rageAvailable(p)).thenReturn(false);doReturn(false).when(jobs).isRageKey(eq(p),any());
        var core=item("ordinary","mage",4);var ability=mock(JobDefinition.Ability.class);
        doReturn(new GemService.Definition("mage","fire",1,"template",ability)).when(service).definition(core);data.gemItems().put("ordinary",core);
        try(var bukkit=mockStatic(Bukkit.class)) {
            var pm=mock(org.bukkit.plugin.PluginManager.class);bukkit.when(Bukkit::getPluginManager).thenReturn(pm);
            assertEquals("按键已更新",service.operate(p,"gem-bind","ordinary",-1,-1,0,"","V"));assertSame(core,service.bound(p,SkillTrigger.V));
        }
    }
}
