package cn.kr.skill.combat;

import cn.kr.skill.KrSkillPlugin;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Logger;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StaminaServiceTest {
    private KrSkillPlugin plugin;
    private Player player;
    private FakeAttributes ap;
    private StaminaService service;
    private AtomicLong clock;
    @BeforeEach void setup() {
        plugin = mock(KrSkillPlugin.class); player = mock(Player.class);
        when(plugin.getConfig()).thenReturn(new YamlConfiguration());
        when(plugin.getLogger()).thenReturn(mock(Logger.class));
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        ap = new FakeAttributes(); clock = new AtomicLong(100_000);
        service = new StaminaService(plugin, ap, clock::get);
    }
    @Test void resolvesPlaceholderIdsWithoutTheDefaultNameConversionThatCausedTheNpe() {
        service.initialize(player);
        assertEquals(100, service.maximum(player)); assertEquals(100, service.current(player));
        assertEquals(List.of("精力上限: 100.0", "精力恢复: 10.0"), ap.sources.get("KrSkill-精力基础"));
        assertEquals(List.of("精力当前: 100.0"), ap.sources.get("永夜-精力当前"));
        assertEquals(3, ap.placeholders.size());
    }
    @Test void existingApEquipmentContributesToMaximumAndRecovery() {
        ap.sources.put("equipment", List.of("精力上限: 50", "精力恢复: 7"));
        assertEquals(150, service.current(player)); assertTrue(service.spend(player, 40, false));
        clock.addAndGet(2000); service.recover(player);
        assertEquals(127, service.current(player));
    }
    @Test void respectsApConfiguredNamesInsteadOfHardCodingChineseNames() {
        ap.placeholders.put("jlmax", "体力上限"); ap.placeholders.put("jlnow", "体力当前"); ap.placeholders.put("jlregen", "体力回复");
        assertEquals(100, service.current(player));
        assertEquals(List.of("体力当前: 100.0"), ap.sources.get("永夜-精力当前"));
        assertTrue(service.spend(player, 40, false)); assertEquals(60, service.current(player));
    }
    @Test void missingRegistrationFailsClosedAndDoesNotSendNullToAP() {
        ap.placeholders.remove("jlmax");
        for (int i = 0; i < 100; i++) { service.initialize(player); assertEquals(0, service.current(player)); service.recover(player); }
        assertFalse(service.spend(player, 40, false)); assertTrue(ap.sources.isEmpty());
        verify(plugin.getLogger(), times(1)).warning(contains("jlmax"));
        clock.addAndGet(30_000); service.initialize(player);
        verify(plugin.getLogger(), times(2)).warning(contains("jlmax"));
        ap.placeholders.put("jlmax", "精力上限");
        assertEquals(100, service.current(player));
    }
    @Test void duplicateScriptNamesCannotMakeCurrentAndMaximumTheSameResource() {
        ap.placeholders.put("jlnow", "精力上限");
        assertEquals(0, service.current(player)); assertFalse(service.spend(player, 20, true));
        assertTrue(ap.sources.isEmpty());
        verify(plugin.getLogger()).warning(contains("重名"));
    }
    @Test void consumesFromTheSameSourceAndWaitsTwoSecondsBeforeRecovery() {
        assertEquals(100, service.current(player)); assertTrue(service.spend(player, 40, false));
        assertEquals(60, service.current(player));
        clock.addAndGet(1999); service.recover(player); assertEquals(60, service.current(player));
        clock.addAndGet(1); service.recover(player); assertEquals(70, service.current(player));
        clock.addAndGet(1000); service.recover(player); assertEquals(80, service.current(player));
        service.write(player, 99); service.recover(player); assertEquals(100, service.current(player));
        assertEquals(2, ap.sources.size());
    }
    @Test void partialShieldCostAndStrictRollCostKeepTheConfirmedRules() {
        service.write(player, 1); assertFalse(service.spend(player, 40, false));
        assertEquals(1, service.current(player)); assertTrue(service.spend(player, 100, true));
        assertEquals(0, service.current(player)); assertFalse(service.spend(player, 20, true));
    }
    @Test void reloadAndReinitializationDoNotRefillExistingCurrentResource() {
        service.write(player, 12); service.reload(); assertEquals(12, service.current(player));
        ap.placeholders.remove("jlregen"); assertEquals(0, service.current(player));
        ap.placeholders.put("jlregen", "精力恢复"); assertEquals(12, service.current(player));
    }
    @Test void deadPlayersDoNotRegenerateAndLiveAPMaximumChangesClampCurrent() {
        service.write(player, 50); when(player.isDead()).thenReturn(true);
        service.recover(player); assertEquals(50, service.current(player));
        when(player.isDead()).thenReturn(false);
        ap.sources.put("debuff", List.of("精力上限: -70"));
        service.recover(player); assertEquals(30, service.current(player));
    }
    private static final class FakeAttributes implements StaminaAttributes {
        final Map<String, String> placeholders = new HashMap<>(Map.of("jlnow", "精力当前", "jlmax", "精力上限", "jlregen", "精力恢复"));
        final Map<String, List<String>> sources = new HashMap<>();
        public Names names(String currentId, String maximumId, String regenerationId) {
            return StaminaAttributes.resolve(placeholders, currentId, maximumId, regenerationId);
        }
        public boolean hasSource(Player player, String source) { return sources.containsKey(source); }
        public double value(Player player, String name) {
            assertNotNull(name);
            return sources.values().stream().flatMap(List::stream).map(line -> line.split(": ", 2))
                .filter(pair -> pair[0].equals(name)).mapToDouble(pair -> Double.parseDouble(pair[1])).sum();
        }
        public void replaceSource(Player player, String source, List<String> attributes) {
            assertTrue(attributes.stream().noneMatch(line -> line.startsWith("null:")));
            sources.put(source, List.copyOf(attributes));
        }
    }
}
