package cn.kr.skill.api.mechanism;
import org.bukkit.entity.*;
import org.bukkit.plugin.Plugin;
import java.util.*;
/** Server main thread only. Obtain from Bukkit ServicesManager, do not shade this API. */
public interface MechanismApi {
    void register(Plugin owner, Collection<MechanismRule> rules, EquipmentProvider equipment);
    void unregister(Plugin owner);
    boolean cast(Player player, String skillId, String mythicSkill, String source, String equipmentId,
                 Set<String> skillTypes, java.util.function.Consumer<io.lumine.mythic.api.skills.SkillMetadata> variables);
    MechanismStateStore states();
    Optional<CastContext> context(UUID castId);
    void hit(CastContext context, LivingEntity target, String hitId);
    void signal(MechanismTrigger trigger, Player player, LivingEntity target, String occurrenceId);
    MechanismDamageEvent prepareDamage(LivingEntity attacker, LivingEntity target, CastContext context, UUID occurrenceId, double damage);
    void settleDamage(LivingEntity attacker, LivingEntity target, CastContext context, UUID occurrenceId, double damage);
    void clearPlayer(UUID playerId);
}
