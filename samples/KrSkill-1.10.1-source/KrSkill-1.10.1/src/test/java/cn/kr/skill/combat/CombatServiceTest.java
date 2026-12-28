package cn.kr.skill.combat;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.service.SkillCastService;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SuppressWarnings("deprecation")
class CombatServiceTest {
    KrSkillPlugin plugin; StaminaService stamina; Player player; CombatService combat; RollSkillBridge rollSkill;
    java.util.concurrent.atomic.AtomicLong clock;
    @BeforeEach void setup() {
        plugin = mock(KrSkillPlugin.class); stamina = mock(StaminaService.class); player = mock(Player.class);
        when(plugin.getConfig()).thenReturn(new YamlConfiguration());
        when(plugin.caster()).thenReturn(mock(SkillCastService.class));
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(player.getMaxHealth()).thenReturn(100.0);
        when(player.getPersistentDataContainer()).thenReturn(mock(PersistentDataContainer.class));
        when(player.hasPermission("krskill.use")).thenReturn(true);
        when(player.isOnGround()).thenReturn(true);
        when(player.getLocation()).thenReturn(new Location(null, 0, 0, 0, 0, 0));
        when(stamina.current(player)).thenReturn(100.0);
        when(stamina.maximum(player)).thenReturn(100.0);
        when(stamina.spend(eq(player), anyInt(), anyBoolean())).thenReturn(true);
        when(plugin.getLogger()).thenReturn(mock(java.util.logging.Logger.class));
        rollSkill = mock(RollSkillBridge.class);
        when(rollSkill.exists(anyString())).thenReturn(true);
        when(rollSkill.cast(any(), anyString())).thenReturn(true);
        clock = new java.util.concurrent.atomic.AtomicLong(100_000);
        combat = new CombatService(plugin, stamina, rollSkill, clock::get);
    }
    @Test void successfulRollCastsConfiguredMythicSkillOnceAfterCostAndBeforeMovement() {
        plugin.getConfig().set("combat.roll.mythic-skill", "MyRollFeedback");
        assertTrue(combat.roll(player, "forward")); assertFalse(combat.roll(player, "forward"));
        var order = inOrder(stamina, rollSkill, player);
        order.verify(rollSkill).exists("MyRollFeedback");
        order.verify(stamina).spend(player, 40, false);
        order.verify(rollSkill).cast(player, "MyRollFeedback");
        order.verify(player).setVelocity(any());
        verify(rollSkill, times(1)).cast(player, "MyRollFeedback");
    }
    @Test void airborneRollIsAllowedAndInsufficientStaminaStillBlocksIt() {
        when(player.isOnGround()).thenReturn(false); when(stamina.spend(player, 40, false)).thenReturn(false);
        assertFalse(combat.roll(player, "forward")); verify(rollSkill).exists("KrSkill_Roll"); verify(rollSkill, never()).cast(any(), anyString());
        when(stamina.spend(player, 40, false)).thenReturn(true);
        assertTrue(combat.roll(player, "forward")); verify(rollSkill).cast(player, "KrSkill_Roll");
    }
    @Test void missingMythicSkillBlocksRollWithoutChargingStamina() {
        when(rollSkill.exists("KrSkill_Roll")).thenReturn(false);
        assertFalse(combat.roll(player, "forward"));
        verify(stamina, never()).spend(any(), anyInt(), anyBoolean());
        verify(player, never()).setVelocity(any()); verify(rollSkill, never()).cast(any(), anyString());
    }
    @Test void failedCastRefundsStaminaAndReleasesCooldownForRetry() {
        when(rollSkill.cast(player, "KrSkill_Roll")).thenReturn(false, true);
        when(stamina.current(player)).thenReturn(60.0);
        assertFalse(combat.roll(player, "forward")); verify(stamina).write(player, 100);
        verify(player, never()).setVelocity(any());
        assertTrue(combat.roll(player, "forward"));
        verify(player, times(1)).setVelocity(any());
    }
    @Test void exceptionFromMythicSkillAlsoRefundsAndDoesNotMove() {
        when(rollSkill.cast(player, "KrSkill_Roll")).thenThrow(new IllegalStateException("bad mechanic"));
        when(stamina.current(player)).thenReturn(60.0);
        assertFalse(combat.roll(player, "forward")); verify(stamina).write(player, 100);
        verify(player, never()).setVelocity(any());
    }
    @Test void mythicSkillCannotRecursivelyRollDuringItsOwnInvocation() {
        when(rollSkill.cast(player, "KrSkill_Roll")).thenAnswer(invocation -> {
            assertFalse(combat.roll(player, "forward")); return true;
        });
        assertTrue(combat.roll(player, "forward"));
        verify(stamina, times(1)).spend(player, 40, false);
        verify(rollSkill, times(1)).cast(player, "KrSkill_Roll");
    }
    @Test void emptySkillSettingKeepsMovementWithoutMMEffects() {
        plugin.getConfig().set("combat.roll.mythic-skill", "");
        assertTrue(combat.roll(player, "back")); verifyNoInteractions(rollSkill);
    }
    @Test void directionHasItsOwnMotionAndOptionalMythicSkill() {
        plugin.getConfig().set("combat.roll.directions.back.x", 1.4);
        plugin.getConfig().set("combat.roll.directions.back.y", 0.3);
        plugin.getConfig().set("combat.roll.directions.back.mythic-skill", "RollBack");
        assertTrue(combat.roll(player, "back"));
        verify(rollSkill).cast(player, "RollBack");
        var vector = org.mockito.ArgumentCaptor.forClass(Vector.class); verify(player).setVelocity(vector.capture());
        assertEquals(-1.4, vector.getValue().getZ(), 0.00001);
        assertEquals(0.3, vector.getValue().getY(), 0.00001);
    }
    @Test void combinedDirectionUsesLateralConfigInsteadOfDiagonalMovement() {
        plugin.getConfig().set("combat.roll.directions.right.x", 1.2);
        plugin.getConfig().set("combat.roll.directions.right.y", -0.1);
        assertTrue(combat.roll(player, "forward_right"));
        var vector = org.mockito.ArgumentCaptor.forClass(Vector.class); verify(player).setVelocity(vector.capture());
        assertEquals(-1.2, vector.getValue().getX(), 0.00001);
        assertEquals(0, vector.getValue().getZ(), 0.00001);
        assertEquals(-0.1, vector.getValue().getY(), 0.00001);
    }
    @Test void globalCooldownIsSharedAcrossEveryDirectionAndTakesPrecedenceOverOldSetting() {
        plugin.getConfig().set("combat.roll.global-cooldown-ticks", 80);
        plugin.getConfig().set("combat.roll.cooldown-ticks", 1);
        assertTrue(combat.roll(player, "forward"));
        assertFalse(combat.roll(player, "back")); assertFalse(combat.roll(player, "left")); assertFalse(combat.roll(player, "right"));
        verify(stamina, times(1)).spend(player, 40, false);
        verify(rollSkill, times(1)).cast(player, "KrSkill_Roll");
    }
    @Test void globalCooldownExpiresAtConfiguredBoundary() {
        plugin.getConfig().set("combat.roll.global-cooldown-ticks", 16);
        assertTrue(combat.roll(player, "left"));
        clock.addAndGet(799); assertFalse(combat.roll(player, "forward"));
        clock.addAndGet(1); assertTrue(combat.roll(player, "right"));
        verify(stamina, times(2)).spend(player, 40, false);
    }
    @Test void rollSendsNoBuiltinAnimationEvenWhenLegacyConfigHasAnAnimation() throws Exception {
        var views = mock(dev.twilight.bukkit.api.TwilightModules.Endpoint.class);
        when(plugin.views()).thenReturn(views); when(views.ready(player)).thenReturn(true);
        plugin.getConfig().set("combat.roll.animation", "krskill_roll");
        assertTrue(combat.roll(player, "forward"));
        var snapshot = org.mockito.ArgumentCaptor.forClass(com.google.gson.JsonObject.class);
        verify(views).publish(eq(player), eq("combat"), snapshot.capture());
        assertEquals("", snapshot.getValue().get("animation").getAsString());
    }
    @Test void rollLookingStraightUpStillMovesHorizontallyWithoutInvalidVectors() {
        when(player.getLocation()).thenReturn(new Location(null, 0, 0, 0, 90, -90));
        assertTrue(combat.roll(player, "forward"));
        var vector = org.mockito.ArgumentCaptor.forClass(Vector.class); verify(player).setVelocity(vector.capture());
        assertEquals(-0.9, vector.getValue().getX(), 0.00001);
        assertEquals(0.15, vector.getValue().getY(), 0.00001);
    }
    EntityDamageEvent hit(double damage, boolean blocked) {
        var event = mock(EntityDamageEvent.class);
        when(event.getEntity()).thenReturn(player);
        when(event.isApplicable(EntityDamageEvent.DamageModifier.BLOCKING)).thenReturn(true);
        when(event.getDamage(EntityDamageEvent.DamageModifier.BLOCKING)).thenReturn(blocked ? -1.0 : 0.0);
        when(event.getDamage()).thenReturn(damage);
        combat.capture(event); return event;
    }
    @ParameterizedTest @CsvSource({"10,20,0", "10.01,45,0.1", "50,45,0.1", "50.01,60,0.25", "75,60,0.25", "75.01,100,0.45"})
    void settlesAPDamageAtInclusiveBoundaries(double damage, int cost, double retained) {
        var event = hit(damage, true);
        // AP may have changed the vanilla shield modifier to zero before HIGHEST.
        when(event.getDamage(EntityDamageEvent.DamageModifier.BLOCKING)).thenReturn(0.0);
        combat.settle(event);
        verify(stamina, times(1)).spend(player, cost, true);
        verify(event).setDamage(EntityDamageEvent.DamageModifier.BLOCKING, -damage * (1 - retained));
        if (damage > 75) { verify(player).setCooldown(Material.SHIELD, 60); verify(player).playEffect(EntityEffect.SHIELD_BREAK); }
        else verify(player, never()).playEffect(EntityEffect.SHIELD_BREAK);
    }
    @Test void rearHitsNeverSpendOrReduceDamage() {
        var event = hit(90, false);
        assertNull(combat.preview(player, 90)); combat.settle(event);
        verify(stamina, never()).spend(any(), anyInt(), anyBoolean());
        verify(event, never()).setDamage(any(EntityDamageEvent.DamageModifier.class), anyDouble());
    }
    @Test void exhaustedShieldDoesNotRetainVanillaProtection() {
        when(stamina.current(player)).thenReturn(0.0);
        var event = hit(20, true); assertNull(combat.preview(player, 20)); combat.settle(event);
        verify(event).setDamage(EntityDamageEvent.DamageModifier.BLOCKING, 0.0);
        verify(stamina, never()).spend(any(), anyInt(), anyBoolean());
    }
    @Test void positiveButInsufficientStaminaAllowsTheLastBlock() {
        when(stamina.current(player)).thenReturn(1.0);
        var event = hit(60, true); combat.settle(event);
        verify(stamina).spend(player, 60, true);
        verify(event).setDamage(EntityDamageEvent.DamageModifier.BLOCKING, -45.0);
    }
    @Test void heavyHitPreventsTheNextBlockEvenIfResourceIsRefilled() {
        combat.settle(hit(90, true)); assertFalse(combat.canRaise(player));
        var second = hit(20, true); combat.settle(second);
        verify(stamina, times(1)).spend(any(), anyInt(), anyBoolean());
        verify(second).setDamage(EntityDamageEvent.DamageModifier.BLOCKING, 0.0);
    }
    @Test void rollUsesStrictCostAndCannotBeSpammed() {
        assertTrue(combat.roll(player, "left")); assertFalse(combat.roll(player, "right"));
        verify(stamina, times(1)).spend(player, 40, false);
        var captor = org.mockito.ArgumentCaptor.forClass(Vector.class); verify(player).setVelocity(captor.capture());
        assertEquals(0.9, captor.getValue().getX(), 0.00001);
        assertFalse(combat.canRaise(player));
    }
    @Test void insufficientStaminaOrAirborneRollDoesNotMove() {
        when(stamina.spend(player, 40, false)).thenReturn(false);
        assertFalse(combat.roll(player, "forward")); verify(player, never()).setVelocity(any());
        when(player.isOnGround()).thenReturn(false);
        combat.roll(player, "forward"); verify(stamina, times(2)).spend(player, 40, false);
    }
    @Test void shieldPreviewDoesNotConsumeResourceAndEndsWithItsParentEvent() {
        var event = hit(40, true); assertEquals(45, combat.preview(player, 40).cost());
        verify(stamina, never()).spend(any(), anyInt(), anyBoolean());
        combat.finish(event); assertNull(combat.preview(player, 40));
    }
    @Test void disabledFeatureLeavesVanillaShieldAlone() {
        plugin.getConfig().set("stamina.enabled", false);
        var event = hit(30, true); combat.settle(event);
        verifyNoInteractions(stamina); verify(event, never()).setDamage(any(EntityDamageEvent.DamageModifier.class), anyDouble());
    }
}
