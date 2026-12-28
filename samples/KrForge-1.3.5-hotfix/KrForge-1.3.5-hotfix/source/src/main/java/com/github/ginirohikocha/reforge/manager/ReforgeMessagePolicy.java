package com.github.ginirohikocha.reforge.manager;

import com.github.ginirohikocha.nbtapi.forge.NBT;
import com.github.ginirohikocha.nbtapi.forge.iface.ReadableNBT;
import com.github.ginirohikocha.reforge.ChaReforge;
import com.github.ginirohikocha.reforge.entity.Reforge;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

public final class ReforgeMessagePolicy {
    private ReforgeMessagePolicy() {
    }

    public static Map<String, String> readLockData(ItemStack item) {
        if (item == null) {
            return new LinkedHashMap<String, String>();
        }
        return NBT.get(item, new Function<com.github.ginirohikocha.nbtapi.forge.iface.ReadableItemNBT, Map<String, String>>() {
            @Override
            public Map<String, String> apply(com.github.ginirohikocha.nbtapi.forge.iface.ReadableItemNBT nbt) {
                Map<String, String> data = new LinkedHashMap<String, String>();
                ReadableNBT sxItem = nbt.getCompound("SX-Item");
                if (sxItem == null) {
                    return data;
                }
                ReadableNBT lock = sxItem.getCompound("Lock");
                if (lock == null) {
                    return data;
                }
                for (String key : lock.getKeys()) {
                    data.put(key, lock.getString(key));
                }
                return data;
            }
        });
    }

    public static void sendChangeMessages(Player player, ItemStack oldItem, ItemStack newItem, Reforge reforge) {
        if (player == null || newItem == null || reforge == null) {
            return;
        }
        Map<String, String> before = readLockData(oldItem);
        Map<String, String> after = readLockData(newItem);
        List<String> keys = affectedKeys(reforge);
        if (keys.isEmpty()) {
            keys = new ArrayList<String>(after.keySet());
        }

        String itemName = itemName(newItem);
        if (itemName == null || itemName.trim().isEmpty()) {
            itemName = reforge.getId();
        }
        String template = lang("reforge-change-result", "§a{item} §f{key} §7{old} §a变为了 §e{value}");

        for (String key : keys) {
            String oldValue = before.get(key);
            String newValue = after.get(key);
            if (newValue == null || Objects.equals(oldValue, newValue)) {
                continue;
            }
            player.sendMessage(template
                    .replace("{item}", itemName == null ? "" : itemName)
                    .replace("{key}", key)
                    .replace("{old}", normalizeValue(oldValue))
                    .replace("{value}", normalizeValue(newValue)));
        }
    }

    private static List<String> affectedKeys(Reforge reforge) {
        List<String> keys = new ArrayList<String>();
        addAll(keys, reforge.getRandom());
        addAll(keys, reforge.getRandomOne());
        addAll(keys, reforge.getUnlockOne());
        if (reforge.getFixedOne() != null) {
            keys.addAll(reforge.getFixedOne().keySet());
        }
        if (reforge.getFixed() != null) {
            keys.addAll(reforge.getFixed().keySet());
        }
        return keys;
    }

    private static void addAll(List<String> keys, List<String> values) {
        if (values != null) {
            keys.addAll(values);
        }
    }

    private static String normalizeValue(String value) {
        return value == null || value.trim().isEmpty() ? "无" : value;
    }

    private static String itemName(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasDisplayName()) {
            return null;
        }
        return ChatColor.translateAlternateColorCodes('&', meta.getDisplayName());
    }

    private static String lang(String key, String fallback) {
        String message = ChaReforge.getLangYaml().getLang(key);
        return message == null || message.startsWith("缺少") ? fallback : message;
    }
}
