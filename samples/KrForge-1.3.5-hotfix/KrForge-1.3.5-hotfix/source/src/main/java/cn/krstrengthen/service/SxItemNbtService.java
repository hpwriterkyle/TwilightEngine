package cn.krstrengthen.service;

import github.saukiya.sxitem.nbt.NBTItemWrapper;
import github.saukiya.sxitem.nbt.NBTTagWrapper;
import github.saukiya.sxitem.util.NbtUtil;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.LinkedHashMap;
import java.util.Map;

public final class SxItemNbtService {
    private static final String SX_ITEM_ROOT = "SX-Item";
    private static final String LOCK_GROUP = "Lock";
    /**
     * ChaReforge keeps point-gold state in the SX-Item Lock compound. These
     * keys must survive an SX-Item presentation refresh byte-for-byte: the
     * ember reforge uses them to distinguish existing augmented affixes from
     * normal prefix/suffix locks.
     */
    private static final String[] CHAREFORGE_AUGMENT_KEYS = {
            "ChaReforge_点金次数",
            "ChaReforge_点金前缀",
            "ChaReforge_点金后缀"
    };
    public LevelRead readLockLevel(ItemStack item, String lockKey) {
        if (isEmpty(item)) {
            return LevelRead.missing();
        }
        NBTItemWrapper root = NbtUtil.getInst().getItemTagWrapper(item);
        if (!root.contains(SX_ITEM_ROOT)) {
            return LevelRead.missing();
        }
        NBTTagWrapper sxItem = root.getWrapper(SX_ITEM_ROOT);
        if (sxItem == null || !sxItem.contains(LOCK_GROUP)) {
            return LevelRead.missing();
        }
        NBTTagWrapper lock = sxItem.getWrapper(LOCK_GROUP);
        if (lock == null || !lock.contains(lockKey)) {
            return LevelRead.missing();
        }

        Object value = lock.get(lockKey);
        Integer parsed = parseLevel(value);
        if (parsed == null) {
            String stringValue = lock.getString(lockKey, null);
            parsed = parseLevel(stringValue);
        }
        return parsed == null ? LevelRead.invalid() : LevelRead.ok(parsed);
    }

