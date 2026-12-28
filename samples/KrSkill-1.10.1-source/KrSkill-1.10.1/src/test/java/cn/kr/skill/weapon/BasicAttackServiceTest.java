package cn.kr.skill.weapon;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.data.*;
import cn.kr.skill.model.SkillTrigger;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BasicAttackServiceTest {
    @TempDir Path dir;
    KrSkillPlugin plugin;Player player;PlayerDataStore store;PlayerSkillData data;ItemStack item;ItemMeta meta;BasicAttackService attacks;
    @BeforeEach void setup() throws Exception {
        plugin=mock(KrSkillPlugin.class);when(plugin.getDataFolder()).thenReturn(dir.toFile());when(plugin.getLogger()).thenReturn(java.util.logging.Logger.getAnonymousLogger());when(plugin.getConfig()).thenReturn(new YamlConfiguration());when(plugin.color(anyString())).thenAnswer(a->a.getArgument(0));
        store=mock(PlayerDataStore.class);when(plugin.data()).thenReturn(store);data=new PlayerSkillData();when(store.get(any())).thenAnswer(a->data);
        player=mock(Player.class);when(player.getUniqueId()).thenReturn(UUID.randomUUID());when(player.hasPermission("krskill.use")).thenReturn(true);when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);when(player.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
        var inventory=mock(PlayerInventory.class);when(player.getInventory()).thenReturn(inventory);item=mock(ItemStack.class);when(inventory.getItemInMainHand()).thenReturn(item);when(item.getType()).thenReturn(Material.IRON_SWORD);meta=mock(ItemMeta.class);when(item.getItemMeta()).thenReturn(meta);when(meta.hasLore()).thenReturn(true);when(meta.getLore()).thenReturn(List.of("长剑","攻击速度: 2.0"));
        Files.createDirectories(dir.resolve("BasicAttacks"));Files.copy(Path.of("src/main/resources/BasicAttacks/examples.yml"),dir.resolve("BasicAttacks/examples.yml"));
        Files.writeString(dir.resolve("BasicAttacks/extra.yml"),"""
            attacks:
              second_slash:
                type: longsword
                display: 第二种斩击
                mythic-skill: SecondSlash
                lore: [测试介绍]
              wrong_type:
                type: missing_type
                mythic-skill: Invalid
            """);
        Files.createDirectories(dir.resolve("Weapon"));Files.writeString(dir.resolve("Weapon/default.yml"),"""
            weapons:
              maximum_priority:
                weight: 2147483647
                mythic-skill: OldWeapon
                conditions:
                  materials: [IRON_SWORD, BOW, BLAZE_ROD]
            """);
        attacks=new BasicAttackService(plugin);when(plugin.basicAttacks()).thenReturn(attacks);
    }
    @Test void onlyCommandGrantedSkillsAreListedAndDuplicateGrantsDoNotAutoEquip() {
        assertTrue(((List<?>)attacks.state(player).get("attacks")).isEmpty());assertTrue(attacks.match(player).isEmpty());
        assertTrue(attacks.grant(player,"longsword_slash").contains("已获得"));assertTrue(data.basicAttackBindings().isEmpty());assertEquals(1,((List<?>)attacks.state(player).get("attacks")).size());
        assertEquals("玩家已拥有该普攻",attacks.grant(player,"longsword_slash"));verify(store,times(1)).save(player.getUniqueId());assertFalse(attacks.ids().contains("wrong_type"));
    }
    @Test void sameTypeReplacesOneSlotAndOtherTypesStayEquipped() {
        for(String id:List.of("longsword_slash","second_slash","staff_arcane","bow_piercing"))attacks.grant(player,id);
        attacks.equip(player,"longsword_slash");attacks.equip(player,"staff_arcane");attacks.equip(player,"bow_piercing");attacks.equip(player,"second_slash");
        assertEquals(Map.of("longsword","second_slash","staff","staff_arcane","bow","bow_piercing"),data.basicAttackBindings());
        assertEquals("SecondSlash",attacks.match(player).orElseThrow().mythicSkill());when(meta.getLore()).thenReturn(List.of("法杖"));when(item.getType()).thenReturn(Material.BLAZE_ROD);assertEquals("BasicAttack_StaffArcane",attacks.match(player).orElseThrow().mythicSkill());
        when(meta.getLore()).thenReturn(List.of());when(item.getType()).thenReturn(Material.BOW);var bow=attacks.match(player).orElseThrow();assertEquals("BasicAttack_BowPiercing",bow.mythicSkill());assertTrue(bow.bowCharge().enabled());assertEquals(8,bow.bowCharge().requiredTicks(1));
    }
    @Test void equippedReplacementWinsEvenAgainstMaximumWeaponWeightAndUnequipFallsBack() {
        var weapons=new WeaponService(plugin);assertEquals("OldWeapon",weapons.match(player).orElseThrow().mythicSkill());
        attacks.grant(player,"longsword_slash");assertEquals("OldWeapon",weapons.match(player).orElseThrow().mythicSkill());attacks.equip(player,"longsword_slash");
        assertEquals("BasicAttack_LongswordSlash",weapons.match(player).orElseThrow().mythicSkill());assertEquals(417,weapons.match(player).orElseThrow().intervalMillis(item));
        attacks.unequip(player,"longsword");assertEquals("OldWeapon",weapons.match(player).orElseThrow().mythicSkill());
    }
    @Test void mostSpecificTypeWinsBeforeLookingAtEquippedSlots() {
        attacks.grant(player,"longsword_slash");attacks.equip(player,"longsword_slash");when(meta.getLore()).thenReturn(List.of("大剑","长剑"));
        assertEquals("greatsword",attacks.type(player).orElseThrow().id());assertTrue(attacks.match(player).isEmpty());
        attacks.grant(player,"greatsword_cleave");attacks.equip(player,"greatsword_cleave");assertEquals("BasicAttack_GreatswordCleave",attacks.match(player).orElseThrow().mythicSkill());
    }
    @Test void forgedUnownedOrWrongTypeSlotsCannotAffectCombatAndRevocationClearsBinding() {
        assertTrue(attacks.equip(player,"second_slash").contains("未拥有"));data.basicAttackBindings().put("longsword","second_slash");assertTrue(attacks.match(player).isEmpty());
        attacks.grant(player,"staff_arcane");data.basicAttackBindings().put("longsword","staff_arcane");assertTrue(attacks.match(player).isEmpty());
        attacks.grant(player,"second_slash");attacks.equip(player,"second_slash");attacks.revoke(player,"second_slash");assertFalse(data.basicAttacks().contains("second_slash"));assertFalse(data.basicAttackBindings().containsKey("longsword"));assertTrue(attacks.match(player).isEmpty());
    }
    @Test void noPermissionOrSpectatorCannotEquip() {
        attacks.grant(player,"second_slash");when(player.hasPermission("krskill.use")).thenReturn(false);assertEquals("当前无法修改普攻",attacks.equip(player,"second_slash"));assertTrue(data.basicAttackBindings().isEmpty());
        when(player.hasPermission("krskill.use")).thenReturn(true);when(player.getGameMode()).thenReturn(GameMode.SPECTATOR);assertEquals("当前无法修改普攻",attacks.equip(player,"second_slash"));
    }
    @Test void swappingEquippedAttacksDoesNotResetWeaponCooldownAndBowReleaseUsesReplacement() {
        attacks.grant(player,"longsword_slash");attacks.grant(player,"second_slash");attacks.equip(player,"longsword_slash");
        var now=new AtomicLong(10000);var weapons=new WeaponService(plugin,now::get);var mythic=mock(io.lumine.mythic.bukkit.MythicBukkit.class);var helper=mock(io.lumine.mythic.bukkit.BukkitAPIHelper.class);when(mythic.getAPIHelper()).thenReturn(helper);
        try(var staticMythic=mockStatic(io.lumine.mythic.bukkit.MythicBukkit.class)) {
            staticMythic.when(io.lumine.mythic.bukkit.MythicBukkit::inst).thenReturn(mythic);when(helper.castSkill(eq(player),anyString(),any(),eq(1F))).thenReturn(true);
            assertTrue(weapons.trigger(player,SkillTrigger.LEFT));attacks.equip(player,"second_slash");assertTrue(weapons.trigger(player,SkillTrigger.LEFT));verify(helper,times(1)).castSkill(eq(player),anyString(),any(),eq(1F));
            now.addAndGet(417);weapons.trigger(player,SkillTrigger.LEFT);verify(helper).castSkill(player,"SecondSlash",null,1F);
            attacks.grant(player,"bow_piercing");attacks.equip(player,"bow_piercing");when(item.getType()).thenReturn(Material.BOW);when(meta.getLore()).thenReturn(List.of());when(player.getItemInUse()).thenReturn(item);when(item.isSimilar(item)).thenReturn(true);when(player.getItemInUseTicks()).thenReturn(71992);
            now.addAndGet(1000);assertTrue(weapons.trigger(player,SkillTrigger.RIGHT));verify(helper,never()).castSkill(player,"BasicAttack_BowPiercing",null,1F);
            assertTrue(weapons.releaseBow(player,weapons.match(player).orElseThrow()));verify(helper).castSkill(player,"BasicAttack_BowPiercing",null,1F);
        }
    }
    @Test void codecKeepsOwnershipAndAllTypesAcrossProfilesAndOldDataStartsEmpty() throws Exception {
        attacks.grant(player,"longsword_slash");attacks.grant(player,"staff_arcane");attacks.equip(player,"longsword_slash");attacks.equip(player,"staff_arcane");data.jobId("mage");
        var yaml=new YamlConfiguration();PlayerSkillCodec.write(yaml,data);var persisted=new YamlConfiguration();persisted.loadFromString(yaml.saveToString());var restored=PlayerSkillCodec.read(persisted);
        assertEquals(data.basicAttacks(),restored.basicAttacks());assertEquals(data.basicAttackBindings(),restored.basicAttackBindings());data=restored;
        attacks.reload();data.jobId("warrior");assertEquals("BasicAttack_LongswordSlash",attacks.match(player).orElseThrow().mythicSkill());
        data=new PlayerSkillData();assertTrue(attacks.match(player).isEmpty());assertTrue(PlayerSkillCodec.read(new YamlConfiguration()).basicAttacks().isEmpty());
    }
}
