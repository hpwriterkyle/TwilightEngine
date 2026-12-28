package com.github.ginirohikocha.reforge.manager;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public final class GodForgeDustRegression {
    private static int checks;

    public static void main(String[] args) {
        detectWeaponTypes();
        rerollOneExistingSlot();
        sOnlyLockPersistence();
        System.out.println("PASS: " + checks + " god-forge dust checks");
    }

    private static void sOnlyLockPersistence() {
        Map<String, String> locks = new LinkedHashMap<>();
        String key = "神铸法杖额外词条池";
        for (String value : Arrays.asList("火焰伤害", "以太伤害", "范围增加", "冷却缩减")) {
            LockedExpressionHandler.appendLockedValue(locks, key, value);
        }
        LockedExpressionHandler.appendLockedValue(locks, key, "火焰伤害");
        equal(4, GodForgeDustPolicy.split(locks.get(key)).size(), "four s_only values persisted");
        equal(Arrays.asList("火焰伤害", "以太伤害", "范围增加", "冷却缩减"),
                GodForgeDustPolicy.split(locks.get(key)), "s_only values stay ordered and unique");
        String rerolled = GodForgeDustPolicy.replaceOne(locks.get(key),
                excluded -> "异常积蓄", new Random(13L));
        equal(4, GodForgeDustPolicy.split(rerolled).size(), "reroll preserves all s_only slots");
    }

    private static void detectWeaponTypes() {
        equal(GodForgeDustPolicy.LONG_BOW,
                GodForgeDustPolicy.detectWeaponType("长弓穿戴主手"), "long bow detection");
        equal(GodForgeDustPolicy.LONG_SWORD,
                GodForgeDustPolicy.detectWeaponType("长剑穿戴主手"), "long sword detection");
        equal(GodForgeDustPolicy.STAFF,
                GodForgeDustPolicy.detectWeaponType("法杖穿戴主手"), "staff detection");
        equal(GodForgeDustPolicy.LONG_BOW,
                GodForgeDustPolicy.detectWeaponType("神铸长弓穿戴主手"), "god-forged long bow detection");
        equal(GodForgeDustPolicy.LONG_SWORD,
                GodForgeDustPolicy.detectWeaponType("神铸长剑穿戴主手"), "god-forged long sword detection");
        equal(GodForgeDustPolicy.STAFF,
                GodForgeDustPolicy.detectWeaponType("神铸法杖穿戴主手"), "god-forged staff detection");
        equal(null, GodForgeDustPolicy.detectWeaponType("匕首穿戴主手"), "unsupported weapon rejected");
        equal(true, GodForgeDustPolicy.hasPoolToken("<s:神铸法杖额外词条池>", "神铸法杖额外词条池"),
                "s token detection");
        equal(true, GodForgeDustPolicy.hasPoolToken("<s_only:神铸法杖额外词条池>", "神铸法杖额外词条池"),
                "s_only token detection");
        equal(true, GodForgeDustPolicy.hasPoolToken("<s_only:传奇盔甲_前缀>", "传奇盔甲_前缀"),
                "armor prefix s_only detection");
        equal(true, GodForgeDustPolicy.hasPoolToken("<s_only:传奇盔甲_后缀>", "传奇盔甲_后缀"),
                "armor suffix s_only detection");
        equal(false, GodForgeDustPolicy.hasPoolToken("<s:其他池>", "神铸法杖额外词条池"),
                "unrelated pool rejected");
    }

    private static void rerollOneExistingSlot() {
        String separator = LockedExpressionHandler.MULTI_VALUE_SEPARATOR;
        String old = "弓词条A" + separator + "弓词条B" + separator + "弓词条C" + separator + "弓词条D";
        String replacement = GodForgeDustPolicy.replaceOne(old, excluded -> {
            if (excluded.size() != 4) {
                throw new AssertionError("source did not receive every existing slot");
            }
            return "弓词条E";
        }, new Random(7L));
        List<String> values = GodForgeDustPolicy.split(replacement);
        equal(4, values.size(), "same number of god-forge slots");
        equal(3, countOldValues(values), "only one slot changed");
        equal(1, count(values, "弓词条E"), "new value inserted once");
        equal(Arrays.asList("弓词条A", "弓词条B", "弓词条C", "弓词条D"),
                GodForgeDustPolicy.split(old), "source lock unchanged");
    }

    private static int countOldValues(List<String> values) {
        int count = 0;
        for (String value : values) {
            if (value.startsWith("弓词条") && !"弓词条E".equals(value)) {
                count++;
            }
        }
        return count;
    }

    private static int count(List<String> values, String expected) {
        int count = 0;
        for (String value : values) {
            if (expected.equals(value)) {
                count++;
            }
        }
        return count;
    }

    private static void equal(Object expected, Object actual, String label) {
        checks++;
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(label + ": expected " + expected + ", got " + actual);
        }
    }
}
