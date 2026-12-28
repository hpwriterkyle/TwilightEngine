package cn.kr.skill.combat;

import java.util.Locale;
import org.bukkit.util.Vector;

/** Four local directions; lateral input has priority over longitudinal input. */
enum RollDirection {
    FORWARD, BACK, LEFT, RIGHT;
    String key() { return name().toLowerCase(Locale.ROOT); }
    static RollDirection parse(String input) {
        String value = input == null ? "" : input.toLowerCase(Locale.ROOT);
        return switch (value) {
            case "left", "forward_left", "back_left", "a" -> LEFT;
            case "right", "forward_right", "back_right", "d" -> RIGHT;
            case "back", "s" -> BACK;
            default -> FORWARD;
        };
    }
    Vector velocity(float yawDegrees, double horizontal, double vertical) {
        // Ignore pitch, including when the player looks straight up or down.
        double yaw = Math.toRadians(yawDegrees);
        Vector forward = new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
        Vector right = new Vector(-Math.cos(yaw), 0, -Math.sin(yaw));
        Vector direction = switch (this) {
            case FORWARD -> forward;
            case BACK -> forward.multiply(-1);
            case LEFT -> right.multiply(-1);
            case RIGHT -> right;
        };
        return direction.multiply(horizontal).setY(vertical);
    }
}
