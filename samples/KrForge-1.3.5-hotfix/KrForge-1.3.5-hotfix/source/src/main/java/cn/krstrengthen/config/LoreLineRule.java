package cn.krstrengthen.config;

import org.bukkit.ChatColor;

import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

public final class LoreLineRule {
    private final String id;
    private final String contains;
    private final Pattern regex;

    public LoreLineRule(String id, String contains, String regex) {
        this.id = id;
        this.contains = normalize(contains);
        this.regex = compile(regex);
    }

    public boolean isIncomplete() {
        return contains.isEmpty() && regex == null;
    }

    public boolean matches(String line) {
        String normalized = normalize(line);
        if (!contains.isEmpty() && normalized.contains(contains)) {
            return true;
        }
        return regex != null && regex.matcher(normalized).matches();
    }

    public String id() {
        return id;
    }

    private static Pattern compile(String regex) {
        if (regex == null || regex.trim().isEmpty()) {
            return null;
        }
        try {
            return Pattern.compile(normalize(regex));
        } catch (PatternSyntaxException ignored) {
            return null;
        }
    }

    private static String normalize(String value) {
        String stripped = ChatColor.stripColor(value == null ? "" : value.replace('&', ChatColor.COLOR_CHAR));
        return stripped == null ? "" : stripped.replace(" ", "").trim();
    }
}
