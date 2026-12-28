package cn.kr.skill.service;

import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.ServerInterface;
import io.lumine.mythic.api.MythicPlugin;
import io.lumine.mythic.api.MythicProvider;
import io.lumine.mythic.core.mobs.ActiveMob;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Run with the Maven test classpath; uses the actual supplied MythicMobs jar. */
public final class MythicSummonOwnerCheck {
    public static void main(String[] args) throws Exception {
        NamespacedKey ownerKey = new NamespacedKey("mythicmobs", "owner");
        NamespacedKey parentKey = new NamespacedKey("mythicmobs", "parent");
        Map<NamespacedKey, Object> stored = new HashMap<>();
        PersistentDataContainer pdc = proxy(PersistentDataContainer.class, (p, method, values) -> {
            if (method.getName().equals("get")) return stored.get(values[0]);
            if (method.getName().equals("set")) stored.put((NamespacedKey) values[0], values[2]);
            return null;
        });
        UUID firstId = UUID.randomUUID();
        Player firstOwner = player(firstId);
        Map<UUID, AbstractEntity> owners = new HashMap<>();
        owners.put(firstId, proxy(AbstractEntity.class, (p, method, values) -> switch (method.getName()) {
            case "getUniqueId" -> firstId;
            case "getBukkitEntity" -> firstOwner;
            default -> null;
        }));
        ServerInterface server = proxy(ServerInterface.class, (p, method, values) ->
                method.getName().equals("getEntity") ? owners.get(values[0]) : null);
        MythicProvider.register(proxy(MythicPlugin.class, (p, method, values) ->
                method.getName().equals("getBootstrap") ? server : null));
        Player[] bukkitOwner = {null};
        boolean[] tamed = {false};
        double[] baseHealth = {120.0D};
        double[] health = {47.0D};
        int[] tameCalls = {0};
        AttributeInstance maxHealth = proxy(AttributeInstance.class, (p, method, values) -> {
            return switch (method.getName()) {
                case "getBaseValue", "getValue" -> baseHealth[0];
                case "setBaseValue" -> { baseHealth[0] = (double) values[0]; yield null; }
                default -> null;
            };
        });
        Wolf wolf = proxy(Wolf.class, (p, method, values) -> {
            return switch (method.getName()) {
                case "getAttribute" -> maxHealth;
                case "getHealth" -> health[0];
                case "getMaxHealth" -> baseHealth[0];
                case "setHealth" -> { health[0] = (double) values[0]; yield null; }
                case "isTamed" -> tamed[0];
                case "getOwner" -> bukkitOwner[0];
                case "setOwner" -> {
                    bukkitOwner[0] = (Player) values[0];
                    // Simulate vanilla taming changing a configured wolf's health.
                    baseHealth[0] = 40.0D;
                    health[0] = 40.0D;
                    tameCalls[0]++;
                    yield null;
                }
                case "setTamed" -> { tamed[0] = (boolean) values[0]; yield null; }
                default -> null;
            };
        });
        AbstractEntity entity = proxy(AbstractEntity.class, (p, method, values) -> switch (method.getName()) {
            case "getBukkitEntity" -> wolf;
            case "getDataContainer" -> pdc;
            default -> null;
        });
        ActiveMob mob = new ActiveMob();
        mob.setEntity(entity);
        MythicSummonOwner bridge = new MythicSummonOwner(ownerKey, parentKey);
        bridge.bind(mob, firstOwner);
        check(firstId.equals(mob.getOwnerUUID().get()), "MythicMobs owner UUID");
        check(firstId.equals(mob.getParentUUID().get()), "MythicMobs parent UUID");
        check(mob.getCachedOwner() != null && mob.getCachedParent() != null, "transient caches");
        check(mob.getOwner().get().getUniqueId().equals(firstId), "@owner resolves player");
        check(mob.getParent().get().getUniqueId().equals(firstId), "@parent resolves player");
        check(firstId.toString().equals(pdc.get(ownerKey, PersistentDataType.STRING)), "persistent owner");
        check(firstId.toString().equals(stored.get(parentKey)), "persistent parent");
        check(bukkitOwner[0] == firstOwner && tamed[0], "Bukkit wolf owner");
        check(baseHealth[0] == 120.0D && health[0] == 47.0D, "configured health preserved after taming");

        Object cached = mob.getCachedOwner();
        health[0] = 19.0D;
        bridge.bind(mob, firstOwner);
        check(tameCalls[0] == 1 && health[0] == 19.0D, "periodic reconciliation must not retame or heal");
        check(mob.getCachedOwner() == cached, "unchanged owner cache reused");

        UUID nextId = UUID.randomUUID();
        bridge.bind(mob, player(nextId));
        check(nextId.equals(mob.getOwnerUUID().get()) && nextId.equals(mob.getParentUUID().get()), "owner replacement");
        check(nextId.toString().equals(stored.get(ownerKey)), "persistent owner replacement");
        check(mob.getCachedOwner() != cached, "cached owner replaced");
        check(baseHealth[0] == 120.0D && health[0] == 19.0D, "health preserved when changing owner");
        System.out.println("PASS: owner/parent UUID, caches, PDC, wolf taming, health preservation and reconciliation");
    }

    private static Player player(UUID id) {
        return proxy(Player.class, (p, method, args) -> method.getName().equals("getUniqueId") ? id : null);
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }
}
