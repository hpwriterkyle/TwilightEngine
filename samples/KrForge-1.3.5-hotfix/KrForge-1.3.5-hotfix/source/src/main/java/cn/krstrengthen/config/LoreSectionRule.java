package cn.krstrengthen.config;

public final class LoreSectionRule {
    private final String id;
    private final String start;
    private final String end;

    public LoreSectionRule(String id, String start, String end) {
        this.id = id;
        this.start = start;
        this.end = end;
    }

    public boolean isIncomplete() {
        return start == null || start.trim().isEmpty() || end == null || end.trim().isEmpty();
    }

    public String id() {
        return id;
    }

    public String start() {
        return start;
    }

    public String end() {
        return end;
    }
}
