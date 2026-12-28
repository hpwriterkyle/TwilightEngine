package cn.krstrengthen.config;

public final class LuckyStoneRule {
    private final String id;
    private final String name;
    private final double bonus;

    public LuckyStoneRule(String id, String name, double bonus) {
        this.id = id;
        this.name = name;
        this.bonus = bonus;
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public double bonus() {
        return bonus;
    }
}
