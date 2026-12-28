package cn.kr.skill.service;

import cn.kr.skill.KrSkillPlugin;
import com.google.gson.*;
import org.bukkit.*;
import org.bukkit.attribute.*;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CombatHudServiceTest {
    KrSkillPlugin plugin; Server server; Player player; LivingEntity enemy; World world; CombatHudService hud;
    @BeforeEach void setup() {
        plugin = mock(KrSkillPlugin.class); server = mock(Server.class); when(plugin.getServer()).thenReturn(server); when(server.isPrimaryThread()).thenReturn(true);
        player = mock(Player.class); enemy = mock(LivingEntity.class); world = mock(World.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID()); when(enemy.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getWorld()).thenReturn(world); when(enemy.getWorld()).thenReturn(world);
        when(player.getLocation()).thenReturn(new Location(world, 0, 0, 0));
        when(enemy.getLocation()).thenReturn(new Location(world, 30, 0, 0));
        when(enemy.isValid()).thenReturn(true); when(player.canSee(enemy)).thenReturn(true);
        when(enemy.getName()).thenReturn("Test Mob"); when(enemy.getHealth()).thenReturn(75D);
        when(server.getEntity(enemy.getUniqueId())).thenReturn(enemy);
        doReturn(List.of(player)).when(server).getOnlinePlayers();
        var views = mock(dev.twilight.bukkit.api.TwilightModules.Endpoint.class);
        when(plugin.views()).thenReturn(views); when(views.ready(player)).thenReturn(true);
        hud = new CombatHudService(plugin);
    }
    void hit(Entity source, double damage) {
        var event = mock(EntityDamageByEntityEvent.class); when(event.getDamager()).thenReturn(source);
        when(event.getEntity()).thenReturn(enemy); when(event.getFinalDamage()).thenReturn(damage); hud.damage(event);
    }
    JsonObject send() throws Exception {
        clearInvocations(plugin.views()); var method = CombatHudService.class.getDeclaredMethod("sendAll"); method.setAccessible(true); method.invoke(hud);
        var snapshot = ArgumentCaptor.forClass(JsonObject.class);
        verify(plugin.views()).publish(eq(player), eq("targets"), snapshot.capture());
        return snapshot.getValue();
    }
    @Test void boundaryIncludedAndOutOfRangeTargetReturnsWithoutAnotherHit() throws Exception {
        hit(player, 1); assertEquals(1, send().getAsJsonArray("targets").size());
        when(enemy.getLocation()).thenReturn(new Location(world, 30.01, 0, 0)); assertTrue(send().getAsJsonArray("targets").isEmpty());
        when(enemy.getLocation()).thenReturn(new Location(world, 29, 0, 0)); assertEquals(1, send().getAsJsonArray("targets").size());
    }
    @Test void projectileShooterTracksAndZeroDamageDoesNot() throws Exception {
        hit(player, 0); assertTrue(send().getAsJsonArray("targets").isEmpty());
        var arrow = mock(Projectile.class); when(arrow.getShooter()).thenReturn(player); hit(arrow, 5);
        var row = send().getAsJsonArray("targets").get(0).getAsJsonObject(); assertEquals(75D, row.get("health").getAsDouble());
        assertTrue(row.get("remainingMs").getAsLong() <= 30000);
    }
    @Test void deadAndHiddenTargetsDisappear() throws Exception {
        hit(player, 1); when(player.canSee(enemy)).thenReturn(false); assertTrue(send().getAsJsonArray("targets").isEmpty());
        when(player.canSee(enemy)).thenReturn(true); when(enemy.isDead()).thenReturn(true); assertTrue(send().getAsJsonArray("targets").isEmpty());
        when(enemy.isDead()).thenReturn(false); assertTrue(send().getAsJsonArray("targets").isEmpty());
    }
    @Test void deadlinePrunesAndAnotherHitRestartsTimer() throws Exception {
        hit(player, 1);
        var field = CombatHudService.class.getDeclaredField("tracked"); field.setAccessible(true);
        @SuppressWarnings("unchecked") var tracked = (Map<UUID, Map<UUID, Long>>)field.get(hud);
        tracked.get(player.getUniqueId()).put(enemy.getUniqueId(), System.currentTimeMillis() - 1);
        assertTrue(send().getAsJsonArray("targets").isEmpty());
        hit(player, 1); assertEquals(1, send().getAsJsonArray("targets").size());
    }
    @Test void attachmentAloneTracksTargetAndSendsRealProgress() throws Exception {
        long now = System.currentTimeMillis();
        hud.attachment(enemy, player, "&c火元素伤害", 125, 500, now + 10000, 0, 0);
        var targets = send().getAsJsonArray("targets");
        assertEquals(1, targets.size());
        var rows = targets.get(0).getAsJsonObject().getAsJsonArray("attachments");
        assertEquals(1, rows.size());
        var fire = rows.get(0).getAsJsonObject();
        assertEquals("fire", fire.get("id").getAsString());
        assertEquals(125D, fire.get("value").getAsDouble());
        assertEquals(500D, fire.get("max").getAsDouble());
        assertTrue(fire.get("expiresMs").getAsLong() > 0);
    }
    @Test void unknownOrInvalidAttachmentDoesNotCreateTargetHud() throws Exception {
        long until = System.currentTimeMillis() + 10000;
        hud.attachment(enemy, player, "unknown", 125, 500, until, 0, 0);
        hud.attachment(enemy, player, "fire", Double.NaN, 500, until, 0, 0);
        assertTrue(send().getAsJsonArray("targets").isEmpty());
    }
    @Test void selfAttachmentIsSentWithoutTrackingSelfAsEnemy() throws Exception {
        when(player.isValid()).thenReturn(true);
        hud.attachment(player, player, "异常-中毒", 30, 500, System.currentTimeMillis() + 10000, 0, 0);
        var state = send();
        assertTrue(state.getAsJsonArray("targets").isEmpty());
        assertEquals("poison", state.getAsJsonArray("self").get(0).getAsJsonObject().get("id").getAsString());
    }

}
