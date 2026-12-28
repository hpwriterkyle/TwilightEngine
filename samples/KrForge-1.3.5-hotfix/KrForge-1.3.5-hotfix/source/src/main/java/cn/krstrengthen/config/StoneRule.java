package cn.krstrengthen.config;

import java.util.Map;

public final class StoneRule {
    private final String id;
    private final String name;
    private final int minLevel;
    private final int maxLevel;
    private final int raise;
    private final boolean scroll;
    private final String lockKey;
    private final Map<Integer, Double> chances;
    private final Map<Integer, Double> costs;

    public StoneRule(String id, String name, int minLevel, int maxLevel, int raise, boolean scroll,
                     String lockKey,
                     Map<Integer, Double> chances, Map<Integer, Double> costs) {
        this.id = id;
        this.name = name;
        this.minLevel = minLevel;
        this.maxLevel = maxLevel;
        this.raise = raise;
        this.scroll = scroll;
        this.lockKey = lockKey;
        this.chances = chances;
        this.costs = costs;
    }

    public boolean accepts(int level) {
        if (scroll) {
            return level >= minLevel && level < raise;
        }
        return level >= minLevel && level <= maxLevel;
    }

    public double chanceAt(int level) {
        Double chance = chances.get(level);
        return chance == null ? 0.0D : chance;
    }

    public double costAt(int level) {
        Double cost = costs.get(level);
        return cost == null ? 0.0D : Math.max(0.0D, cost);
    }

    public boolean hasChanceAt(int level) { return chances.containsKey(level); }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public int minLevel() {
        return minLevel;
    }

    public int maxLevel() {
        return maxLevel;
    }

    public int raise() {
        return raise;
    }

    public boolean scroll() {
        return scroll;
    }

    public String lockKey() {
        return lockKey;
    }

    public Map<Integer, Double> costs() {
        return costs;
    }
}
