package cn.kr.skill.model;

import java.util.Locale;
import java.util.Optional;

public enum PassiveTrigger {
    TIMER,
    ATTACK,
    WEAPONS,
    DAMAGE,
    ATTRIBUTE;

    public static Optional<PassiveTrigger> parse(String input) {
        if (input == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(valueOf(input.trim().equalsIgnoreCase("WEAPON") ? "WEAPONS" : input.trim().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }
}
