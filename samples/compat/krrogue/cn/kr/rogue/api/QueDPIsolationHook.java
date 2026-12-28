package cn.kr.rogue.api;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import java.util.UUID;

/** Compile/test contract inferred from KrSkill's optional integration. Never packaged. */
public interface QueDPIsolationHook {
    void enter(UUID id, UUID instance);
    void leave(UUID id, UUID instance);
}
