package dev.twilight.fabric.api;

import dev.twilight.fabric.mixin.SlotPositionAccessor;
import net.minecraft.world.inventory.Slot;
import java.util.Arrays;
import java.util.List;

/** Explicit allowlist of native slots and their permitted regions in document coordinates. */
public final class SlotLayout {
    private record Region(int x, int y, int width, int height) {
        boolean contains(int left, int top) {
            return left >= x && top >= y && left - x <= width - 16 && top - y <= height - 16;
        }
    }
    private final Region[] regions;
    private final int[] xs, ys, placed;
    private int expected, count, width, height;
    private boolean invalid, committed;

    public SlotLayout(int slotCount) {
        if (slotCount < 1 || slotCount > 4096) throw new IllegalArgumentException("Invalid slot count");
        regions = new Region[slotCount];
        xs = new int[slotCount]; ys = new int[slotCount]; placed = new int[slotCount];
    }

    /** Every required index must occur exactly once, with its entire 16x16 item inside this region. */
    public SlotLayout require(int id, int x, int y, int width, int height) {
        if (id < 0 || id >= regions.length || regions[id] != null || x < 0 || y < 0 || width < 16 || height < 16)
            throw new IllegalArgumentException("Invalid slot region: " + id);
        regions[id] = new Region(x, y, width, height);
        expected++;
        committed = false;
        return this;
    }

    void begin(int width, int height) {
        this.width = width; this.height = height;
        count = 0;
        invalid = committed = false;
        Arrays.fill(xs, -1);
    }

    void place(int id, int x, int y) {
        if (invalid) return;
        if (id < 0 || id >= regions.length || regions[id] == null || xs[id] >= 0
                || x > width - 16 || y > height - 16 || !regions[id].contains(x, y)) {
            invalid = true;
            return;
        }
        for (int i = 0; i < count; i++) {
            int other = placed[i];
            if (Math.abs(xs[other] - x) < 16 && Math.abs(ys[other] - y) < 16) {
                invalid = true;
                return;
            }
        }
        xs[id] = x; ys[id] = y; placed[count++] = id;
    }

    boolean finish() { return committed = !invalid && expected > 0 && count == expected; }

    /** Only a complete frame can move slots. Other indices are left to the container owner. */
    public void apply(List<? extends Slot> slots) {
        if (!committed || slots.size() != regions.length) throw new IllegalStateException("Invalid slot frame");
        committed = false;
        for (int i = 0; i < count; i++) {
            int id = placed[i];
            move(slots.get(id), xs[id], ys[id]);
        }
    }

    /** Local coordinates only. Does not alter the menu, stack, server index or click handling. */
    public static void move(Slot slot, int x, int y) {
        var pos = (SlotPositionAccessor) slot;
        pos.twilightX(x);
        pos.twilightY(y);
    }
}
