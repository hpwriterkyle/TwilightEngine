package cn.kr.rogue.api;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import java.util.UUID;

/** Compile/test contract inferred from KrSkill's optional integration. Never packaged. */
public interface ProfessionHook {
    record Profession(String id, String name, java.util.List<String> description) {}
    java.util.List<Profession> professions();
    String selected(Player player);
    boolean select(Player player, String id);
    void exportSelected(Player player, ConfigurationSection target);
}