    public ItemStack writeLockLevel(ItemStack item, String lockKey, int level) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put(lockKey, String.valueOf(level));
        return writeLockData(item, values);
    }

    public ItemStack writeLockData(ItemStack item, Map<String, String> values) {
        ItemStack result = item.clone();
        NBTItemWrapper source = NbtUtil.getInst().getItemTagWrapper(item);
        Object display = source.contains("display") ? source.getNBTBase("display") : null;
        NBTItemWrapper root = NbtUtil.getInst().getItemTagWrapper(result);
        NBTTagWrapper sxItem = root.getWrapper(SX_ITEM_ROOT);
        if (sxItem == null) {
            throw new IllegalStateException("SX-Item compound is missing");
        }
        NBTTagWrapper lock = sxItem.getWrapper(LOCK_GROUP);
        if (lock == null) {
            throw new IllegalStateException("SX-Item Lock compound is missing");
        }
        for (Map.Entry<String, String> entry : values.entrySet()) {
            lock.set(entry.getKey(), entry.getValue());
        }
        if (display != null) {
            root.set("display", display);
        }
        root.save();
        return result;
    }

    public ItemStack writeLockDataPreserving(ItemStack sourceItem, ItemStack targetItem,
                                             Map<String, String> updates) {
        Map<String, String> sourceLocks = readLockData(sourceItem);
        normalizeChaReforgeAugmentData(sourceLocks);
        Map<String, String> values = new LinkedHashMap<>(sourceLocks);
        if (updates != null) {
            values.putAll(updates);
        }

        // Keep this explicit even though readLockData currently returns the
        // complete Lock map. It prevents a future filtered/normalized read
        // path from silently dropping ChaReforge's augment bookkeeping.
        for (String key : CHAREFORGE_AUGMENT_KEYS) {
            if (sourceLocks.containsKey(key)) {
                values.put(key, sourceLocks.get(key));
            }
        }

        ItemStack result = writeLockData(targetItem, values);
        if (!sameChaReforgeAugmentData(sourceLocks, readLockData(result))) {
            // Some SX-Item/NBT wrapper versions cache the compound returned
            // by getWrapper(). A second write against the final stack makes
            // the preservation guarantee observable before the item is put
            // back into the player's inventory.
            result = writeLockData(result, values);
        }
        return result;
    }

    /**
     * Older upgrade results can contain the same point-gold value twice in a
     * single ChaReforge Lock value. Keep the first occurrence in its original
     * order and reconcile the counter with the actual saved values.
     */
    public void normalizeChaReforgeAugmentData(Map<String, String> lockData) {
        if (lockData == null) {
            return;
        }
        int count = 0;
        for (String key : new String[]{"ChaReforge_点金前缀", "ChaReforge_点金后缀"}) {
            String normalized = distinctLockValues(lockData.get(key));
            if (normalized.isEmpty()) {
                lockData.remove(key);
            } else {
                lockData.put(key, normalized);
                count += splitLockValueCount(normalized);
            }
        }
        if (count > 0 || lockData.containsKey("ChaReforge_点金次数")) {
            lockData.put("ChaReforge_点金次数", String.valueOf(count));
        }
    }

    public boolean hasChaReforgeAugmentData(Map<String, String> lockData) {
        if (lockData == null) {
            return false;
        }
        return hasUsableValue(lockData.get("ChaReforge_点金前缀"))
                || hasUsableValue(lockData.get("ChaReforge_点金后缀"));
    }

    public boolean hasLockGroup(ItemStack item) {
        if (isEmpty(item)) {
            return false;
        }
        NBTItemWrapper root = NbtUtil.getInst().getItemTagWrapper(item);
        if (!root.contains(SX_ITEM_ROOT)) {
            return false;
        }
        NBTTagWrapper sxItem = root.getWrapper(SX_ITEM_ROOT);
        return sxItem != null && sxItem.contains(LOCK_GROUP) && sxItem.getWrapper(LOCK_GROUP) != null;
    }

    public Map<String, String> readLockData(ItemStack item) {
        Map<String, String> result = new LinkedHashMap<>();
        if (isEmpty(item)) {
            return result;
        }
        NBTItemWrapper root = NbtUtil.getInst().getItemTagWrapper(item);
        if (!root.contains(SX_ITEM_ROOT)) {
            return result;
        }
        NBTTagWrapper sxItem = root.getWrapper(SX_ITEM_ROOT);
        if (sxItem == null || !sxItem.contains(LOCK_GROUP)) {
            return result;
        }
        NBTTagWrapper lock = sxItem.getWrapper(LOCK_GROUP);
        if (lock == null) {
            return result;
        }
        for (String key : lock.keySet()) {
            String value = lock.getString(key, null);
            if (value == null) {
                Object raw = lock.get(key);
                value = raw == null ? "" : String.valueOf(raw);
            }
            result.put(key, value);
        }
        return result;
    }

    private Integer parseLevel(Object value) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        if (value instanceof String) {
            try {
                return Integer.parseInt(((String) value).trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private boolean sameChaReforgeAugmentData(
            Map<String, String> sourceLocks, Map<String, String> targetLocks
    ) {
        for (String key : CHAREFORGE_AUGMENT_KEYS) {
            if (!java.util.Objects.equals(sourceLocks.get(key), targetLocks.get(key))) {
                return false;
            }
        }
        return true;
    }

    private boolean hasUsableValue(String value) {
        return value != null && !value.trim().isEmpty() && !"空".equals(value.trim());
    }

    private String distinctLockValues(String value) {
        if (!hasUsableValue(value)) {
            return "";
        }
        StringBuilder result = new StringBuilder();
        java.util.LinkedHashSet<String> distinct = new java.util.LinkedHashSet<>();
        for (String part : value.split("\\u001f", -1)) {
            if (hasUsableValue(part) && distinct.add(part)) {
                if (result.length() > 0) {
                    result.append('\u001f');
                }
                result.append(part);
            }
        }
        return result.toString();
    }

    private int splitLockValueCount(String value) {
        if (!hasUsableValue(value)) {
            return 0;
        }
        int count = 0;
        for (String part : value.split("\\u001f", -1)) {
            if (hasUsableValue(part)) {
                count++;
            }
        }
        return count;
    }

    private boolean isEmpty(ItemStack item) {
        return item == null || item.getType() == Material.AIR || item.getAmount() <= 0;
    }
}
