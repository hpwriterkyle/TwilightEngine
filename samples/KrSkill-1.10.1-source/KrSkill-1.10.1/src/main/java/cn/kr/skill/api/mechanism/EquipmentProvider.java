package cn.kr.skill.api.mechanism;
import org.bukkit.entity.Player;
import java.util.Collection;
@FunctionalInterface public interface EquipmentProvider {
    Collection<EquipmentBinding> bindings(Player player);
}
