package com.github.ginirohikocha.reforge.manager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.Function;

final class GodForgeDustPolicy {
    static final String ACTION = "reroll-god-forge";
    static final String LONG_BOW = "长弓";
    static final String LONG_SWORD = "长剑";
    static final String STAFF = "法杖";
    static final String GOD_LONG_BOW = "神铸长弓";
    static final String GOD_LONG_SWORD = "神铸长剑";
    static final String GOD_STAFF = "神铸法杖";

    private GodForgeDustPolicy() {
    }

    static String detectWeaponType(String normalizedItemText) {
        if (normalizedItemText == null) {
            return null;
        }
        if (normalizedItemText.contains(GOD_LONG_BOW) || normalizedItemText.contains(LONG_BOW)) {
            return LONG_BOW;
        }
        if (normalizedItemText.contains(GOD_LONG_SWORD) || normalizedItemText.contains(LONG_SWORD)) {
            return LONG_SWORD;
        }
        if (normalizedItemText.contains(GOD_STAFF) || normalizedItemText.contains(STAFF)) {
            return STAFF;
        }
        return null;
    }

    static boolean hasPoolToken(String template, String key) {
        if (template == null || key == null) {
            return false;
        }
        return template.contains("<s:" + key + ">")
                || template.contains("<s_only:" + key + ">");
    }

    static String replaceOne(String stored, Function<List<String>, String> source, Random random) {
        List<String> values = split(stored);
        if (values.isEmpty() || source == null) {
            return null;
        }
        List<String> excluded = new ArrayList<String>(values);
        int index = random.nextInt(values.size());
        String oldValue = values.get(index);
        String replacement = source.apply(Collections.unmodifiableList(excluded));
        if (isBlank(replacement) || oldValue.equals(replacement)) {
            return null;
        }
        values.set(index, replacement);
        return join(values);
    }

    static List<String> split(String stored) {
        if (isBlank(stored)) {
            return new ArrayList<String>();
        }
        List<String> values = new ArrayList<String>();
        String separator = LockedExpressionHandler.MULTI_VALUE_SEPARATOR;
        int start = 0;
        int next;
        while ((next = stored.indexOf(separator, start)) >= 0) {
            add(values, stored.substring(start, next));
            start = next + separator.length();
        }
        add(values, stored.substring(start));
        return values;
    }

    static String join(List<String> values) {
        StringBuilder result = new StringBuilder();
        for (String value : values) {
            if (isBlank(value)) {
                continue;
            }
            if (result.length() > 0) {
                result.append(LockedExpressionHandler.MULTI_VALUE_SEPARATOR);
            }
            result.append(value);
        }
        return result.toString();
    }

    private static void add(List<String> values, String value) {
        if (!isBlank(value) && !"空".equals(value.trim())) {
            values.add(value);
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
