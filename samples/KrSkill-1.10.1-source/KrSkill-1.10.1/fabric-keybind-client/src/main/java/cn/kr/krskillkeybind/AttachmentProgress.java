package cn.kr.krskillkeybind;

/** Timed, server-reported attachment state; never infers progress from damage. */
final class AttachmentProgress {
    double value, max = 500, fill, visibility;
    long expires, active, cooldown, activeSpan, cooldownSpan;
    boolean present;

    boolean update(double value, double max, long expiresMs, long activeMs, long cooldownMs, long now) {
        if (!Double.isFinite(value) || !Double.isFinite(max) || max <= 0) return false;
        if (active <= now) activeSpan = 0;
        if (cooldown <= now) cooldownSpan = 0;
        this.value = Math.max(0, Math.min(value, max)); this.max = max;
        expires = deadline(now, expiresMs); active = deadline(now, activeMs); cooldown = deadline(now, cooldownMs);
        activeSpan = Math.max(activeSpan, Math.max(0, activeMs));
        cooldownSpan = Math.max(cooldownSpan, Math.max(0, cooldownMs));
        present = true;
        return true;
    }
    private static long deadline(long now, long remaining) {
        remaining = Math.max(0, remaining);
        return now > Long.MAX_VALUE - remaining ? Long.MAX_VALUE : now + remaining;
    }
    boolean hasBuildup(long time) { return value > 0 && expires > time; }
    boolean visible(long time) { return present && (hasBuildup(time) || active > time || cooldown > time); }
    double ratio(long time) {
        if (!present) return 0;
        if (hasBuildup(time)) return value / max;
        if (active > time && activeSpan > 0) return Math.min(1, (double)(active - time) / activeSpan);
        if (cooldown > time && cooldownSpan > 0) return Math.min(1, (double)(cooldown - time) / cooldownSpan);
        return 0;
    }
}
