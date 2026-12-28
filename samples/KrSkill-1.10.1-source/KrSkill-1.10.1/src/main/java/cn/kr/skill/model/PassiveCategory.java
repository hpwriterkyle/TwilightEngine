package cn.kr.skill.model;

public enum PassiveCategory {
    MAIN("主天赋"),
    ASSOCIATE("通用被动"),
    JEWELRY("珠宝天赋"),
    SOUL("精魂天赋"),
    FINAL("终局天赋");

    private final String display;

    PassiveCategory(String display) {
        this.display = display;
    }

    public String display() {
        return display;
    }

    public static PassiveCategory parse(String value) {
        if (value == null) {
            return ASSOCIATE;
        }
        return switch (value.trim().toUpperCase(java.util.Locale.ROOT)) {
            case "MAIN", "PRIMARY" -> MAIN;
            case "JEWELRY", "JEWEL", "Z" -> JEWELRY;
            case "SOUL", "JINGHUN", "S" -> SOUL;
            case "FINAL", "END", "F" -> FINAL;
            case "ASSOCIATE", "COMMON", "GENERAL", "N" -> ASSOCIATE;
            default -> ASSOCIATE;
        };
    }

    public static PassiveCategory forSlot(String slotKey) {
        if (slotKey == null) return ASSOCIATE;
        String normalized = slotKey.toLowerCase(java.util.Locale.ROOT);
        if (normalized.equals("main")) return MAIN;
        if (normalized.startsWith("jewelry-")) return JEWELRY;
        if (normalized.startsWith("soul-")) return SOUL;
        if (normalized.equals("final")) return FINAL;
        return ASSOCIATE;
    }
}
