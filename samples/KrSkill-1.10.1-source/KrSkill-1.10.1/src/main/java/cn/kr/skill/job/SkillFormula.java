package cn.kr.skill.job;

import java.util.function.Function;

/** Arithmetic only: placeholders are numeric operands, never executable source. */
public final class SkillFormula {
    private interface Node { double value(int level, Function<String, Double> placeholders); }
    private final Node root;
    private SkillFormula(Node root) { this.root = root; }
    public static SkillFormula compile(String text) {
        if (text == null || text.isBlank() || text.length() > 4096) throw new IllegalArgumentException("Invalid formula length");
        Parser parser = new Parser(text);
        Node root = parser.expression(0); parser.space();
        if (parser.pos != text.length()) throw parser.error();
        return new SkillFormula(root);
    }
    public double evaluate(int level, Function<String, Double> placeholders) {
        return finite(root.value(level, placeholders));
    }
    private static double finite(double value) {
        if (!Double.isFinite(value)) throw new IllegalArgumentException("Formula result is not finite");
        return value;
    }
    private static final class Parser {
        final String text; int pos;
        Parser(String text) { this.text = text; }
        void space() { while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) pos++; }
        IllegalArgumentException error() { return new IllegalArgumentException("Invalid formula at position " + pos); }
        boolean take(char c) { space(); if (pos < text.length() && text.charAt(pos) == c) { pos++; return true; } return false; }
        Node expression(int depth) {
            Node node = product(depth + 1);
            while (true) {
                if (take('+')) { Node left = node, right = product(depth + 1); node = (l,p) -> finite(left.value(l,p) + right.value(l,p)); }
                else if (take('-')) { Node left = node, right = product(depth + 1); node = (l,p) -> finite(left.value(l,p) - right.value(l,p)); }
                else return node;
            }
        }
        Node product(int depth) {
            Node node = operand(depth + 1);
            while (true) {
                if (take('*')) { Node left = node, right = operand(depth + 1); node = (l,p) -> finite(left.value(l,p) * right.value(l,p)); }
                else if (take('/')) { Node left = node, right = operand(depth + 1); node = (l,p) -> {
                    double divisor = right.value(l,p);
                    if (divisor == 0) throw new IllegalArgumentException("Division by zero");
                    return finite(left.value(l,p) / divisor);
                }; }
                else return node;
            }
        }
        Node operand(int depth) {
            if (depth > 64) throw new IllegalArgumentException("Formula nesting is too deep");
            if (take('+')) return operand(depth + 1);
            if (take('-')) { Node child = operand(depth + 1); return (l,p) -> -child.value(l,p); }
            if (take('(')) { Node child = expression(depth + 1); if (!take(')')) throw error(); return child; }
            space();
            if (text.startsWith("level", pos)) { pos += 5; return (l,p) -> l; }
            if (take('%')) {
                int start = pos - 1, end = text.indexOf('%', pos);
                if (end < pos || end == pos) throw error();
                String token = text.substring(start, end + 1); pos = end + 1;
                return (l,p) -> { Double value = p.apply(token); if (value == null) throw new IllegalArgumentException("Unresolved placeholder: " + token); return finite(value); };
            }
            space(); int start = pos;
            while (pos < text.length() && (Character.isDigit(text.charAt(pos)) || text.charAt(pos) == '.')) pos++;
            if (pos < text.length() && (text.charAt(pos) == 'e' || text.charAt(pos) == 'E')) {
                pos++; if (pos < text.length() && (text.charAt(pos) == '+' || text.charAt(pos) == '-')) pos++;
                while (pos < text.length() && Character.isDigit(text.charAt(pos))) pos++;
            }
            try { double number = finite(Double.parseDouble(text.substring(start, pos))); return (l,p) -> number; }
            catch (NumberFormatException ex) { throw error(); }
        }
    }
}
