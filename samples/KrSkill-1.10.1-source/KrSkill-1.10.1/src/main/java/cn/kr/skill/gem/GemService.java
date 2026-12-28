package cn.kr.skill.gem;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.data.PlayerSkillData;
import cn.kr.skill.job.*;
import cn.kr.skill.model.*;
import io.lumine.mythic.api.skills.SkillMetadata;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.serverct.ersha.api.AttributeAPI;
import java.io.*;
import java.util.*;
import java.util.function.*;

/** Actual items are held either in player storage or in this profile, never both. */
public final class GemService implements Listener {
    public static final int SKILL_SOCKETS = 10;
    public record Definition(String job, String id, int minimum, String template, JobDefinition.Ability ability) {}
    private record Snapshot(UUID player, List<String> lore, long expires, Object profile) {}
    private final KrSkillPlugin plugin;
    private final Map<String, Definition> definitions = new LinkedHashMap<>();
    private final Map<String, Definition> rageDefinitions = new LinkedHashMap<>();
    private final Map<String, Definition> defaultDefinitions = new LinkedHashMap<>();
    private final Map<Integer, String> materials = new TreeMap<>();
    private final Map<Integer, String> expansions = new TreeMap<>();
    private final Map<String, Snapshot> snapshots = new HashMap<>();
    private final Map<UUID, String> sources = new HashMap<>();
    private final Map<UUID, List<ItemStack>> attributeItems = new HashMap<>();
    private final Map<UUID, Object> attributeProfiles = new HashMap<>();
    private BukkitTask task;
    private Object registeredDamage;
    private UniqueInscriptionRules uniqueInscriptions = new UniqueInscriptionRules(null);
    public GemService(KrSkillPlugin plugin) { this.plugin = plugin; reload(); }
    public void reload() {
        definitions.clear(); rageDefinitions.clear(); defaultDefinitions.clear(); materials.clear(); expansions.clear(); snapshots.clear();
        var config = plugin.getConfig().getConfigurationSection("gems.materials");
        if (config != null) for (String key : config.getKeys(false)) {
            int level = Integer.parseInt(key); String id = config.getString(key, "");
            if (level < 1 || id.isBlank() || materials.containsValue(id)) throw new IllegalArgumentException("Duplicate/invalid gem material: " + key);
            materials.put(level, id);
        }
        for (int size = 3; size <= 5; size++) {
            String id = plugin.getConfig().getString("gems.expansions." + size, "");
            if (!id.isBlank()) { if (materials.containsValue(id) || expansions.containsValue(id)) throw new IllegalArgumentException("Duplicate gem expansion material: " + id); expansions.put(size, id); }
        }
        uniqueInscriptions = new UniqueInscriptionRules(plugin.getConfig().getConfigurationSection("gems.unique-inscriptions"));
        for (String id : uniqueInscriptions.itemIds()) if (materials.containsValue(id) || expansions.containsValue(id))
            throw new IllegalArgumentException("Unique inscription conflicts with gem material: " + id);
        for (String job : plugin.jobs().ids()) for (boolean rage : new boolean[]{false, true}) {
            if (rage && !plugin.jobs().rageEnabled(job)) continue;
            File file = new File(plugin.getDataFolder(), "job/" + job + (rage ? "/rage-gems.yml" : "/gems.yml"));
            var yaml = YamlConfiguration.loadConfiguration(file).getConfigurationSection("skills");
            if (yaml == null) continue;
            Map<Integer, Integer> counts = new HashMap<>();
            for (String id : yaml.getKeys(false)) try {
                var section = yaml.getConfigurationSection(id);
                int minimum = section.getInt("gem-level", 1);
                if (minimum < 1 || minimum > maximum()) throw new IllegalArgumentException("gem-level out of range");
                if (counts.merge(minimum, 1, Integer::sum) > 4) throw new IllegalArgumentException("At most four skills per gem-level");
                String template = section.getString("sx-item", "");
                if (template.isBlank()) throw new IllegalArgumentException("Missing sx-item");
                (rage ? rageDefinitions : definitions).put(job + ":" + id, new Definition(job, id, minimum, template, plugin.jobs().ability(id, section)));
            } catch (RuntimeException ex) { plugin.getLogger().warning("Invalid " + (rage ? "rage " : "") + "gem skill " + job + "/" + id + ": " + ex.getMessage()); }
        }
        for (String jobId : plugin.jobs().ids()) {
            var job = plugin.jobs().get(jobId).orElse(null); if (job == null) continue;
            for (var ability : defaults(job)) {
                boolean ultimate = job.ultimate() == ability;
                var yaml = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "job/" + jobId + (ultimate ? "/ultimate.yml" : "/active.yml")));
                var section = yaml.getConfigurationSection("skills." + ability.id());
                String template = section == null ? "" : section.getString("sx-item", "");
                var exchange = (ultimate ? rageDefinitions : definitions).get(jobId + ":" + ability.id());
                if (exchange == null) exchange = definitions.get(jobId + ":" + ability.id());
                if (template.isBlank() && exchange != null) template = exchange.template();
                defaultDefinitions.put(defaultRow(jobId, ability.id(), ultimate), new Definition(jobId, ability.id(), 1, template, ability));
            }
        }
    }
    public int maximum() { return plugin.jobs().progression().maximum(); }
    private NamespacedKey key(String name) { return new NamespacedKey(plugin, "gem-" + name); }
    private String text(ItemStack item, String name) { return empty(item) ? "" : item.getItemMeta().getPersistentDataContainer().getOrDefault(key(name), PersistentDataType.STRING, ""); }
    private int number(ItemStack item, String name, int fallback) { return empty(item) ? fallback : item.getItemMeta().getPersistentDataContainer().getOrDefault(key(name), PersistentDataType.INTEGER, fallback); }
    private void text(ItemStack item, String name, String value) { var meta = item.getItemMeta(); meta.getPersistentDataContainer().set(key(name), PersistentDataType.STRING, value); item.setItemMeta(meta); }
    private void setNumber(ItemStack item, String name, int value) { var meta = item.getItemMeta(); meta.getPersistentDataContainer().set(key(name), PersistentDataType.INTEGER, value); item.setItemMeta(meta); }
    private static boolean empty(ItemStack item) { return item == null || (item.getType() == Material.AIR || item.getType() == Material.CAVE_AIR || item.getType() == Material.VOID_AIR) || !item.hasItemMeta(); }
    private PlayerSkillData data(Player p) { return plugin.data().get(p.getUniqueId()); }
    private String job(Player p) { return data(p).jobId(); }
    public boolean hasRageSkills(String job) { return rageDefinitions.values().stream().anyMatch(d -> d.job().equals(job)); }
    public Definition definition(ItemStack item) {
        if (ultimate(item) && !plugin.jobs().rageEnabled(text(item, "job"))) return null;
        String kind = text(item, "default-kind");
        if (kind.equals("active") || kind.equals("ultimate")) return defaultDefinitions.get(defaultRow(text(item, "job"), text(item, "skill"), kind.equals("ultimate")));
        return (text(item, "kind").equals("rage") ? rageDefinitions : definitions).get(text(item, "job") + ":" + text(item, "skill"));
    }
    public boolean ultimate(ItemStack item) { return text(item, "default-kind").equals("ultimate") || text(item, "kind").equals("rage"); }
    public boolean defaultAvailable(Player player, String job, String skill, boolean ultimate) {
        return !data(player).extractedDefaults().contains(defaultRow(job, skill, ultimate));
    }
    public ItemStack item(Player p, String row) { return row.startsWith("d:") ? data(p).defaultGemItems().get(row) : data(p).gemItems().get(row); }
    public String binding(Player p, SkillTrigger trigger) { return data(p).gemBindings().get(job(p) + ":" + trigger.name()); }
    public ItemStack bound(Player p, SkillTrigger trigger) {
        String row = binding(p, trigger);
        return duplicateGemRows(p).contains(row) ? null : item(p, Objects.toString(row, ""));
    }
    private String gemIdentity(String row, ItemStack item) {
        if (empty(item)) return "";
        String skill = text(item, "skill");
        if (skill.isBlank()) { var definition = definition(item); skill = definition == null ? "" : definition.job() + ":" + definition.id(); }
        return skill.toLowerCase(Locale.ROOT) + ":" + ultimate(item);
    }
    private Set<String> equippedGemRows(Player p) {
        Map<SkillTrigger, String> effective = new LinkedHashMap<>(); var playerData = data(p);
        playerData.jobBindings().forEach((trigger, id) -> { if (trigger.isBindable()) effective.put(trigger, defaultRow(job(p), id, plugin.jobs().isRageKey(p, trigger))); });
        playerData.gemBindings().forEach((key, row) -> { if (!key.startsWith(job(p) + ":")) return; SkillTrigger.parse(key.substring(job(p).length() + 1)).ifPresent(trigger -> effective.put(trigger, row)); });
        return new LinkedHashSet<>(effective.values());
    }
    /** Rows after the first equipped row for the same skill are inactive. */
    public Set<String> duplicateGemRows(Player p) {
        Set<String> seen = new HashSet<>(), duplicate = new LinkedHashSet<>();
        for (String row : equippedGemRows(p)) { String identity = gemIdentity(row, item(p, row)); if (identity.isBlank()) continue; if (!seen.add(identity)) duplicate.add(row); }
        return duplicate;
    }
    public boolean isDuplicateBinding(Player p, SkillTrigger trigger) { String row = binding(p, trigger); return row != null && duplicateGemRows(p).contains(row); }
    public List<String> duplicateWarnings(Player p) {
        Set<String> rows = duplicateGemRows(p); if (rows.isEmpty() && data(p).duplicateInscriptions().isEmpty()) return List.of();
        List<String> result = new ArrayList<>(); rows.forEach(row -> result.add("重复技能宝石：" + text(item(p, row), "skill") + "（该宝石不生效）"));
        data(p).duplicateInscriptions().forEach(id -> result.add("重复刻印：" + id + "（重复项不生效）")); return result;
    }
    public int level(ItemStack item) { return number(item, "level", 1); }
    public int slots(ItemStack item) { return Math.max(2, Math.min(5, number(item, "slots", 2))); }
    public static boolean support(ItemStack item) { return !empty(item) && item.getItemMeta().hasLore() && item.getItemMeta().getLore().stream().anyMatch(line -> ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&', line)).contains("辅助宝石")); }
    public ItemStack child(ItemStack item, int index) {
        String value = text(item, "support-" + index); if (value.isEmpty()) return null;
        try (var input = new org.bukkit.util.io.BukkitObjectInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(value)))) { return (ItemStack) input.readObject(); }
        catch (IOException | ClassNotFoundException ex) { throw new IllegalStateException("Invalid saved support gem", ex); }
    }
    void child(ItemStack item, int index, ItemStack child) {
        if (child == null) { var meta = item.getItemMeta(); meta.getPersistentDataContainer().remove(key("support-" + index)); item.setItemMeta(meta); return; }
        try (var bytes = new ByteArrayOutputStream(); var output = new org.bukkit.util.io.BukkitObjectOutputStream(bytes)) { output.writeObject(child); output.flush(); text(item, "support-" + index, Base64.getEncoder().encodeToString(bytes.toByteArray())); }
        catch (IOException ex) { throw new IllegalStateException(ex); }
    }
    private UniqueInscriptionRules.Definition unique(ItemStack item) {
        return empty(item) ? null : uniqueInscriptions.get(mmId(item));
    }
    private boolean rageCore(ItemStack core) {
        return ultimate(core) || text(core, "instance").equals(defaultRow(text(core, "job"), text(core, "skill"), true));
    }
    private String replacement(ItemStack core) {
        if (empty(core)) return "";
        // A legacy/corrupt item with several unique inscriptions has no active replacement.
        String result = ""; int count = 0;
        for (int i = 0; i < slots(core); i++) {
            var inscription = unique(child(core, i));
            if (inscription == null) continue;
            count++;
            result = inscription.replacement(text(core, "job"), text(core, "skill"), rageCore(core));
        }
        return count == 1 ? result : "";
    }
    public String mythicSkill(Player player, String row, String original) {
        var core = item(player, row);
        if (empty(core) || !text(core, "job").equals(job(player))) return original;
        String replacement = replacement(core);
        return replacement.isEmpty() ? original : replacement;
    }
    public void ensureDefaults(Player p) {
        var current = plugin.jobs().current(p); if (current == null) return;
        for (var ability : defaults(current)) {
            String row = defaultRow(current.id(), ability.id(), current.ultimate() == ability);
            if (data(p).extractedDefaults().contains(row)) { data(p).defaultGemItems().remove(row); continue; }
            if (data(p).defaultGemItems().containsKey(row)) continue;
            ItemStack carrier = new ItemStack(ability.material()); var meta = carrier.getItemMeta(); meta.setDisplayName(plugin.color(ability.name())); meta.setLore(ability.lore().stream().map(plugin::color).toList()); if (ability.customModelData() >= 0) meta.setCustomModelData(ability.customModelData()); carrier.setItemMeta(meta);
            text(carrier, "job", current.id()); text(carrier, "skill", ability.id()); text(carrier, "instance", row);
            setNumber(carrier, "level", plugin.jobs().progression().level(data(p), current, ability, current.ultimate() == ability)); setNumber(carrier, "slots", 2);
            data(p).defaultGemItems().put(row, carrier);
        }
    }
    private List<JobDefinition.Ability> defaults(JobDefinition current) { var result = new ArrayList<>(current.active()); if (current.ultimate() != null && plugin.jobs().rageEnabled(current.id())) result.add(current.ultimate()); return result; }
    public static String defaultRow(String job, String skill, boolean ultimate) { return "d:" + job.length() + ":" + job + ":" + (ultimate ? "u:" : "a:") + skill; }
    String mmId(ItemStack item) {
        if (empty(item)) return "";
        try { return io.lumine.mythic.bukkit.MythicBukkit.inst().getItemManager().getMythicTypeFromItem(item); }
        catch (RuntimeException ex) { return ""; }
    }
    ItemStack generate(Definition def, Player player) throws ReflectiveOperationException {
        var type = Class.forName("github.saukiya.sxitem.SXItem"); var manager = type.getMethod("getItemManager").invoke(null);
        return (ItemStack) manager.getClass().getMethod("getItem", String.class, Player.class, Object[].class).invoke(manager, def.template(), player, new Object[0]);
    }
    private int materialLevel(ItemStack item) { String id = mmId(item); return materials.entrySet().stream().filter(e -> e.getValue().equals(id)).mapToInt(Map.Entry::getKey).findFirst().orElse(0); }
    private ItemStack inventory(Player p, int slot) { return slot >= 0 && slot < 36 ? p.getInventory().getItem(slot) : null; }
    private void consume(Player p, int slot) { var stack = inventory(p, slot); if (stack.getAmount() <= 1) p.getInventory().setItem(slot, null); else stack.setAmount(stack.getAmount() - 1); }
    private boolean room(Player p) { return p.getInventory().firstEmpty() >= 0; }
    private void save(Player p) { plugin.data().save(p.getUniqueId()); refreshAttributes(p); }
    public String operate(Player p, String action, String row, int inventorySlot, int socket, int gemLevel, String skillId, String triggerName) {
        if (!Set.of("gem-redeem", "gem-rage-redeem", "gem-equip", "gem-socket-equip", "gem-bind", "gem-remove", "gem-support-remove", "gem-support-insert", "gem-modify", "gem-bag-modify", "gem-unequip").contains(action)) return "未知宝石操作";
        if (!p.hasPermission("krskill.use") || p.isDead() || p.getGameMode() == org.bukkit.GameMode.SPECTATOR || cn.kr.skill.KrRogueGuard.blocked(p)) return "当前无法操作";
        if (plugin.jobs().isCasting(p) || plugin.caster().isCasting(p)) return "施法期间不能修改宝石";
        ensureDefaults(p);
        if (action.equals("gem-unequip")) {
            var trigger = SkillTrigger.parse(triggerName).orElse(null);
            if (trigger == null || !trigger.isBindable()) return "技能槽无效";
            String equipped = binding(p, trigger);
            if (equipped == null) {
                var current = plugin.jobs().current(p); if (current == null) return "技能槽为空";
                String id = data(p).jobBinding(trigger).orElse(null);
                boolean rage = plugin.jobs().isRageKey(p, trigger);
                if (!plugin.jobs().multiMode()) {
                    rage = plugin.jobs().isRageKey(p, trigger) && current.ultimate() != null;
                    boolean active = trigger.name().equalsIgnoreCase(plugin.getConfig().getString("jobs.active-trigger", "R"));
                    if (rage) id = current.ultimate() == null ? null : current.ultimate().id();
                    else if (active) id = data(p).jobActive().isBlank() ? current.active().getFirst().id() : data(p).jobActive();
                }
                if (id == null) return "技能槽为空";
                equipped = defaultRow(current.id(), id, rage);
            }
            return remove(p, equipped);
        }
        if (action.equals("gem-redeem") || action.equals("gem-rage-redeem")) {
            boolean rage = action.equals("gem-rage-redeem");
            var def = (rage ? rageDefinitions : definitions).get(job(p) + ":" + skillId);
            if (def == null || gemLevel < def.minimum() || gemLevel > maximum()) return "宝石等级不符合要求";
            int found = -1; for (int i = 0; i < 36; i++) if (materialLevel(inventory(p, i)) == gemLevel) { found = i; break; }
            if (found < 0) return "缺少选定等级的技能宝石";
            if (!room(p)) return "背包已满";
            try {
                ItemStack output = generate(def, p); if (empty(output)) return "SX-Item 模板生成失败";
                output = output.clone(); output.setAmount(1); text(output, "job", job(p)); text(output, "skill", def.id()); text(output, "kind", rage ? "rage" : "active"); text(output, "instance", UUID.randomUUID().toString()); setNumber(output, "level", gemLevel); setNumber(output, "slots", 2); updateLevelLore(output);
                consume(p, found); p.getInventory().addItem(output); save(p); return "兑换成功";
            } catch (ReflectiveOperationException | LinkageError ex) { plugin.getLogger().warning("SX-Item generation: " + ex); return "SX-Item 不可用或模板错误，材料未消耗"; }
        }
        if (action.equals("gem-equip") || action.equals("gem-socket-equip")) {
            boolean socketOnly = action.equals("gem-socket-equip");
            var occupied = socketItems(p);
            if (occupied.size() >= SKILL_SOCKETS) return "十个技能槽已满";
            if (socketOnly && (socket < 0 || socket >= SKILL_SOCKETS || occupied.values().stream().anyMatch(i -> number(i, "position", -1) == socket))) return "技能槽无效或已被占用";
            ItemStack input = inventory(p, inventorySlot); var def = definition(input);
            if (def == null || input.getAmount() != 1 || level(input) < def.minimum() || level(input) > maximum() || !def.job().equals(job(p))) return "只能装入当前职业的技能物品";
            String instance = text(input, "instance"); if (instance.isEmpty() || data(p).gemItems().containsKey(instance) || data(p).defaultGemItems().containsKey(instance)) return "技能物品标识无效或重复";
            var trigger = SkillTrigger.parse(triggerName).orElse(null); if (!socketOnly && !accepts(p, input, trigger)) return ultimate(input) ? "怒气技能只能装入怒气按键" : "请选择非怒气按键";
            ItemStack stored = input.clone(); stored.setAmount(1); consume(p, inventorySlot); setNumber(stored, "position", socketOnly ? socket : firstFree(occupied)); data(p).gemItems().put(instance, stored); if (!socketOnly) bind(p, instance, trigger); save(p); return "技能已装入";
        }
        if (action.equals("gem-bind")) {
            var trigger = SkillTrigger.parse(triggerName).orElse(null); var target = item(p, row);
            if (empty(target) || row.startsWith("d:") || !text(target, "job").equals(job(p)) || !accepts(p, target, trigger)) return "无法装配到该按键";
            String identity = gemIdentity(row, target);
            if (equippedGemRows(p).stream().filter(existing -> !existing.equals(row))
                    .anyMatch(existing -> gemIdentity(existing, item(p, existing)).equals(identity))) return "该技能已经装配，不能重复装配";
            data(p).gemBindings().entrySet().removeIf(entry -> entry.getValue().equals(row));
            bind(p, row, trigger); save(p); return "按键已更新";
        }
        boolean bag = action.equals("gem-bag-modify");
        ItemStack target = bag ? inventory(p, socket) : item(p, row);
        if (empty(target) || !text(target, "job").equals(job(p)) || (bag && (target.getAmount() != 1 || definition(target) == null))) return "目标技能不存在或职业不匹配";
        if (action.equals("gem-remove")) return remove(p, row);
        if (action.equals("gem-support-remove")) {
            if (socket < 0 || socket >= slots(target)) return "辅助槽无效";
            ItemStack removed = child(target, socket); if (removed == null) return "辅助槽为空";
            if (!room(p)) return "背包已满";
            child(target, socket, null); p.getInventory().addItem(removed); save(p); return "辅助宝石或独特刻印已取回";
        }
        ItemStack material = inventory(p, inventorySlot);
        if (material == null || bag && inventorySlot == socket) return "请选择背包中的材料";
        if (action.equals("gem-support-insert")) {
            if (socket < 0 || socket >= slots(target) || child(target, socket) != null) return "请选择已解锁的空辅助槽";
            var unique = unique(material);
            if (unique != null) {
                if (unique.replacement(text(target, "job"), text(target, "skill"), rageCore(target)).isEmpty()) return "该独特刻印仅可镶嵌到配置允许的技能上";
                for (int i = 0; i < slots(target); i++) if (unique(child(target, i)) != null) return "每颗技能宝石最多镶嵌一个独特刻印";
            } else if (!support(material)) return "请选择辅助宝石或配置过的独特刻印物品";
            ItemStack stored = material.clone(); stored.setAmount(1); child(target, socket, stored); consume(p, inventorySlot); save(p);
            return unique == null ? "辅助宝石已镶嵌" : "独特刻印已镶嵌";
        }
        int level = materialLevel(material);
        if (level > 0) {
            if (level <= level(target) || level > maximum()) return "需要高于当前技能等级且未超过上限的宝石";
            setNumber(target, "level", level); updateLevelLore(target);
            if (row.startsWith("d:") && !bag) {
                var current = plugin.jobs().current(p); for (var ability : defaults(current)) if (defaultRow(current.id(), ability.id(), current.ultimate() == ability).equals(row)) data(p).jobSkillLevels().put(JobProgression.identity(current, ability, current.ultimate() == ability), level);
            }
            consume(p, inventorySlot); if (bag) p.getInventory().setItem(socket, target); save(p); return "技能已升至 " + level + " 级";
        }
        String mm = mmId(material);
        int size = expansions.entrySet().stream().filter(e -> e.getValue().equals(mm)).mapToInt(Map.Entry::getKey).findFirst().orElse(0);
        if (size <= slots(target)) return "材料无效或辅助槽数未增加";
        setNumber(target, "slots", size); consume(p, inventorySlot); if (bag) p.getInventory().setItem(socket, target); save(p); return "辅助槽已扩容至 " + size;
    }
    private boolean accepts(Player player, ItemStack item, SkillTrigger trigger) {
        if (trigger == null || !trigger.isBindable()) return false;
        boolean reserved = plugin.jobs().isRageKey(player, trigger);
        return ultimate(item) ? reserved : !reserved;
    }
    private String remove(Player player, String row) {
        var source = item(player, row);
        if (empty(source) || !text(source, "job").equals(job(player))) return "技能槽为空或职业不匹配";
        if (!room(player)) return "背包已满";
        ItemStack output;
        if (row.startsWith("d:")) {
            var def = defaultDefinitions.get(row);
            if (def == null || def.template().isBlank()) return "请先为此默认技能配置 sx-item（active.yml / ultimate.yml，或同 ID 的 gems.yml）";
            try {
                output = generate(def, player);
                if (empty(output)) return "SX-Item 模板生成失败，技能未取下";
                output = output.clone(); output.setAmount(1);
                text(output, "job", def.job()); text(output, "skill", def.id());
                text(output, "default-kind", row.equals(defaultRow(def.job(), def.id(), true)) ? "ultimate" : "active");
                text(output, "instance", UUID.randomUUID().toString());
                setNumber(output, "level", level(source)); setNumber(output, "slots", slots(source));
                for (int i = 0; i < 5; i++) { String encoded = text(source, "support-" + i); if (!encoded.isEmpty()) text(output, "support-" + i, encoded); }
                updateLevelLore(output);
            } catch (ReflectiveOperationException | LinkageError | RuntimeException ex) {
                plugin.getLogger().warning("Default skill extraction failed: " + ex.getMessage());
                return "SX-Item 不可用或模板错误，技能未取下";
            }
        } else output = source.clone();
        // Check complete capacity before changing ownership. Every output has a unique instance ID.
        var leftovers = player.getInventory().addItem(output);
        if (leftovers != null && !leftovers.isEmpty()) return "背包已满，技能未取下";
        if (row.startsWith("d:")) {
            data(player).extractedDefaults().add(row);
            data(player).defaultGemItems().remove(row);
            var current = plugin.jobs().current(player);
            for (var trigger : new ArrayList<>(data(player).jobBindings().keySet())) {
                String id = data(player).jobBindings().get(trigger);
                if (defaultRow(job(player), id, plugin.jobs().isRageKey(player, trigger)).equals(row)) data(player).jobUnbind(trigger);
            }
            if (current != null && row.equals(defaultRow(current.id(), data(player).jobActive(), false))) data(player).jobActive("");
        } else data(player).gemItems().remove(row);
        data(player).gemBindings().values().removeIf(row::equals);
        save(player); return "技能已取回背包";
    }
    private void bind(Player p, String row, SkillTrigger trigger) {
        data(p).jobUnbind(trigger); for (var source : SkillSource.values()) data(p).unbind(source, trigger);
        data(p).gemBindings().entrySet().removeIf(e -> e.getKey().startsWith(job(p) + ":") && e.getValue().equals(row));
        data(p).gemBindings().put(job(p) + ":" + trigger.name(), row);
    }
    private void updateLevelLore(ItemStack item) { var meta = item.getItemMeta(); var lore = new ArrayList<>(meta.hasLore() ? meta.getLore() : List.<String>of()); lore.removeIf(s -> ChatColor.stripColor(s).startsWith("技能宝石等级: ")); lore.add(ChatColor.GOLD + "技能宝石等级: " + level(item)); meta.setLore(lore); item.setItemMeta(meta); }
    public Map<String, Object> view(ItemStack item) {
        var result = new LinkedHashMap<String, Object>(); result.put("empty", empty(item)); if (empty(item)) return result;
        var meta = item.getItemMeta(); result.put("material", item.getType().name().toLowerCase(Locale.ROOT)); result.put("customModelData", meta.hasCustomModelData() ? meta.getCustomModelData() : -1); result.put("name", meta.hasDisplayName() ? meta.getDisplayName() : item.getType().name()); result.put("lore", meta.hasLore() ? meta.getLore() : List.of()); result.put("count", item.getAmount()); result.put("instance", text(item, "instance")); result.put("level", level(item));
        var unique = unique(item);
        if (unique != null) {
            result.put("uniqueInscription", true);
            var lore = new ArrayList<>(meta.hasLore() ? meta.getLore() : List.<String>of());
            lore.add("§6独特刻印 · 占用一个辅助槽 · 每技能限一个");
            for (var target : unique.targets()) lore.add("§e仅限 " + target.job() + "/" + target.skill() + " (" + target.kind() + ") → " + target.mythicSkill());
            result.put("lore", lore);
        }
        return result;
    }
    // A normal stack without custom metadata is visible, but never becomes a gem or a support.
    private Map<String,Object> inventoryView(ItemStack item) {
        var entry = view(item);
        if (item != null && Boolean.TRUE.equals(entry.get("empty")) && item.getAmount() > 0
                && item.getType() != Material.AIR && item.getType() != Material.CAVE_AIR && item.getType() != Material.VOID_AIR) {
            entry.put("empty", false);
            entry.put("material", item.getType().name().toLowerCase(Locale.ROOT));
            entry.put("name", item.getType().name());
            entry.put("count", item.getAmount());
        }
        return entry;
    }
    private int firstFree(Map<String, ItemStack> items) {
        var used = new HashSet<Integer>(); items.values().forEach(i -> used.add(number(i, "position", -1)));
        int index = 0; while (used.contains(index)) index++; return index;
    }
    private Map<String, ItemStack> socketItems(Player p) {
        var all = new LinkedHashMap<String, ItemStack>();
        data(p).defaultGemItems().forEach((id, item) -> { if (text(item, "job").equals(job(p)) && (!id.equals(defaultRow(job(p),text(item,"skill"),true)) || defaultDefinitions.containsKey(id))) all.put(id, item); });
        data(p).gemItems().forEach((id, item) -> { if (text(item, "job").equals(job(p)) && (!ultimate(item) || plugin.jobs().rageEnabled(job(p)))) all.put(id, item); });
        var assigned = new LinkedHashMap<String, ItemStack>(); var used = new HashSet<Integer>(); boolean changed = false;
        // Keep valid positions, then fill holes for legacy items and newly granted defaults.
        for (var e : all.entrySet()) { int position = number(e.getValue(), "position", -1); if (position >= 0 && position < Math.max(SKILL_SOCKETS, all.size()) && used.add(position)) assigned.put(e.getKey(), e.getValue()); }
        for (var e : all.entrySet()) if (!assigned.containsKey(e.getKey())) { int position = firstFree(assigned); setNumber(e.getValue(), "position", position); assigned.put(e.getKey(), e.getValue()); changed = true; }
        if (changed) plugin.data().save(p.getUniqueId());
        return all;
    }
    private Map<String, Object> description(Definition def, ItemStack item) {
        var entry = new LinkedHashMap<String, Object>(); if (def == null) return view(item);
        var ability = def.ability();entry.put("name", plugin.color(ability.name()));entry.put("lore", ability.lore().stream().map(plugin::color).toList());
        entry.put("material", ability.material().name().toLowerCase(Locale.ROOT));entry.put("customModelData", ability.customModelData());entry.put("level", level(item));
        var lore = new ArrayList<>(ability.lore().stream().map(plugin::color).toList());
        lore.add("§7冷却："+ability.cooldown()+" 秒");lore.add("§b魔力消耗："+ability.manaCost());
        if(ultimate(item) || def == defaultDefinitions.get(defaultRow(def.job(), def.id(), true)))lore.add("§6怒气消耗："+ability.rageCost());
        String replacement = replacement(item);
        if (!replacement.isEmpty()) lore.add("§6独特刻印生效：释放 " + replacement);
        entry.put("lore", lore);return entry;
    }
    public Map<String, Object> state(Player p) {
        ensureDefaults(p); var result = new LinkedHashMap<String, Object>(); var counts = new TreeMap<Integer, Integer>(); var inventory = new ArrayList<Object>();
        for (int i = 0; i < 36; i++) { ItemStack item = inventory(p, i); var entry = inventoryView(item); entry.put("slot", i); entry.put("gemLevel", materialLevel(item)); inventory.add(entry); int level = materialLevel(item); if (level > 0 && level <= maximum()) counts.merge(level, item.getAmount(), Integer::sum); }
        var catalog = new ArrayList<Object>(); var rageCatalog = new ArrayList<Object>();
        for (boolean rage : new boolean[]{false, true}) (rage ? rageDefinitions : definitions).values().stream().filter(d -> d.job().equals(job(p))).sorted(Comparator.comparingInt(Definition::minimum)).forEach(d -> { var entry = new LinkedHashMap<String, Object>(); entry.put("id", d.id()); entry.put("minimum", d.minimum()); entry.put("available", counts.keySet().stream().anyMatch(l -> l >= d.minimum())); entry.put("name", plugin.color(d.ability().name())); entry.put("lore", d.ability().lore().stream().map(plugin::color).toList()); entry.put("material", d.ability().material().name().toLowerCase(Locale.ROOT)); entry.put("customModelData", d.ability().customModelData()); entry.put("ultimate", rage); entry.put("rage", d.ability().rageCost()); (rage ? rageCatalog : catalog).add(entry); });
        var rows = new ArrayList<Object>(); var all = socketItems(p);
        all.forEach((id, item) -> { if (!text(item, "job").equals(job(p))) return; var entry = view(item); entry.put("position", number(item, "position", -1)); entry.put("description", description(id.startsWith("d:") ? defaultDefinitions.get(id) : definition(item), item)); entry.put("row", id); entry.put("skillId", text(item, "skill")); entry.put("fixed", id.startsWith("d:")); entry.put("extractable", !id.startsWith("d:") || defaultDefinitions.containsKey(id) && !defaultDefinitions.get(id).template().isBlank()); entry.put("ultimate", id.equals(defaultRow(job(p), text(item, "skill"), true)) || ultimate(item)); entry.put("slots", slots(item)); var children = new ArrayList<Object>(); for (int i = 0; i < 5; i++) children.add(view(child(item, i))); entry.put("supports", children); var bindings = new ArrayList<String>(); data(p).gemBindings().forEach((k,v) -> { if (v.equals(id) && k.startsWith(job(p) + ":")) bindings.add(k.substring(job(p).length() + 1)); }); if (id.startsWith("d:")) data(p).jobBindings().forEach((k,v) -> { var current = plugin.jobs().current(p); if (defaultRow(job(p), v, plugin.jobs().isRageKey(p, k)).equals(id)) bindings.add(k.name()); }); entry.put("bindings", bindings); rows.add(entry); });
        var socketRows = new ArrayList<Map<String, Object>>();
        for (int index = 0; index < Math.max(SKILL_SOCKETS, rows.size()); index++) { var empty = new LinkedHashMap<String,Object>();empty.put("empty", true);empty.put("position", index);socketRows.add(empty); }
        for (var value : rows) { var entry = (Map<String,Object>) value;socketRows.set(((Number)entry.get("position")).intValue(), entry); }
        result.put("socketRows", socketRows);
        for (var value : inventory) { var entry = (Map<String,Object>) value;var def = definition(inventory(p, ((Number)entry.get("slot")).intValue()));entry.put("skillGem", def != null && def.job().equals(job(p))); }
        result.put("catalog", catalog); result.put("rageCatalog", rageCatalog); result.put("rows", rows); result.put("inventory", inventory); result.put("levels", counts.entrySet().stream().map(e -> Map.of("level", e.getKey(), "count", e.getValue())).toList()); return result;
    }
    public Consumer<SkillMetadata> injector(Player p, String row, Consumer<SkillMetadata> previous) {
        ensureDefaults(p); ItemStack item = item(p, row); var lore = new ArrayList<String>();
        if (!empty(item)) for (int i = 0; i < slots(item); i++) { var child = child(item, i); if (unique(child) == null && support(child)) lore.addAll(child.getItemMeta().getLore()); }
        if (lore.isEmpty()) return previous;
        snapshots.values().removeIf(s -> s.expires() < System.currentTimeMillis());
        if (snapshots.size() >= 16384) throw new IllegalStateException("Support cast snapshot capacity exceeded");
        String token = UUID.randomUUID().toString(); snapshots.put(token, new Snapshot(p.getUniqueId(), List.copyOf(lore), System.currentTimeMillis() + Math.max(1000, plugin.getConfig().getLong("mechanisms.context-lifetime-ticks", 1200) * 50), data(p)));
        return metadata -> { if (previous != null) previous.accept(metadata); metadata.getVariables().putString("kr_gem_cast", token); };
    }
    private record Menu(boolean exchange, boolean rage, int page, String row, int material, int tier, String trigger, Object profile, Map<String,Object> snapshot) implements InventoryHolder { public Inventory getInventory() { return null; } }
    private record PurchaseMenu(Menu origin, String skill, String problem) implements InventoryHolder { public Inventory getInventory(){return null;} }
    public void open(Player p) { openMenu(p, true, false, 0, "", -1, 0, "R"); }
    private void confirmPurchase(Player p, Menu menu, String skill) {
        var def = (menu.rage() ? rageDefinitions : definitions).get(job(p) + ":" + skill); String problem = "";
        if (def == null) problem = "技能配置已变化，请重新选择";
        else if (menu.tier() < def.minimum() || menu.tier() > maximum() || java.util.stream.IntStream.range(0,36).noneMatch(i -> materialLevel(inventory(p,i)) == menu.tier())) problem = "缺少符合所选等级的技能宝石";
        var holder = new PurchaseMenu(menu, skill, problem);
        var inventory = Bukkit.createInventory(holder, 27, problem.isEmpty() ? "是否确认购买技能？" : "无法兑换");
        inventory.setItem(13, menuIcon(problem.isEmpty() ? def.ability().name() + " · 消耗 1 颗 " + menu.tier() + " 级宝石" : problem));
        inventory.setItem(11, menuIcon(problem.isEmpty() ? "确认购买" : "知道了"));
        inventory.setItem(15, menuIcon("返回")); p.openInventory(inventory);
    }
    private void openMenu(Player p, boolean exchange, boolean rage, int page, String row, int material, int tier, String trigger) {
        if (rage && !plugin.jobs().rageAvailable(p)) rage = false;
        var state = state(p); var levels = (List<Map<String,Integer>>) state.get("levels");
        if (tier == 0 && !levels.isEmpty()) tier = levels.getFirst().get("level");
        var menu = new Menu(exchange, rage, Math.max(0,page), row, material, tier, trigger, data(p), state);
        Inventory inv = Bukkit.createInventory(menu, 54, exchange ? (rage ? "怒气技能兑换 · " : "技能宝石兑换 · ") + tier + "级" : "技能与辅助宝石");
        inv.setItem(0, menuIcon("兑换技能")); inv.setItem(1, menuIcon("技能镶嵌")); if (plugin.jobs().rageAvailable(p)) inv.setItem(3, menuIcon("怒气技能兑换"));
        if (plugin.basicAttacks() != null) inv.setItem(2, menuIcon("普攻替换"));
        var entries = (List<Map<String,Object>>) state.get(exchange ? (rage ? "rageCatalog" : "catalog") : "rows");
        if (exchange) {
            var groups = new LinkedHashMap<Integer,List<Map<String,Object>>>(); for (var entry : entries) groups.computeIfAbsent(((Number)entry.get("minimum")).intValue(), ignored -> new ArrayList<>()).add(entry);
            var rows = new ArrayList<>(groups.values());
            for (int i=0;i<4 && page*4+i<rows.size();i++) { var group=rows.get(page*4+i); int start=9+i*9+(9-group.size()*2+1)/2; for(int j=0;j<group.size();j++){var e=group.get(j);ItemStack icon=new ItemStack(Boolean.TRUE.equals(e.get("available"))?Material.valueOf(((String)e.get("material")).toUpperCase(Locale.ROOT)):Material.GRAY_DYE);var meta=icon.getItemMeta();meta.setDisplayName(String.valueOf(e.get("name")));var lore=new ArrayList<>((List<String>)e.get("lore"));lore.add("最低宝石等级: "+e.get("minimum"));lore.add("兑换等级: "+tier);meta.setLore(lore);icon.setItemMeta(meta);text(icon,"menu-skill",String.valueOf(e.get("id")));inv.setItem(start+j*2,icon);}}
        } else for(int i=0;i<4&&page*4+i<entries.size();i++){var entry=entries.get(page*4+i);String id=(String)entry.get("row");ItemStack core=item(p,id).clone();text(core,"menu-row",id);inv.setItem(9+i*9,core);for(int j=0;j<5;j++){ItemStack gem=child(core,j);if(gem==null)gem=menuIcon(j<slots(core)?"空辅助槽（辅助宝石 / 独特刻印）":"锁定辅助槽");else gem=gem.clone();text(gem,"menu-row",id);setNumber(gem,"menu-socket",j);inv.setItem(11+i*9+j,gem);}}
        inv.setItem(45,menuIcon("上一页"));inv.setItem(46,menuIcon("职业与技能"));inv.setItem(47,menuIcon("下一页"));inv.setItem(48,menuIcon("装入选中背包技能 · "+trigger));inv.setItem(49,menuIcon("切换宝石等级 · "+tier));inv.setItem(50,menuIcon("切换按键 · "+trigger));inv.setItem(51,menuIcon("绑定选中技能"));inv.setItem(53,menuIcon(material<0?"点击下方背包选择材料":"选中背包槽 "+material));p.openInventory(inv);
    }
    private ItemStack menuIcon(String name) { var item=new ItemStack(Material.PAPER);var meta=item.getItemMeta();meta.setDisplayName(name);item.setItemMeta(meta);return item; }
    @EventHandler public void click(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player && event.getView().getTopInventory().getHolder() instanceof PurchaseMenu purchase) {
            event.setCancelled(true); var menu = purchase.origin();
            if (menu.profile() != data(player)) { player.closeInventory(); return; }
            int clicked = event.getRawSlot(); if (clicked != 11 && clicked != 15) return;
            if (clicked == 11 && purchase.problem().isEmpty()) {
                if (!menu.snapshot().equals(state(player))) player.sendMessage("信息已变化，请重新确认购买");
                else player.sendMessage(operate(player,menu.rage()?"gem-rage-redeem":"gem-redeem","",-1,-1,menu.tier(),purchase.skill(),menu.trigger()));
            }
            openMenu(player,true,menu.rage(),menu.page(),menu.row(),-1,menu.tier(),menu.trigger()); return;
        }
        if (!(event.getWhoClicked() instanceof Player p) || !(event.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
        event.setCancelled(true); if (menu.profile()!=data(p) || !menu.snapshot().equals(state(p))) { openMenu(p,menu.exchange(),menu.rage(),menu.page(),menu.row(),-1,menu.tier(),menu.trigger());return; }
        if (event.getClickedInventory()==p.getInventory()) { int selected=event.getSlot();if(selected<36) { if(event.isRightClick()&&menu.material()>=0){p.sendMessage(operate(p,"gem-bag-modify","",menu.material(),selected,menu.tier(),"",menu.trigger()));selected=-1;}openMenu(p,menu.exchange(),menu.rage(),menu.page(),menu.row(),selected,menu.tier(),menu.trigger());}return; }
        int slot=event.getRawSlot();String row=menu.row();int material=menu.material(),page=menu.page(),tier=menu.tier();String trigger=menu.trigger();boolean exchange=menu.exchange(),rage=menu.rage();
        if(slot==0){exchange=true;rage=false;page=0;}else if(slot==3 && plugin.jobs().rageAvailable(p)){exchange=true;rage=true;page=0;}else if(slot==1){exchange=false;page=0;}else if(slot==2 && plugin.basicAttacks()!=null){plugin.basicAttacks().open(p);return;}else if(slot==45)page=Math.max(0,page-1);else if(slot==47)page++;else if(slot==46){plugin.jobs().openLegacy(p);return;}else if(slot==49){var levels=(List<Map<String,Integer>>)menu.snapshot().get("levels");for(int i=0;i<levels.size();i++)if(levels.get(i).get("level")==tier){tier=levels.get((i+1)%levels.size()).get("level");break;}}
        else if(slot==50){var keys=SkillTrigger.loadoutSlots();trigger=keys.get((keys.indexOf(SkillTrigger.parse(trigger).orElse(SkillTrigger.R))+1)%keys.size()).name();}
        else if(slot==48){p.sendMessage(operate(p,"gem-equip","",material,-1,tier,"",trigger));material=-1;}
        else if(slot==51){if(row.startsWith("d:")){var current=plugin.jobs().current(p);for(var ability:defaults(current))if(defaultRow(current.id(),ability.id(),current.ultimate()==ability).equals(row))plugin.jobs().bind(p,current.id(),SkillTrigger.parse(trigger).orElse(null),ability.id(),current.ultimate()==ability);}else p.sendMessage(operate(p,"gem-bind",row,-1,-1,tier,"",trigger));}
        else if(slot>=9&&slot<45){ItemStack clicked=event.getCurrentItem();if(clicked!=null){String skill=text(clicked,"menu-skill");if(!skill.isEmpty()){confirmPurchase(p,menu,skill);return;}else if(!text(clicked,"menu-row").isEmpty()){row=text(clicked,"menu-row");int socket=number(clicked,"menu-socket",-1);if(socket>=0){if(material>=0)p.sendMessage(operate(p,"gem-support-insert",row,material,socket,tier,"",trigger));else if(event.isRightClick())p.sendMessage(operate(p,"gem-support-remove",row,-1,socket,tier,"",trigger));}else if(event.isRightClick())p.sendMessage(operate(p,material>=0?"gem-modify":"gem-remove",row,material,-1,tier,"",trigger));material=-1;}}}
        openMenu(p,exchange,rage,page,row,material,tier,trigger);
    }
    @EventHandler public void drag(InventoryDragEvent event) { if(event.getView().getTopInventory().getHolder() instanceof Menu || event.getView().getTopInventory().getHolder() instanceof PurchaseMenu)event.setCancelled(true); }
    public void start() { plugin.getServer().getPluginManager().registerEvents(this, plugin); task = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> { connectDamage(); snapshots.values().removeIf(s -> s.expires() < System.currentTimeMillis()); for (Player p : Bukkit.getOnlinePlayers()) refreshAttributes(p); }, 1, 20); }
    public List<String> supportLore(SkillMetadata metadata, LivingEntity caster) {
        if (!metadata.getVariables().has("kr_gem_cast")) return List.of();
        var snapshot = snapshots.get(metadata.getVariables().getString("kr_gem_cast"));
        return snapshot != null && snapshot.expires() >= System.currentTimeMillis() && snapshot.player().equals(caster.getUniqueId()) && snapshot.profile() == plugin.data().get(caster.getUniqueId()) ? snapshot.lore() : List.of();
    }
    private void connectDamage() {
        var damage = Bukkit.getPluginManager().getPlugin("KrDamageAP"); if (damage == null || damage == registeredDamage || !damage.isEnabled()) return;
        try {
            BiFunction<SkillMetadata, LivingEntity, List<String>> provider = this::supportLore;
            damage.getClass().getMethod("setSupportProvider", BiFunction.class).invoke(damage, provider); registeredDamage = damage;
        } catch (ReflectiveOperationException ex) { if (registeredDamage != damage) plugin.getLogger().warning("KrDamageAP must be updated for support gems: " + ex.getMessage()); registeredDamage = damage; }
    }
    public void refreshAttributes(Player p) {
        if (!Bukkit.getPluginManager().isPluginEnabled("AttributePlus")) return;
        String source = "KrSkill-GemItems";
        Set<String> seenGemAttributes = new HashSet<>();
        List<ItemStack> items = cn.kr.skill.KrRogueGuard.blocked(p) ? List.of() : data(p).gemItems().values().stream()
                .filter(i -> text(i, "job").equals(job(p)) && definition(i) != null)
                .filter(i -> seenGemAttributes.add(gemIdentity(text(i, "instance"), i)))
                .map(ItemStack::clone).toList();
        if (attributeProfiles.get(p.getUniqueId()) == data(p) && items.equals(attributeItems.get(p.getUniqueId()))) return;
        var live = AttributeAPI.getAttrData(p); AttributeAPI.takeSourceAttribute(live, source);
        if (!items.isEmpty()) AttributeAPI.addSourceAttributeFromItems(live, source, items);
        AttributeAPI.updateAttribute(p);
        sources.put(p.getUniqueId(), source); attributeItems.put(p.getUniqueId(), items); attributeProfiles.put(p.getUniqueId(), data(p));
    }

    public void profileChanged(UUID id) { snapshots.values().removeIf(s -> s.player().equals(id)); var p = plugin.getServer().getPlayer(id); if (p != null) refreshAttributes(p); }
    @EventHandler public void quit(org.bukkit.event.player.PlayerQuitEvent event) { var p=event.getPlayer(); if (sources.containsKey(p.getUniqueId()) && Bukkit.getPluginManager().isPluginEnabled("AttributePlus")) { AttributeAPI.takeSourceAttribute(AttributeAPI.getAttrData(p), sources.get(p.getUniqueId())); AttributeAPI.updateAttribute(p); } sources.remove(p.getUniqueId()); attributeItems.remove(p.getUniqueId()); attributeProfiles.remove(p.getUniqueId()); snapshots.values().removeIf(s -> s.player().equals(p.getUniqueId())); }
    public void stop() { if (task != null) task.cancel(); if (registeredDamage != null) try { registeredDamage.getClass().getMethod("setSupportProvider", BiFunction.class).invoke(registeredDamage, new Object[]{null}); } catch (ReflectiveOperationException ignored) {} for (Player p : Bukkit.getOnlinePlayers()) if (sources.containsKey(p.getUniqueId()) && Bukkit.getPluginManager().isPluginEnabled("AttributePlus")) { AttributeAPI.takeSourceAttribute(AttributeAPI.getAttrData(p), sources.get(p.getUniqueId())); AttributeAPI.updateAttribute(p); } sources.clear(); attributeItems.clear(); attributeProfiles.clear(); snapshots.clear(); }
}
