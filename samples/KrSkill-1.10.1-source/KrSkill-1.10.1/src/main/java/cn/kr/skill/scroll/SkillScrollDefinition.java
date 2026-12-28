package cn.kr.skill.scroll;

import org.bukkit.Material;

import java.util.List;

public record SkillScrollDefinition(String id, String display, Material icon, int requiredLevel,
                                    List<ScrollTask> tasks) {
}
