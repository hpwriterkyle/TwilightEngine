package cn.kr.skill.api.mechanism;
import java.util.*;
public final class SkillTypes {
    private SkillTypes() {}
    public static Set<String> normalize(Collection<String> values) {
        Set<String> result = new LinkedHashSet<>();
        if (values != null) for (String value : values) if (value != null && !value.isBlank()) result.add(value.trim().toLowerCase(Locale.ROOT));
        return Collections.unmodifiableSet(result);
    }
    public static boolean matches(Set<String> filter, Set<String> actual) {
        return filter.isEmpty() || actual.stream().anyMatch(filter::contains);
    }
}
