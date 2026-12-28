package cn.kr.skill.service;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.data.PlayerSkillData;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Ghast;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Phantom;
import org.bukkit.entity.Player;
import org.bukkit.entity.Ravager;
import org.bukkit.entity.Shulker;
import org.bukkit.entity.Slime;
import org.bukkit.entity.Vex;
import org.bukkit.entity.Warden;
import org.bukkit.entity.Wither;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scheduler.BukkitTask;

import java.util.Comparator;

public final class AutoAttackService {
    private final KrSkillPlugin plugin;
    private BukkitTask task;

    public AutoAttackService(KrSkillPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    private void tick() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (player.isDead() || player.getGameMode() == GameMode.SPECTATOR) continue;
            PlayerSkillData data = plugin.data().get(player.getUniqueId());
            if (!data.autoAttackEnabled()) continue;
            attack(player);
            useConfiguredItem(player, data);
        }
    }

    private void attack(Player player) {
        if (!plugin.weapons().attackReady(player)) return;
        LivingEntity target = player.getNearbyEntities(6.0, 6.0, 6.0).stream()
                .filter(LivingEntity.class::isInstance)
                .map(LivingEntity.class::cast)
                .filter(entity -> entity != player && !entity.isDead()
                        && entity.getLocation().distanceSquared(player.getLocation()) <= 36.0D
                        && isEnemy(entity))
                .min(Comparator.comparingDouble(entity -> entity.getLocation().distanceSquared(player.getLocation())))
                .orElse(null);
        if (target == null) return;
        face(player, target);
        plugin.weapons().autoAttack(player, target);
    }

    private boolean isEnemy(LivingEntity entity) {
        return entity instanceof Animals || entity instanceof IronGolem
                || entity instanceof Monster || entity instanceof Slime || entity instanceof Phantom
                || entity instanceof Shulker || entity instanceof Ghast || entity instanceof EnderDragon
                || entity instanceof Wither || entity instanceof Warden || entity instanceof Ravager
                || entity instanceof Vex;
    }

    private void face(Player player, LivingEntity target) {
        var vector = target.getEyeLocation().toVector().subtract(player.getEyeLocation().toVector());
        double horizontal = Math.sqrt(vector.getX() * vector.getX() + vector.getZ() * vector.getZ());
        float yaw = (float) Math.toDegrees(Math.atan2(-vector.getX(), vector.getZ()));
        float pitch = (float) Math.toDegrees(-Math.atan2(vector.getY(), horizontal));
        player.setRotation(yaw, Math.max(-90.0F, Math.min(90.0F, pitch)));
    }

    private void useConfiguredItem(Player player, PlayerSkillData data) {
        for (int index = 0; index < 2; index++) {
            ItemStack configured = data.autoUseItem(index);
            if (configured == null || configured.getAmount() <= 0) continue;
            boolean ready = "COOLDOWN".equals(data.autoUseCondition(index))
                    ? plugin.weapons().attackReady(player)
                    : player.getHealth() / Math.max(0.1D, player.getMaxHealth()) * 100.0D <= data.autoUseHealthPercent(index);
            if (ready && consume(player, data, index, configured)) return;
        }
    }

    private boolean consume(Player player, PlayerSkillData data, int index, ItemStack item) {
        org.bukkit.plugin.Plugin maker = plugin.getServer().getPluginManager().getPlugin("KrMaker");
        if (maker != null) {
            try {
                var method = maker.getClass().getMethod("autoUse", Player.class, ItemStack.class);
                if (Boolean.TRUE.equals(method.invoke(maker, player, item))) {
                    decrement(data, player, index, item);
                    return true;
                }
            } catch (ReflectiveOperationException ignored) {
                // KrMaker is optional. Vanilla handling remains available.
            }
        }
        Material type = item.getType();
        if (type.isEdible()) {
            if (player.getFoodLevel() >= 20) return false;
            player.setFoodLevel(Math.min(20, player.getFoodLevel() + 4));
        } else if (item.getItemMeta() instanceof PotionMeta potion) {
            for (PotionEffect effect : potion.getCustomEffects()) player.addPotionEffect(effect);
            if (potion.hasBasePotionType()) {
                for (PotionEffect effect : potion.getBasePotionType().getPotionEffects()) player.addPotionEffect(effect);
            }
        } else return false;
        decrement(data, player, index, item);
        return true;
    }

    private void decrement(PlayerSkillData data, Player player, int index, ItemStack item) {
        item.setAmount(item.getAmount() - 1);
        data.autoUseItem(index, item.getAmount() == 0 ? null : item);
        plugin.data().save(player.getUniqueId());
    }
}
