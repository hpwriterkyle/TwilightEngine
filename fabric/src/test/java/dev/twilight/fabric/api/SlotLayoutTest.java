package dev.twilight.fabric.api;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class SlotLayoutTest {
    private final SlotLayout slots = new SlotLayout(90).require(10, 2, 3, 40, 42).require(89, 0, 0, 50, 50);

    @Test void requiresCompleteCurrentFrame() {
        slots.begin(48, 48);
        slots.place(89, 18, 3); slots.place(10, 2, 3);
        assertTrue(slots.finish());
        slots.begin(48, 48);
        slots.place(10, 2, 3);
        assertFalse(slots.finish());
        assertThrows(IllegalStateException.class, () -> slots.apply(List.of()));
    }

    @Test void rejectsExtraIndicesAndDuplicatesEvenWithAllRequiredPresent() {
        for (int bad : new int[]{-1, 0, 10, 89, 90, Integer.MAX_VALUE}) {
            slots.begin(48, 48);
            slots.place(10, 2, 3); slots.place(89, 18, 3); slots.place(bad, 1, 26);
            assertFalse(slots.finish());
        }
    }

    @Test void rejectsOverlapAndOutOfBounds() {
        for (int[] point : new int[][]{{1, 3}, {2, 2}, {27, 3}, {2, 30}, {2, 4}, {Integer.MAX_VALUE, 3}}) {
            slots.begin(48, 45);
            slots.place(89, 17, 19); slots.place(10, point[0], point[1]);
            assertFalse(slots.finish());
        }
        slots.begin(48, 45);
        slots.place(10, 2, 3); slots.place(89, 33, 1);
        assertFalse(slots.finish());
    }
}
