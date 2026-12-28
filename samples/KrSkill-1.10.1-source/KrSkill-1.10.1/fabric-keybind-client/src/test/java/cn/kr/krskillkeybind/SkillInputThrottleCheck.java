package cn.kr.krskillkeybind;

/** Dependency-free regression checks for skill command admission control. */
public final class SkillInputThrottleCheck {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        var throttle = new SkillInputThrottle();
        check(throttle.allow("R", 0), "first press is accepted");
        check(!throttle.allow("R", 149), "same skill is debounced");
        check(throttle.allow("R", 150), "same skill is accepted after debounce");
        check(!throttle.allow("T", 200), "global interval applies across skills");
        check(throttle.allow("T", 230), "different skill is accepted after global interval");

        throttle.reset();
        for (int i = 0; i < SkillInputThrottle.MAX_COMMANDS_PER_WINDOW; i++) {
            check(throttle.allow("K" + i, i * SkillInputThrottle.GLOBAL_INTERVAL_MS), "burst item " + i);
        }
        check(!throttle.allow("overflow", 800), "burst limit rejects the overflow");
        check(throttle.allow("after-window", SkillInputThrottle.BURST_WINDOW_MS), "expired burst entry is released");

        throttle.reset();
        check(throttle.allow("r", 100), "command names are case-insensitive");
        check(!throttle.allow("R", 200), "case-insensitive debounce");
        throttle.reset();
        check(!throttle.allow(" ", 0), "blank command is rejected");
        System.out.println("SkillInputThrottleCheck: debounce, global rate and burst limits passed");
    }
}
