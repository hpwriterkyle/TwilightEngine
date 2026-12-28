package cn.kr.skill.combat;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ShieldTierTest {
    @Test void usesMaximumHealthRatherThanCurrentHealth() {
        assertEquals(20, ShieldTier.forDamage(20, 200).cost());
        assertEquals(45, ShieldTier.forDamage(20, 100).cost());
    }
    @Test void rejectsInvalidInputs() {
        assertThrows(IllegalArgumentException.class, () -> ShieldTier.forDamage(Double.NaN, 100));
        assertThrows(IllegalArgumentException.class, () -> ShieldTier.forDamage(1, 0));
    }
}
