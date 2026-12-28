package cn.kr.skill.combat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.junit.jupiter.api.Assertions.*;

class RollDirectionTest {
    @ParameterizedTest @CsvSource({"forward,FORWARD", "back,BACK", "left,LEFT", "right,RIGHT",
        "forward_left,LEFT", "back_left,LEFT", "forward_right,RIGHT", "back_right,RIGHT"})
    void lateralDirectionWinsForCombinedInput(String input, RollDirection expected) {
        assertEquals(expected, RollDirection.parse(input));
    }
    @ParameterizedTest @CsvSource({"FORWARD,0,0,1", "BACK,0,0,-1", "LEFT,0,1,0", "RIGHT,0,-1,0",
        "FORWARD,90,-1,0", "BACK,90,1,0", "LEFT,90,0,1", "RIGHT,90,0,-1"})
    void vectorsAreRelativeToPlayerYaw(RollDirection direction, float yaw, double x, double z) {
        var velocity = direction.velocity(yaw, 1.0, 0.25);
        assertEquals(x, velocity.getX(), 0.000001);
        assertEquals(z, velocity.getZ(), 0.000001);
        assertEquals(0.25, velocity.getY(), 0.000001);
    }
    @Test void horizontalAndVerticalParametersAreIndependent() {
        var velocity = RollDirection.LEFT.velocity(40, 1.7, -0.2);
        assertEquals(1.7, Math.hypot(velocity.getX(), velocity.getZ()), 0.000001);
        assertEquals(-0.2, velocity.getY());
    }
}
