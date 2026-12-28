package cn.kr.skill.api.mechanism;
import java.util.*;
/** Immutable identity of one cast. Tokens capture the equipment active at release. */
public record CastContext(UUID castId, UUID playerId, String skillId, String mythicSkill,
        String source, String equipmentId, Set<String> skillTypes, UUID parentCastId,
        boolean secondary, boolean proc, Set<String> equipmentTokens, UUID worldId, long generation) {
    public CastContext { skillTypes = SkillTypes.normalize(skillTypes); equipmentTokens = Set.copyOf(equipmentTokens); }
}
