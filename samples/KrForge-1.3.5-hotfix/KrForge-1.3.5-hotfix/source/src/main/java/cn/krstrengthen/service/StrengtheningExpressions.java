package cn.krstrengthen.service;

import github.saukiya.sxitem.data.random.INode;
import java.util.*;
import java.util.regex.Pattern;

/** Validate level-dependent SX keys before any random roll, payment or consumption. */
public final class StrengtheningExpressions {
    private StrengtheningExpressions() {}

    public static void validate(String template, String lockKey, int nextLevel,
                                Map<String, INode> local, Map<String, INode> global,
                                Map<String, String> saved) {
        var matcher = Pattern.compile("<l:<l:" + Pattern.quote(lockKey) + ">([^<>]+)>").matcher(template);
        var locks = new LinkedHashMap<>(saved);
        locks.put(lockKey, String.valueOf(nextLevel));
        var handler = new LockedExpressionHandler(null, local, locks);
        Set<String> checked = new HashSet<>();
        while (matcher.find()) {
            String suffix = matcher.group(1);
            String key = nextLevel + suffix;
            if (!checked.add(key)) continue;
            if (!saved.containsKey(key) && !local.containsKey(key) && !global.containsKey(key))
                throw new IllegalArgumentException("缺少 SX-Item 配置「" + key + "」，本次未消耗材料或金币");
            String value = handler.replace("<l:" + key + ">");
            if (value == null || value.contains("<") || value.equals(key))
                throw new IllegalArgumentException("SX-Item 配置「" + key + "」无法解析，本次未消耗材料或金币");
            if (suffix.endsWith("基数")) {
                try { if (!Double.isFinite(Double.parseDouble(value))) throw new NumberFormatException(); }
                catch (NumberFormatException ex) {
                    throw new IllegalArgumentException("SX-Item 配置「" + key + "」不是有效数值，本次未消耗材料或金币");
                }
            }
        }
    }
}
