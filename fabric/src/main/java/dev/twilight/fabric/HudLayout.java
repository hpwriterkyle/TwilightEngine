package dev.twilight.fabric;

import dev.vellum.engine.dom.Document;
import dev.vellum.engine.style.Visibility;
import java.util.EnumSet;
import java.util.Locale;

/** Valid for one paint only. A partial or offscreen hotbar must not move any native items. */
public final class HudLayout {
    public enum Part {
        HEALTH, FOOD, ARMOR, HOTBAR, XP;
        final String key = name().toLowerCase(Locale.ROOT);
        final String marker = key + "-track";
    }

    private final EnumSet<Part> ready = EnumSet.noneOf(Part.class);
    private final int[] x = new int[9], y = new int[9];
    private int seen, width, height;
    private boolean invalid;

    void begin(int width, int height) {
        ready.clear();
        this.width = width;
        this.height = height;
        seen = 0;
        invalid = false;
    }

    void place(int index, int left, int top) {
        if (index < 0 || index >= 9 || (seen & (1 << index)) != 0 || left < 0 || top < 0
                || left > width - 16 || top > height - 16) {
            invalid = true;
            return;
        }
        for (int i = 0; i < 9; i++) {
            if ((seen & (1 << i)) != 0 && Math.abs(left - x[i]) < 16 && Math.abs(top - y[i]) < 16) invalid = true;
        }
        seen |= 1 << index;
        x[index] = left;
        y[index] = top;
    }

    void finish(Document doc, EnumSet<Part> visible) {
        if (doc == null || doc.error() != null) return;
        for (Part part : visible) {
            if (part == Part.HOTBAR && (invalid || seen != 0x1ff)) continue;
            var marker = doc.getElementById(part.marker);
            if (marker == null || marker.visibleRect() == null || marker.computedStyle().visibility != Visibility.VISIBLE) continue;
            float alpha = 1;
            for (var e = marker; e != null; e = e.parentElement()) alpha *= e.computedStyle().opacity;
            if (alpha >= 0.5f) ready.add(part);
        }
    }

    public boolean replaces(Part part) { return ready.contains(part); }
    public int x(int index) { return x[index]; }
    public int y(int index) { return y[index]; }
}
