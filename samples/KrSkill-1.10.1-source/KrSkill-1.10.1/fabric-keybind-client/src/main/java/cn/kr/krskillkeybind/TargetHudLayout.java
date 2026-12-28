package cn.kr.krskillkeybind;

/** Camera-relative HUD sizing, independent of the Minecraft render thread. */
final class TargetHudLayout {
    private static final double FULL_SIZE_DISTANCE = 6.0;
    private TargetHudLayout() { }
    static float scale(double cameraDistanceSquared) {
        if (!Double.isFinite(cameraDistanceSquared) || cameraDistanceSquared < 0) return 0;
        return (float) Math.min(1.0, FULL_SIZE_DISTANCE / Math.max(FULL_SIZE_DISTANCE, Math.sqrt(cameraDistanceSquared)));
    }
    static int sideX(double entityLeft, double entityRight, int panelWidth, int viewportWidth) {
        int right = (int)Math.ceil(entityRight + 6);
        if (right + panelWidth <= viewportWidth - 4) return Math.max(4, right);
        int left = (int)Math.floor(entityLeft - panelWidth - 6);
        if (left >= 4) return left;
        return Math.max(4, Math.min(viewportWidth - panelWidth - 4, right));
    }
    static int extent(int pixels, float scale) {
        return Math.max(1, (int) Math.ceil(pixels * scale));
    }
}
