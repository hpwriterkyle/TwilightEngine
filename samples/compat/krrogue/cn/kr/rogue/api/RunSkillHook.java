package cn.kr.rogue.api;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import java.util.UUID;

/** Compile/test contract inferred from KrSkill's optional integration. Never packaged. */
public interface RunSkillHook {
    void load(UUID id, UUID instance, ConfigurationSection state, Runnable persist);
    void openMenu(UUID id);
    void openMenu(UUID id, UUID instance, ConfigurationSection state, Runnable persist);
    void save(UUID id, ConfigurationSection state);
    void remove(UUID id);
    void validateClass(ConfigurationSection profile);
    void grantClass(UUID id, ConfigurationSection profile);
}
