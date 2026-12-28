package cn.kr.krskillkeybind;

/** Small dependency-free regression run by Gradle check. */
public final class TargetHudLayoutCheck {
    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
    public static void main(String[] args) {
        check(TargetHudLayout.scale(0) == 1f, "Zero distance must not enlarge HUD");
        check(TargetHudLayout.scale(9) == 1f, "Near HUD capped at original size");
        check(TargetHudLayout.scale(36) == 1f, "Six-block reference distance");
        check(TargetHudLayout.extent(144, TargetHudLayout.scale(144)) == 72, "12 blocks: half width");
        check(TargetHudLayout.extent(144, TargetHudLayout.scale(576)) == 36, "24 blocks: quarter width");
        float previous = 1f;
        for (int i = 0; i <= 300; i++) {
            double distance = i / 10.0;
            float scale = TargetHudLayout.scale(distance * distance);
            check(scale > 0 && scale <= previous, "HUD must not grow when walking away: " + distance);
            check(scale <= 1, "HUD must never exceed original size");
            previous = scale;
        }
        check(TargetHudLayout.scale(Double.NaN) == 0, "Invalid distance hidden");
        check(TargetHudLayout.scale(Double.POSITIVE_INFINITY) == 0, "Infinite distance hidden");
        check(TargetHudLayout.scale(-1) == 0, "Negative squared distance hidden");
        check(TargetHudLayout.extent(185, 0.5f) == 93, "Collision width covers scaled drawing");
        check(TargetHudLayout.extent(23, 0.25f) == 6, "Collision height rounds outward");
        check(TargetHudLayout.sideX(80, 100, 148, 500) == 106, "Attachment bar belongs to entity right");
        check(TargetHudLayout.sideX(400, 420, 148, 500) == 246, "Near right edge, move whole bar to left");
        check(TargetHudLayout.sideX(20, 30, 148, 180) >= 4, "Sidebar stays on screen");
        System.out.println("TargetHudLayoutCheck: all distance and layout regressions passed");
    }
}
