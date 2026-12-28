package cn.kr.krskillkeybind;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Client-side admission control for skill commands. Dropping excess presses is
 * safer than queueing them: an old queue can still flood a server after the
 * player releases the key.
 */
public final class SkillInputThrottle {
    public static final long SAME_SKILL_COOLDOWN_MS = 150L;
    public static final long GLOBAL_INTERVAL_MS = 80L;
    public static final long BURST_WINDOW_MS = 1000L;
    public static final int MAX_COMMANDS_PER_WINDOW = 10;

    private final Map<String, Long> lastBySkill = new HashMap<>();
    private final Deque<Long> accepted = new ArrayDeque<>();
    private long lastAccepted = Long.MIN_VALUE;

    public boolean allow(String command, long nowMillis) {
        if (command == null || command.isBlank()) return false;
        String key = command.trim().toUpperCase(Locale.ROOT);
        long previous = lastBySkill.getOrDefault(key, Long.MIN_VALUE);
        if (previous != Long.MIN_VALUE && nowMillis < previous + SAME_SKILL_COOLDOWN_MS) return false;
        if (lastAccepted != Long.MIN_VALUE && nowMillis < lastAccepted + GLOBAL_INTERVAL_MS) return false;
        while (!accepted.isEmpty() && accepted.peekFirst() <= nowMillis - BURST_WINDOW_MS) accepted.removeFirst();
        if (accepted.size() >= MAX_COMMANDS_PER_WINDOW) return false;
        lastBySkill.put(key, nowMillis);
        lastAccepted = nowMillis;
        accepted.addLast(nowMillis);
        return true;
    }

    public void reset() {
        lastBySkill.clear();
        accepted.clear();
        lastAccepted = Long.MIN_VALUE;
    }
}
