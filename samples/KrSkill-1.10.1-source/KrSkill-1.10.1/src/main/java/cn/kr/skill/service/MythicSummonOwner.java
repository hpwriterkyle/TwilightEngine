package cn.kr.skill.service;

import io.lumine.mythic.api.adapters.AbstractTransientEntity;
import io.lumine.mythic.bukkit.utils.serialize.Optl;
import io.lumine.mythic.core.mobs.ActiveMob;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.lang.reflect.Field;
import java.util.UUID;

/** Compatibility bridge for MythicMobs 5.13's wolf owner setter on Bukkit 1.21.1. */
final class MythicSummonOwner {
    private final Field ownerUuid = field("ownerUUID");
    private final Field cachedOwner = field("cachedOwner");
    private final Field parentUuid = field("parentUUID");
    private final Field cachedParent = field("cachedParent");
    private final Attribute maxHealth = maxHealthAttribute();
    private final NamespacedKey ownerKey;
    private final NamespacedKey parentKey;

    MythicSummonOwner(NamespacedKey ownerKey, NamespacedKey parentKey) {
        this.ownerKey = ownerKey;
        this.parentKey = parentKey;
    }

    void bind(ActiveMob mob, Player player) throws IllegalAccessException {
        UUID id = player.getUniqueId();
        // The public setter writes these fields and PDC, then accesses
        // Attribute.MAX_HEALTH for wolves. Avoid that incompatible branch.
        if (!id.equals(mob.getOwnerUUID().orElse(null)) || mob.getCachedOwner() == null) {
            ownerUuid.set(mob, Optl.of(id));
            cachedOwner.set(mob, new AbstractTransientEntity(id));
        }
        // The summoning player is also @parent. Players have no ActiveMob
        // children registry, so no addChild entry is needed here.
        if (!id.equals(mob.getParentUUID().orElse(null)) || mob.getCachedParent() == null) {
            parentUuid.set(mob, Optl.of(id));
            cachedParent.set(mob, new AbstractTransientEntity(id));
        }
        PersistentDataContainer pdc = mob.getEntity().getDataContainer();
        String serialized = id.toString();
        if (!serialized.equals(pdc.get(ownerKey, PersistentDataType.STRING))) {
            pdc.set(ownerKey, PersistentDataType.STRING, serialized);
        }
        if (!serialized.equals(pdc.get(parentKey, PersistentDataType.STRING))) {
            pdc.set(parentKey, PersistentDataType.STRING, serialized);
        }

        Entity entity = mob.getEntity().getBukkitEntity();
        if (entity instanceof Tameable tameable && entity instanceof LivingEntity living
                && (!tameable.isTamed() || tameable.getOwner() == null
                || !id.equals(tameable.getOwner().getUniqueId()))) {
            AttributeInstance healthAttribute = living.getAttribute(maxHealth);
            double baseHealth = healthAttribute == null ? 0.0D : healthAttribute.getBaseValue();
            double health = living.getHealth();
            try {
                tameable.setOwner(player);
                tameable.setTamed(true);
            } finally {
                // Taming wolves can change their maximum health. Preserve the
                // configured MythicMobs base health and their current damage.
                if (healthAttribute != null) healthAttribute.setBaseValue(baseHealth);
                living.setHealth(Math.min(health, living.getMaxHealth()));
            }
        }
    }

    private static Field field(String name) {
        try {
            Field field = ActiveMob.class.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Unsupported MythicMobs owner field: " + name, error);
        }
    }

    private static Attribute maxHealthAttribute() {
        // Resolve once without linking either renamed Bukkit static field.
        for (String name : new String[]{"GENERIC_MAX_HEALTH", "MAX_HEALTH"}) {
            try {
                return (Attribute) Attribute.class.getField(name).get(null);
            } catch (ReflectiveOperationException ignored) {
                // Try the attribute name from the other Bukkit API version.
            }
        }
        throw new IllegalStateException("Bukkit maximum health attribute is unavailable");
    }
}
