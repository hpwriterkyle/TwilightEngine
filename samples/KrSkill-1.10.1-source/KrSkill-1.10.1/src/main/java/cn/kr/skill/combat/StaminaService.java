package cn.kr.skill.combat;

import cn.kr.skill.KrSkillPlugin;
import org.bukkit.entity.Player;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongSupplier;

/** AP owns all numeric resource values; KrSkill only schedules recovery. */
public class StaminaService {
    private static final String BASE_SOURCE = "KrSkill-精力基础";
    private final KrSkillPlugin plugin;
    private final StaminaAttributes attributes;
    private final LongSupplier clock;
    private final Map<UUID, StaminaAttributes.Names> initialized = new HashMap<>();
    private final Map<UUID, Long> lastSpend = new HashMap<>();
    private String lastProblem;
    private long nextWarning;
    public StaminaService(KrSkillPlugin plugin) {
        this(plugin, new AttributePlusStaminaAttributes(), System::currentTimeMillis);
    }
    StaminaService(KrSkillPlugin plugin, StaminaAttributes attributes, LongSupplier clock) {
        this.plugin = plugin; this.attributes = attributes; this.clock = clock;
        // AP's existing resource script owns attribute registration, including reloads.
    }
    private String currentKey() { return plugin.getConfig().getString("stamina.current-attribute", "jlnow"); }
    private String maxKey() { return plugin.getConfig().getString("stamina.max-attribute", "jlmax"); }
    private String regenKey() { return plugin.getConfig().getString("stamina.regen-attribute", "jlregen"); }
    private String source() { return plugin.getConfig().getString("stamina.current-source", "永夜-精力当前"); }
    private StaminaAttributes.Names names() {
        try {
            var names = attributes.names(currentKey(), maxKey(), regenKey());
            lastProblem = null;
            return names;
        } catch (IllegalStateException ex) {
            long now = clock.getAsLong();
            if (!ex.getMessage().equals(lastProblem) || now >= nextWarning) {
                plugin.getLogger().warning(ex.getMessage());
                lastProblem = ex.getMessage(); nextWarning = now + 30_000;
            }
            return null;
        }
    }
    public void initialize(Player player) { prepare(player); }
    private StaminaAttributes.Names prepare(Player player) {
        var names = names();
        if (names == null) { initialized.remove(player.getUniqueId()); return null; }
        if (!names.equals(initialized.get(player.getUniqueId())) || !attributes.hasSource(player, BASE_SOURCE)) {
            double maximum = setting("stamina.base-max", 100);
            double regeneration = setting("stamina.regen-per-second", 10);
            attributes.replaceSource(player, BASE_SOURCE, List.of(names.maximum() + ": " + maximum,
                    names.regeneration() + ": " + regeneration));
            if (!attributes.hasSource(player, source())) write(player, names, read(player, names.maximum()));
            initialized.put(player.getUniqueId(), names);
        }
        return names;
    }
    private double setting(String path, double fallback) {
        double value = plugin.getConfig().getDouble(path, fallback);
        return Double.isFinite(value) ? Math.max(0, value) : fallback;
    }
    private double read(Player player, String name) {
        double value = attributes.value(player, name);
        return Double.isFinite(value) ? Math.max(0, value) : 0;
    }
    public double maximum(Player player) {
        var names = prepare(player); return names == null ? 0 : read(player, names.maximum());
    }
    public double current(Player player) {
        var names = prepare(player);
        return names == null ? 0 : Math.min(read(player, names.maximum()), read(player, names.current()));
    }
    private void write(Player player, StaminaAttributes.Names names, double value) {
        attributes.replaceSource(player, source(), List.of(names.current() + ": " + Math.max(0, value)));
    }
    public void write(Player player, double value) {
        if (!Double.isFinite(value)) throw new IllegalArgumentException("Non-finite stamina");
        var names = prepare(player);
        if (names != null) write(player, names, Math.min(read(player, names.maximum()), value));
    }
    public boolean spend(Player player, int cost, boolean allowPartial) {
        if (cost <= 0) return false;
        var names = prepare(player);
        if (names == null) return false;
        double current = Math.min(read(player, names.maximum()), read(player, names.current()));
        if (current <= 0 || (!allowPartial && current < cost)) return false;
        write(player, names, Math.max(0, current - cost));
        lastSpend.put(player.getUniqueId(), clock.getAsLong());
        return true;
    }
    public void recover(Player player) {
        var names = prepare(player);
        if (names == null) return;
        double maximum = read(player, names.maximum()), raw = read(player, names.current());
        if (raw > maximum) { write(player, names, maximum); return; }
        long delay = Math.max(0, plugin.getConfig().getLong("stamina.regen-delay-ticks", 40)) * 50;
        if (player.isDead() || clock.getAsLong() - lastSpend.getOrDefault(player.getUniqueId(), 0L) < delay) return;
        double next = Math.min(maximum, raw + read(player, names.regeneration()));
        if (next > raw) write(player, names, next);
    }
    public void forget(UUID id) { initialized.remove(id); lastSpend.remove(id); }
    public void reload() { initialized.clear(); lastProblem = null; nextWarning = 0; }
}
