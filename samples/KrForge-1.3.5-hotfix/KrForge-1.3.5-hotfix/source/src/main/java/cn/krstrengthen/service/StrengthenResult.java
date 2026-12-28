package cn.krstrengthen.service;

import org.bukkit.inventory.ItemStack;

public final class StrengthenResult {
    public enum Type {
        SUCCESS,
        FAIL,
        ERROR
    }

    private final Type type;
    private final String messageKey;
    private final String detail;
    private final ItemStack equipment;
    private final boolean consumeStone;
    private final boolean consumeLucky;
    private final boolean consumeEco;
    private final double ecoCost;
    private final int level;
    private final double chance;
    private final int minLevel;
    private final int maxLevel;

    private StrengthenResult(Type type, String messageKey, ItemStack equipment, boolean consumeStone,
                             boolean consumeLucky, boolean consumeEco, double ecoCost, int level, double chance, int minLevel, int maxLevel) {
        this(type, messageKey, equipment, consumeStone, consumeLucky, consumeEco, ecoCost, level, chance, minLevel, maxLevel, "");
    }

    private StrengthenResult(Type type, String messageKey, ItemStack equipment, boolean consumeStone,
                             boolean consumeLucky, boolean consumeEco, double ecoCost, int level, double chance,
                             int minLevel, int maxLevel, String detail) {
        this.detail = detail;
        this.type = type;
        this.messageKey = messageKey;
        this.equipment = equipment;
        this.consumeStone = consumeStone;
        this.consumeLucky = consumeLucky;
        this.consumeEco = consumeEco;
        this.ecoCost = ecoCost;
        this.level = level;
        this.chance = chance;
        this.minLevel = minLevel;
        this.maxLevel = maxLevel;
    }

    public static StrengthenResult detailedError(String detail) {
        return new StrengthenResult(Type.ERROR, "quality-route-invalid", null, false, false, false, 0.0D, 0, 0.0D, 0, 0, detail);
    }

    public String detail() { return detail; }

    public static StrengthenResult error(String messageKey) {
        return new StrengthenResult(Type.ERROR, messageKey, null, false, false, false, 0.0D, 0, 0.0D, 0, 0);
    }

    public static StrengthenResult error(String messageKey, double ecoCost, int level, double chance) {
        return new StrengthenResult(Type.ERROR, messageKey, null, false, false, false, ecoCost, level, chance, 0, 0);
    }

    public static StrengthenResult rangeError(int level, int minLevel, int maxLevel) {
        return new StrengthenResult(Type.ERROR, "level-out-of-range", null, false, false, false, 0.0D, level, 0.0D, minLevel, maxLevel);
    }

    public static StrengthenResult success(ItemStack equipment, boolean consumeLucky, boolean consumeEco, double ecoCost, int level, double chance) {
        return success("success", equipment, consumeLucky, consumeEco, ecoCost, level, chance);
    }

    public static StrengthenResult success(String messageKey, ItemStack equipment, boolean consumeLucky,
                                           boolean consumeEco, double ecoCost, int level, double chance) {
        return new StrengthenResult(Type.SUCCESS, messageKey, equipment, true, consumeLucky, consumeEco, ecoCost, level, chance, 0, 0);
    }

    public static StrengthenResult fail(boolean consumeLucky, boolean consumeEco, double ecoCost, int level, double chance) {
        return new StrengthenResult(Type.FAIL, "fail", null, true, consumeLucky, consumeEco, ecoCost, level, chance, 0, 0);
    }

    public Type type() {
        return type;
    }

    public String messageKey() {
        return messageKey;
    }

    public ItemStack equipment() {
        return equipment;
    }

    public boolean consumeStone() {
        return consumeStone;
    }

    public boolean consumeLucky() {
        return consumeLucky;
    }

    public boolean consumeEco() {
        return consumeEco;
    }

    public double ecoCost() {
        return ecoCost;
    }

    public int level() {
        return level;
    }

    public double chance() {
        return chance;
    }

    public int minLevel() {
        return minLevel;
    }

    public int maxLevel() {
        return maxLevel;
    }
}
