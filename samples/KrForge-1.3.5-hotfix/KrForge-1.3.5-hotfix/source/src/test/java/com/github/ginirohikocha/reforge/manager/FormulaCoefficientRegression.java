package com.github.ginirohikocha.reforge.manager;

import github.saukiya.sxitem.data.expression.ExpressionManager;
import github.saukiya.sxitem.data.expression.impl.CalculatorExpression;
import github.saukiya.sxitem.data.expression.impl.LockStringExpression;
import github.saukiya.sxitem.data.expression.impl.StringRandomExpression;
import github.saukiya.sxitem.data.random.INode;
import github.saukiya.sxitem.data.random.nodes.MultipleNode;
import github.saukiya.sxitem.data.random.nodes.SingletonNode;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class FormulaCoefficientRegression {
    private static final String LIFE = "<c:(4 + <l:基础生命系数> * <l:等级区间> / (<l:等级区间>/100 + 1)) * <l:<l:暗金判断>暗金加成> * <l:<l:强化系数>基数>>";
    private static int checks;

    public static void main(String[] args) {
        ExpressionManager.register(new LockStringExpression(), 'l');
        ExpressionManager.register(new CalculatorExpression(), 'c');
        ExpressionManager.register(new StringRandomExpression(), 's');
        ExpressionManager.register(new StringRandomExpression(true), "s_only");
        formulaAndRolls();
        nodeTypesAndLocalOverrides();
        System.out.println("PASS: " + checks + " checks using SX-Item expressions");
    }

    private static void formulaAndRolls() {
        Map<String, String> locks = new LinkedHashMap<>();
        locks.put("基础生命系数", "2");
        locks.put("等级区间", "50");
        locks.put("强化系数", "1");
        locks.put("品质", "极品");
        locks.put("极品基数", "1.55");
        locks.put("暗金判断", "StatTrak*");
        locks.put("StatTrak*暗金加成", "1.5");
        locks.put("1基数", "1.2");
        locks.put("固定词条roll值", "0.87");
        locks.put("武器_前缀", "Magic: 10" + LockedExpressionHandler.MULTI_VALUE_SEPARATOR + "Fire: 20");
        locks.put("武器_后缀", "Crit: 5");
        locks.put("ChaReforge_点金前缀", "Extra: 3");
        Map<String, String> original = new LinkedHashMap<>(locks);
        Map<String, INode> global = new LinkedHashMap<>();
        global.put("基础生命系数", new SingletonNode("5"));
        global.put("强化系数", new SingletonNode("0"));
        global.put("等级区间", new SingletonNode("10"));
        global.put("极品基数", new SingletonNode("<d:1.5_1.6>"));
        global.put("固定词条roll值", new SingletonNode("<d:0.5_1.5>"));

        equal("127.2", handler(locks).replace(LIFE), "reproduce old coefficient lock");
        for (int i = 0; i < 100; i++) {
            FormulaCoefficientPolicy.refresh(Collections.emptyMap(), global, locks);
            List<String> rendered = handler(locks).replace(List.of(
                    LIFE, "<c:20 * <s:固定词条roll值>>%",
                    "<s_only:武器_前缀>", "<s_only:武器_前缀>", "<s_only:武器_后缀>"));
            equal(List.of("307.2", "17.4%", "Magic: 10", "Fire: 20", "Crit: 5"), rendered,
                    "formula recalculated without rerolling affixes");
            equal("5", locks.get("基础生命系数"), "new coefficient persisted");
            for (Map.Entry<String, String> entry : original.entrySet()) {
                if (!entry.getKey().equals("基础生命系数")) {
                    equal(entry.getValue(), locks.get(entry.getKey()), "preserved " + entry.getKey());
                }
            }
        }
        equal("337.2", handler(locks).replace(LIFE.replace("4 +", "4 + 100/6 +")),
                "changed formula evaluated with saved rolls");
    }

    private static void nodeTypesAndLocalOverrides() {
        Map<String, String> locks = new LinkedHashMap<>();
        Map<String, INode> global = new LinkedHashMap<>();
        Map<String, INode> local = new LinkedHashMap<>();
        for (String key : List.of("基础生命系数", "护甲系数", "伤害系数", "闪避系数", "未知系数", "局部系数")) {
            locks.put(key, "2");
        }
        global.put("基础生命系数", new SingletonNode("5"));
        local.put("基础生命系数", new SingletonNode("7"));
        MultipleNode constant = new MultipleNode();
        constant.add(100D, "6");
        global.put("护甲系数", constant);
        MultipleNode random = new MultipleNode();
        random.add(50D, "3");
        random.add(50D, "9");
        global.put("伤害系数", random);
        global.put("闪避系数", new SingletonNode("<d:3_9>"));
        global.put("局部系数", new SingletonNode("9"));
        local.put("局部系数", new SingletonNode("<i:3_9>"));
        global.put("新配置系数", new SingletonNode("8"));
        FormulaCoefficientPolicy.refresh(local, global, locks);
        equal("7", locks.get("基础生命系数"), "local constant overrides global");
        equal("6", locks.get("护甲系数"), "one-entry weighted constant updated");
        equal("2", locks.get("伤害系数"), "weighted random result preserved");
        equal("2", locks.get("闪避系数"), "decimal random result preserved");
        equal("2", locks.get("未知系数"), "missing configuration preserved");
        equal("2", locks.get("局部系数"), "local random overrides global constant");
        equal(false, locks.containsKey("新配置系数"), "unused constant not injected");
    }

    private static LockedExpressionHandler handler(Map<String, String> locks) {
        return new LockedExpressionHandler(null, Collections.emptyMap(), locks, false);
    }

    private static void equal(Object expected, Object actual, String label) {
        checks++;
        if (!expected.equals(actual)) {
            throw new AssertionError(label + ": expected " + expected + ", got " + actual);
        }
    }
}
