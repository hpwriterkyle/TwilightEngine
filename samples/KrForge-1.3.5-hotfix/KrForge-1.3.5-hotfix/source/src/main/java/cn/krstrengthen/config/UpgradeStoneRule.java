package cn.krstrengthen.config;

public final class UpgradeStoneRule {
    public enum Type {
        ADD,
        SET,
        SET_DOWN,
        HOLY_ADD
    }

    private final String id;
    private final String name;
    private final Type type;
    private final int amount;
    private final int targetLevel;
    private final int maxUses;

    public UpgradeStoneRule(String id, String name, Type type, int amount, int targetLevel, int maxUses) {
        this.id = id;
        this.name = name;
        this.type = type;
        this.amount = amount;
        this.targetLevel = targetLevel;
        this.maxUses = maxUses;
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public Type type() {
        return type;
    }

    public int amount() {
        return amount;
    }

    public int targetLevel() {
        return targetLevel;
    }

    public int maxUses() {
        return maxUses;
    }

    public boolean hasLimit() {
        return type == Type.ADD && maxUses > 0;
    }
}
