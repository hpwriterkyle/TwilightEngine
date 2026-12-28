package cn.kr.skill.model;

public enum SkillSource {
    EQUIPMENT("武器"),
    LEARNED("学习");

    private final String display;

    SkillSource(String display) {
        this.display = display;
    }

    public String display() {
        return display;
    }
}
