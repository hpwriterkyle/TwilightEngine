package cn.kr.skill.scroll;

import java.util.Locale;

public enum ScrollTaskType {
    KILL_BOSS,
    ITEM,
    COINS,
    LEVEL;

    public static ScrollTaskType parse(String value) {
        if (value == null) {
            return ITEM;
        }
        return switch (value.trim().toUpperCase(Locale.ROOT)) {
            case "KILL", "BOSS", "KILL_BOSS", "MYTHIC_BOSS" -> KILL_BOSS;
            case "ITEM", "SUBMIT_ITEM" -> ITEM;
            case "COIN", "MONEY", "GOLD", "COINS" -> COINS;
            case "LEVEL", "LV", "LEVEL_UNLOCK" -> LEVEL;
            default -> ITEM;
        };
    }
}
