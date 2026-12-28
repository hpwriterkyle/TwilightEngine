package com.github.ginirohikocha.reforge.manager;

import github.saukiya.sxitem.data.random.INode;
import github.saukiya.sxitem.data.random.nodes.MultipleNode;
import github.saukiya.sxitem.data.random.nodes.SingletonNode;
import github.saukiya.tools.base.Tuple;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.regex.Pattern;

final class FormulaCoefficientPolicy {
    private static final Pattern NUMBER = Pattern.compile("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?");

    private FormulaCoefficientPolicy() {
    }

    static void refresh(Map<String, INode> local, Map<String, INode> global, Map<String, String> locks) {
        for (Map.Entry<String, String> entry : locks.entrySet()) {
            String key = entry.getKey();
            if (!key.endsWith("系数") || "强化系数".equals(key)) {
                continue;
            }
            INode node = local.containsKey(key) ? local.get(key) : global.get(key);
            String value = constantNumber(node);
            if (value != null) {
                // l: reads Lock before consulting the current configuration.
                // Replace stale constants, without unlocking per-item rolls.
                entry.setValue(value);
            }
        }
    }

    private static String constantNumber(INode node) {
        if (node instanceof SingletonNode) {
            return numericLiteral(node.get());
        }
        if (!(node instanceof MultipleNode)) {
            return null;
        }
        // SX-Item also accepts a weighted list containing one constant.
        // Inspect every choice rather than sampling a possibly random node.
        try {
            Field field = MultipleNode.class.getDeclaredField("list");
            field.setAccessible(true);
            Object choices = field.get(node);
            if (!(choices instanceof Iterable)) {
                return null;
            }
            String constant = null;
            for (Object choice : (Iterable<?>) choices) {
                if (!(choice instanceof Tuple)) {
                    return null;
                }
                Object raw = ((Tuple<?, ?>) choice).b();
                String value = raw instanceof String ? numericLiteral((String) raw) : null;
                if (value == null || (constant != null && !constant.equals(value))) {
                    return null;
                }
                constant = value;
            }
            return constant;
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    private static String numericLiteral(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return NUMBER.matcher(trimmed).matches() ? trimmed : null;
    }
}
