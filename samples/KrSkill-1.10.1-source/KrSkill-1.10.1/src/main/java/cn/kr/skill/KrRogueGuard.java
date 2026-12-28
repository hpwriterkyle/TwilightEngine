package cn.kr.skill;
import org.bukkit.entity.Player;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import java.util.*;

/** External profiles stay blocked until the isolated run profile is loaded. */
public final class KrRogueGuard {
    private static final Set<UUID> ACTIVE=new HashSet<>();
    private KrRogueGuard() {}
    public static boolean isolated(Player player){return player.hasMetadata("krrogue-isolated")||player.getPersistentDataContainer().has(new NamespacedKey("krrogue","isolated"),PersistentDataType.BYTE);}
    public static boolean blocked(Player player){return isolated(player)&&!ACTIVE.contains(player.getUniqueId());}
    public static void activate(UUID uuid){ACTIVE.add(uuid);}
    public static void deactivate(UUID uuid){ACTIVE.remove(uuid);}
}
