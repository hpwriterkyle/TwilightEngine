package cn.krstrengthen.service;

public final class LevelRead {
    public enum Status {
        OK,
        MISSING,
        INVALID
    }

    private final Status status;
    private final int level;

    private LevelRead(Status status, int level) {
        this.status = status;
        this.level = level;
    }

    public static LevelRead ok(int level) {
        return new LevelRead(Status.OK, level);
    }

    public static LevelRead missing() {
        return new LevelRead(Status.MISSING, 0);
    }

    public static LevelRead invalid() {
        return new LevelRead(Status.INVALID, 0);
    }

    public Status status() {
        return status;
    }

    public int level() {
        return level;
    }
}
