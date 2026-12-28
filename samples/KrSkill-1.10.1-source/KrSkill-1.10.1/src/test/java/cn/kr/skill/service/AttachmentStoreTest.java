package cn.kr.skill.service;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class AttachmentStoreTest {
    private final UUID target = UUID.randomUUID(), a = UUID.randomUUID(), b = UUID.randomUUID();
    private final AttachmentStore store = new AttachmentStore();
    @Test void independentOwnersUseHighestRatioRatherThanAddingProgress() {
        store.update(target, a, "fire", 400, 500, 11000, 0, 0);
        store.update(target, b, "fire", 450, 750, 11000, 0, 0);
        var rows = store.snapshot(target, 1000);
        assertEquals(1, rows.size()); assertEquals(400D, rows.getFirst().get("value")); assertEquals(500D, rows.getFirst().get("max"));
    }
    @Test void expiresBuildupButRetainsTriggeredLabelAndCooldown() {
        store.update(target, a, "ice", 100, 500, 2000, 6000, 8000);
        var row = store.snapshot(target, 3000).getFirst();
        assertEquals(0D, row.get("value")); assertEquals(5000L, row.get("activeMs")); assertEquals(3000L, row.get("cooldownMs"));
        store.prune(8000); assertTrue(store.snapshot(target, 8000).isEmpty());
    }
    @Test void triggeredResetAndLaterBuildupPreserveExistingLabel() {
        store.update(target, a, "poison", 0, 500, 11000, 7000, 9000);
        store.update(target, a, "poison", 20, 500, 17000, 7000, 0);
        var row = store.snapshot(target, 7500).getFirst();
        assertEquals(20D, row.get("value")); assertEquals(1500L, row.get("activeMs"));
    }
    @Test void distinctTypesHaveStableOrderAndCleanupRemovesOwner() {
        store.update(target, a, "phase", 25, 500, 11000, 0, 0);
        store.update(target, b, "fire", 100, 500, 11000, 0, 0);
        assertEquals(List.of("fire", "phase"), store.snapshot(target, 1000).stream().map(row -> row.get("id")).toList());
        store.remove(a); assertEquals(1, store.snapshot(target, 1000).size()); store.remove(target); assertTrue(store.snapshot(target, 1000).isEmpty());
    }
    @Test void malformedNumbersAndUnknownTypesAreIgnored() {
        store.update(target, a, "fire", Double.NaN, 500, 11000, 0, 0);
        store.update(target, a, "ice", 1, 0, 11000, 0, 0);
        store.update(target, a, "missing", 1, 500, 11000, 0, 0);
        assertTrue(store.snapshot(target, 1000).isEmpty());
    }
    @Test void displayNamesAndColoredAliasesShareCanonicalState() {
        assertTrue(store.update(target, a, "&c元素-火元素伤害", 100, 500, 11000, 0, 0));
        assertTrue(store.update(target, a, "§c火焰", 200, 500, 11000, 0, 0));
        var rows = store.snapshot(target, 1000);
        assertEquals(1, rows.size());
        assertEquals("fire", rows.getFirst().get("id"));
        assertEquals(200D, rows.getFirst().get("value"));
        String[] names = {"火焰", "冰冻", "感电", "毒性", "流血", "以太", "混沌", "虚化"};
        for (int i = 0; i < names.length; i++) assertEquals(AttachmentStore.TYPES.get(i), AttachmentStore.normalizeType(names[i]));
        String[] attributes = {"火焰伤害", "冰冻伤害", "闪电伤害", "中毒伤害", "流血伤害", "以太伤害", "混沌伤害", "虚化伤害"};
        for (int i = 0; i < attributes.length; i++) assertEquals(AttachmentStore.TYPES.get(i), AttachmentStore.normalizeType(attributes[i]));
        assertNull(AttachmentStore.normalizeType(null));
        assertNull(AttachmentStore.normalizeType("unknown"));
    }

}
