package cn.kr.skill.model;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public enum SkillTrigger {
    LEFT("左键", false),
    RIGHT("右键", false),
    SHIFT_LEFT("shift左键", false),
    SHIFT_RIGHT("shift右键", false),
    SWITCH_F("切换副手键F", false),
    R("R", true),
    T("T", true),
    G("G", true),
    H("H", true),
    V("V", true),
    Q("Q", true),
    F("F", true);

    private final String display;
    private final boolean custom;

    SkillTrigger(String display, boolean custom) {
        this.display = display;
        this.custom = custom;
    }

    public String display() {
        return display;
    }

    public boolean isBindable() { return custom; }
    public static List<SkillTrigger> loadoutSlots() { return List.of(R, T, G, H, V, Q, F); }
    public boolean isCustom() {
        return custom;
    }

    public static List<SkillTrigger> vanillaTriggers() {
        return List.of();
    }

    public static List<SkillTrigger> customTriggers() {
        return Arrays.stream(values()).filter(SkillTrigger::isCustom).toList();
    }

    public static Optional<SkillTrigger> parse(String input) {
        if (input == null) {
            return Optional.empty();
        }
        String normalized = input.trim().toUpperCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(trigger -> trigger.name().equals(normalized))
                .findFirst();
    }
}
