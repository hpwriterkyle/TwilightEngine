package cn.kr.skill.weapon;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.data.PlayerDataStore;
import cn.kr.skill.data.PlayerSkillData;
import cn.kr.skill.model.SkillTrigger;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.bukkit.BukkitAPIHelper;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WeaponServiceTest {
    @TempDir Path dir;
    KrSkillPlugin plugin; Player player; PlayerSkillData data; ItemStack item; ItemMeta meta; AtomicLong now;
    @BeforeEach void setup() throws Exception {
        plugin = mock(KrSkillPlugin.class);
        when(plugin.getDataFolder()).thenReturn(dir.toFile());
        when(plugin.getLogger()).thenReturn(java.util.logging.Logger.getAnonymousLogger());
        when(plugin.getConfig()).thenReturn(new YamlConfiguration());
        var store = mock(PlayerDataStore.class); when(plugin.data()).thenReturn(store);
        player = mock(Player.class); UUID uuid = UUID.randomUUID(); when(player.getUniqueId()).thenReturn(uuid);
        when(player.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
        data = new PlayerSkillData(); when(store.get(uuid)).thenReturn(data);
        var inventory = mock(PlayerInventory.class); when(player.getInventory()).thenReturn(inventory);
        item = mock(ItemStack.class); meta = mock(ItemMeta.class); when(inventory.getItemInMainHand()).thenReturn(item);
        when(item.getType()).thenReturn(Material.IRON_SWORD); when(item.getItemMeta()).thenReturn(meta);
        when(meta.hasLore()).thenReturn(true); when(meta.getLore()).thenReturn(List.of("§7武器类型: 长剑", "§a攻击速度: 0.7"));
        when(meta.hasDisplayName()).thenReturn(true); when(meta.getDisplayName()).thenReturn("§c魔族长剑");
        now = new AtomicLong(10000);
        Files.createDirectories(dir.resolve("Weapon"));
        String examples = Files.readString(Path.of("src/main/resources/Weapon/examples.yml")).replace("enabled: false", "enabled: true");
        Files.writeString(dir.resolve("Weapon/examples.yml"), examples);
    }
    @Test void weightedAndConditionsSelectOneAndRespectCurrentJob() {
        var service = new WeaponService(plugin, now::get);
        assertEquals("demon-longsword", service.match(player).orElseThrow().id());
        data.jobId("guardian"); assertEquals("job-longsword", service.match(player).orElseThrow().id());
        data.jobId(""); when(meta.getDisplayName()).thenReturn("普通长剑");
        assertEquals("longsword", service.match(player).orElseThrow().id());
        when(meta.getLore()).thenReturn(List.of("长弓")); assertEquals("longbow", service.match(player).orElseThrow().id());
        when(meta.getLore()).thenReturn(List.of("法杖")); assertEquals("staff", service.match(player).orElseThrow().id());
        when(meta.getLore()).thenReturn(List.of("短刀")); assertTrue(service.match(player).isEmpty());
    }
    @Test void speedIsFrequencyMultiplierAndHandlesMissingZeroAndMalformedValues() {
        var weapon = new WeaponService(plugin, now::get).match(player).orElseThrow();
        assertEquals(1429, weapon.intervalMillis(item));
        when(meta.getLore()).thenReturn(List.of("攻击速度：1.0")); assertEquals(1000, weapon.intervalMillis(item));
        when(meta.getLore()).thenReturn(List.of("攻击速度: 2.0")); assertEquals(500, weapon.intervalMillis(item));
        when(meta.getLore()).thenReturn(List.of("攻击速度: 0")); assertEquals(Long.MAX_VALUE, weapon.intervalMillis(item));
        when(meta.getLore()).thenReturn(List.of("攻击速度: -1")); assertEquals(1000, weapon.intervalMillis(item));
        when(meta.getLore()).thenReturn(List.of("攻击速度: 无")); assertEquals(1000, weapon.intervalMillis(item));
        when(meta.hasLore()).thenReturn(false); assertEquals(1000, weapon.intervalMillis(item));
    }
    @Test void cooldownReservesBothLeftTriggersAndSurvivesWeaponChangeAndReload() {
        var service = new WeaponService(plugin, now::get);
        var mythic = mock(MythicBukkit.class); var helper = mock(BukkitAPIHelper.class);
        when(mythic.getAPIHelper()).thenReturn(helper);
        try (var mocked = mockStatic(MythicBukkit.class)) {
            mocked.when(MythicBukkit::inst).thenReturn(mythic);
            when(helper.castSkill(eq(player), anyString(), any(), eq(1.0F))).thenReturn(true);
            assertTrue(service.trigger(player, SkillTrigger.LEFT));
            data.jobId("guardian"); service.reload();
            assertTrue(service.trigger(player, SkillTrigger.SHIFT_LEFT));
            verify(helper, times(1)).castSkill(eq(player), anyString(), any(), eq(1.0F));
            now.addAndGet(1428); service.trigger(player, SkillTrigger.LEFT);
            verify(helper, times(1)).castSkill(eq(player), anyString(), any(), eq(1.0F));
            now.incrementAndGet(); service.trigger(player, SkillTrigger.LEFT);
            verify(helper).castSkill(player, "Weapon_GuardianSword_Attack", null, 1.0F);
            assertFalse(service.trigger(player, SkillTrigger.RIGHT));
        }
    }
    @Test void weaponsPassivesOnlyFireAfterSuccessfulAcceptedAttacks() {
        var passive = mock(cn.kr.skill.service.PassiveSkillService.class); when(plugin.passives()).thenReturn(passive);
        var service = new WeaponService(plugin, now::get);
        withMythic(helper -> {
            when(helper.castSkill(eq(player), anyString(), any(), eq(1.0F))).thenReturn(false, true);
            service.trigger(player, SkillTrigger.LEFT); verifyNoInteractions(passive);
            now.addAndGet(1500); service.trigger(player, SkillTrigger.LEFT); verify(passive).onWeaponAttack(player);
            service.trigger(player, SkillTrigger.LEFT); verify(passive, times(1)).onWeaponAttack(player);
        });
    }
    @Test void invalidEntryDoesNotPreventOtherEntriesOrNestedFilesLoading() throws Exception {
        Files.createDirectories(dir.resolve("Weapon/nested"));
        Files.writeString(dir.resolve("Weapon/nested/custom.yml"), """
                weapons:
                  bad:
                    mythic-skill: Bad
                    conditions:
                      job-typo: guardian
                  custom:
                    weight: 999
                    mythic-skill: Custom
                    conditions:
                      materials: IRON_SWORD
                      permissions: krskill.custom
                """);
        var service = new WeaponService(plugin, now::get);
        assertEquals("demon-longsword", service.match(player).orElseThrow().id());
        when(player.hasPermission("krskill.custom")).thenReturn(true);
        assertEquals("custom", service.match(player).orElseThrow().id());
    }
    private WeaponService chargedBow(String extraConfig) throws Exception {
        Files.writeString(dir.resolve("Weapon/examples.yml"), """
                weapons:
                  bow:
                    mythic-skill: BowAttack
                    base-attack-speed: 1.0
                    bow-charge:
                      enabled: true
                """ + extraConfig + """
                    conditions:
                      materials: BOW
                """);
        when(item.getType()).thenReturn(Material.BOW);
        when(item.isSimilar(item)).thenReturn(true);
        when(player.getItemInUse()).thenReturn(item);
        when(meta.getLore()).thenReturn(List.of("攻击速度: 1.0"));
        return new WeaponService(plugin, now::get);
    }
    private void withMythic(java.util.function.Consumer<BukkitAPIHelper> assertions) {
        var mythic = mock(MythicBukkit.class); var helper = mock(BukkitAPIHelper.class);
        when(mythic.getAPIHelper()).thenReturn(helper);
        try (var mocked = mockStatic(MythicBukkit.class)) {
            mocked.when(MythicBukkit::inst).thenReturn(mythic);
            when(helper.castSkill(eq(player), anyString(), any(), eq(1.0F))).thenReturn(true);
            assertions.accept(helper);
        }
    }
    @Test void chargedBowRequiresEightTicksAndReservesBothMouseButtons() throws Exception {
        var service = chargedBow(""); var weapon = service.match(player).orElseThrow();
        withMythic(helper -> {
            for (var trigger : List.of(SkillTrigger.LEFT, SkillTrigger.SHIFT_LEFT, SkillTrigger.RIGHT, SkillTrigger.SHIFT_RIGHT))
                assertTrue(service.trigger(player, trigger));
            verifyNoInteractions(helper);
            when(player.getItemInUseTicks()).thenReturn(72000 - 7);
            assertFalse(service.releaseBow(player, weapon)); verifyNoInteractions(helper);
            when(player.getItemInUseTicks()).thenReturn(72000 - 8);
            assertTrue(service.releaseBow(player, weapon));
            assertTrue(service.releaseBow(player, weapon)); // Shared cooldown suppresses second cast.
            verify(helper, times(1)).castSkill(player, "BowAttack", null, 1.0F);
        });
    }
    @Test void chargeScalesWithLoreAndContinuesPastFullDraw() throws Exception {
        var service = chargedBow(""); var weapon = service.match(player).orElseThrow();
        withMythic(helper -> {
            when(meta.getLore()).thenReturn(List.of("攻击速度: 2.0"));
            when(player.getItemInUseTicks()).thenReturn(72000 - 3); assertFalse(service.releaseBow(player, weapon));
            when(player.getItemInUseTicks()).thenReturn(72000 - 4); assertTrue(service.releaseBow(player, weapon));
            now.addAndGet(500);
            when(meta.getLore()).thenReturn(List.of("攻击速度: 0.1"));
            when(player.getItemInUseTicks()).thenReturn(72000 - 79); assertFalse(service.releaseBow(player, weapon));
            when(player.getItemInUseTicks()).thenReturn(72000 - 80); assertTrue(service.releaseBow(player, weapon));
            verify(helper, times(2)).castSkill(player, "BowAttack", null, 1.0F);
        });
    }
    @Test void chargeOptionsSupportCustomTimeFixedTimeAndEarlyRelease() throws Exception {
        var fixed = chargedBow("      min-seconds: 0.6\n      scale-with-attack-speed: false\n");
        var fixedWeapon = fixed.match(player).orElseThrow();
        when(meta.getLore()).thenReturn(List.of("攻击速度: 2.0"));
        withMythic(helper -> {
            when(player.getItemInUseTicks()).thenReturn(72000 - 11); assertFalse(fixed.releaseBow(player, fixedWeapon));
            when(player.getItemInUseTicks()).thenReturn(72000 - 12); assertTrue(fixed.releaseBow(player, fixedWeapon));
        });
        var early = chargedBow("      allow-early-release: true\n"); var earlyWeapon = early.match(player).orElseThrow();
        withMythic(helper -> {
            when(player.getItemInUseTicks()).thenReturn(72000 - 3); assertTrue(early.releaseBow(player, earlyWeapon));
            verify(helper).castSkill(player, "BowAttack", null, 1.0F);
        });
    }
    @Test void zeroSpeedInvalidUseAndDeadPlayerCannotReleaseSkill() throws Exception {
        var service = chargedBow("      allow-early-release: true\n"); var weapon = service.match(player).orElseThrow();
        withMythic(helper -> {
            when(player.getItemInUseTicks()).thenReturn(72000 - 40);
            when(meta.getLore()).thenReturn(List.of("攻击速度: 0")); assertFalse(service.releaseBow(player, weapon));
            when(meta.getLore()).thenReturn(List.of("攻击速度: 1"));
            when(player.getItemInUse()).thenReturn(null); assertFalse(service.releaseBow(player, weapon));
            when(player.getItemInUse()).thenReturn(item); when(player.isDead()).thenReturn(true);
            assertTrue(service.releaseBow(player, weapon)); verifyNoInteractions(helper);
        });
    }
    @Test void jobCastBlocksDirectMeleeAndChargedBowWithoutStartingCooldown() throws Exception {
        var jobs = mock(cn.kr.skill.job.JobService.class); when(plugin.jobs()).thenReturn(jobs);
        when(jobs.isCasting(player)).thenReturn(true);
        var melee = new WeaponService(plugin, now::get);
        withMythic(helper -> { assertTrue(melee.trigger(player, SkillTrigger.LEFT)); verifyNoInteractions(helper); });
        var bow = chargedBow(""); var weapon = bow.match(player).orElseThrow();
        when(player.getItemInUseTicks()).thenReturn(72000 - 40);
        withMythic(helper -> {
            assertTrue(bow.releaseBow(player, weapon)); verifyNoInteractions(helper);
            when(jobs.isCasting(player)).thenReturn(false);
            assertTrue(bow.releaseBow(player, weapon)); verify(helper).castSkill(player, "BowAttack", null, 1.0F);
        });
    }

    @Test void weaponCanUseIndependentLeftAndRightAttacksAndBowChargeIntervals() throws Exception {
        Files.writeString(dir.resolve("Weapon/dual.yml"), """
                weapons:
                  dual-bow:
                    enabled: true
                    weight: 999
                    mythic-skill: LeftSwing
                    base-attack-speed: 2.0
                    bow-charge:
                      enabled: false
                    right-click:
                      mythic-skill: RightDraw
                      base-attack-speed: 0.5
                      bow-charge:
                        enabled: true
                        min-seconds: 0.8
                        scale-with-attack-speed: false
                        allow-early-release: false
                    conditions:
                      materials: [BOW]
                """);
        when(item.getType()).thenReturn(Material.BOW);
        when(meta.getLore()).thenReturn(List.of("攻击速度: 1.0"));
        when(item.isSimilar(item)).thenReturn(true); when(player.getItemInUse()).thenReturn(item);
        var service = new WeaponService(plugin, now::get); var weapon = service.match(player).orElseThrow();
        assertEquals("LeftSwing", weapon.mythicSkill());
        assertEquals("RightDraw", weapon.rightAttack().mythicSkill());
        assertEquals(500, weapon.intervalMillis(item));
        assertEquals(2000, weapon.intervalMillis(item, weapon.rightAttack()));
        withMythic(helper -> {
            assertTrue(service.trigger(player, SkillTrigger.LEFT));
            verify(helper).castSkill(player, "LeftSwing", null, 1.0F);
            now.addAndGet(500);
            assertTrue(service.trigger(player, SkillTrigger.RIGHT));
            verify(helper, times(1)).castSkill(player, "LeftSwing", null, 1.0F);
            when(player.getItemInUseTicks()).thenReturn(72000 - 15);
            assertFalse(service.releaseBow(player, weapon));
            when(player.getItemInUseTicks()).thenReturn(72000 - 16);
            now.addAndGet(2000);
            assertTrue(service.releaseBow(player, weapon));
            verify(helper).castSkill(player, "RightDraw", null, 1.0F);
        });
    }
    @Test void apBonusChangesAcceptedAttacksAndBowChargeWithoutBypassingExistingCooldown() throws Exception {
        var config = plugin.getConfig();
        try (var ap = mockStatic(cn.kr.skill.service.AttributePlusVariableService.class)) {
            ap.when(() -> cn.kr.skill.service.AttributePlusVariableService.readCombatBonus(player, "gongsu", true, "max"))
                    .thenReturn(Optional.of(new cn.kr.skill.service.AttributePlusVariableService.BonusValue("attribute:speed", 100)));
            var service = new WeaponService(plugin, now::get);
            when(meta.getLore()).thenReturn(List.of("长剑", "攻击速度: 1.0"));
            withMythic(helper -> {
                service.trigger(player, SkillTrigger.LEFT);
                now.addAndGet(499); service.trigger(player, SkillTrigger.LEFT);
                verify(helper, times(1)).castSkill(eq(player), anyString(), any(), eq(1.0F));
                now.incrementAndGet(); service.trigger(player, SkillTrigger.LEFT);
                verify(helper, times(2)).castSkill(eq(player), anyString(), any(), eq(1.0F));
            });
            var bow = chargedBow(""); var weapon = bow.match(player).orElseThrow();
            withMythic(helper -> {
                when(player.getItemInUseTicks()).thenReturn(72000 - 3); assertFalse(bow.releaseBow(player, weapon));
                when(player.getItemInUseTicks()).thenReturn(72000 - 4); assertTrue(bow.releaseBow(player, weapon));
                verify(helper).castSkill(player, "BowAttack", null, 1.0F);
            });
        }
    }
    @Test void bonusAppliesBeforeRoundingAndPreservesFiftyMillisecondFloorAndZeroLore() {
        var weapon = new WeaponService(plugin, now::get).match(player).orElseThrow();
        assertEquals(715, weapon.intervalMillis(item, weapon.leftAttack(), 2)); // 1000 / (1 * 0.7 * 2)
        assertEquals(50, weapon.intervalMillis(item, weapon.leftAttack(), 100));
        assertEquals(Long.MAX_VALUE, weapon.intervalMillis(item, weapon.leftAttack(), 0));
        when(meta.getLore()).thenReturn(List.of("攻击速度: 0"));
        assertEquals(Long.MAX_VALUE, weapon.intervalMillis(item, weapon.leftAttack(), 100));
    }
    @Test void rightClickUsesBonusAndLiveChangesApplyOnlyToSubsequentAttacks() throws Exception {
        Files.writeString(dir.resolve("Weapon/examples.yml"), """
                weapons:
                  sword:
                    mythic-skill: Left
                    base-attack-speed: 1.0
                    right-click:
                      mythic-skill: Right
                      base-attack-speed: 2.0
                    conditions:
                      materials: IRON_SWORD
                """);
        when(meta.getLore()).thenReturn(List.of("攻击速度: 1.0"));
        var stat = new java.util.concurrent.atomic.AtomicReference<Double>(100.0);
        try (var ap = mockStatic(cn.kr.skill.service.AttributePlusVariableService.class)) {
            ap.when(() -> cn.kr.skill.service.AttributePlusVariableService.readCombatBonus(player, "gongsu", true, "max"))
                    .thenAnswer(a -> Optional.of(new cn.kr.skill.service.AttributePlusVariableService.BonusValue("attribute:speed", stat.get())));
            var service = new WeaponService(plugin, now::get);
            withMythic(helper -> {
                service.trigger(player, SkillTrigger.RIGHT); // right interval 250ms
                service.trigger(player, SkillTrigger.LEFT); // left interval 500ms
                stat.set(500.0); // should not rewrite either in-progress interval
                now.addAndGet(249); service.trigger(player, SkillTrigger.RIGHT); assertFalse(service.attackReady(player));
                verify(helper, times(1)).castSkill(player, "Right", null, 1.0F);
                now.incrementAndGet(); service.trigger(player, SkillTrigger.RIGHT);
                verify(helper, times(2)).castSkill(player, "Right", null, 1.0F);
                now.addAndGet(250); assertTrue(service.attackReady(player));
                service.trigger(player, SkillTrigger.LEFT); // new bonus: ceil(1000/6) = 167ms
                now.addAndGet(166); assertFalse(service.attackReady(player));
                now.incrementAndGet(); assertTrue(service.attackReady(player));
            });
        }
    }
}
