package cn.kr.skill.weapon;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.KrRogueGuard;
import cn.kr.skill.data.PlayerSkillData;
import org.bukkit.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import java.io.File;
import java.nio.file.Files;
import java.util.*;

/** Command-granted basic attacks override weighted Weapon entries for one resolved weapon type. */
public final class BasicAttackService implements Listener {
    public record Type(String id, String name, Material material, int customModelData, int priority,
                       WeaponDefinition matcher, Map<String,Object> defaults) {}
    public record Attack(String id, String type, String name, List<String> lore, Material material,
                         int customModelData, WeaponDefinition weapon) {}
    private final KrSkillPlugin plugin;
    private final Map<String, Type> types = new LinkedHashMap<>();
    private final Map<String, Attack> attacks = new LinkedHashMap<>();
    public BasicAttackService(KrSkillPlugin plugin) { this.plugin=plugin; reload(); }
    public void reload() {
        types.clear(); attacks.clear();
        File root=new File(plugin.getDataFolder(),"BasicAttacks");
        var sections=new ArrayList<ConfigurationSection>();
        if (!root.exists()) return;
        try(var paths=Files.walk(root.toPath())) {
            for(var file:paths.filter(Files::isRegularFile).filter(p->p.toString().endsWith(".yml")||p.toString().endsWith(".yaml")).sorted().toList()) {
                try { var yaml=new YamlConfiguration();yaml.load(file.toFile());sections.add(yaml); }
                catch(Exception ex){warn(file.toString(),ex);}
            }
        }catch(Exception ex){warn(root.toString(),ex);}
        for(var yaml:sections) {
            var entries=yaml.getConfigurationSection("types");if(entries==null)continue;
            for(String id:entries.getKeys(false))try {
                validateId(id);if(types.containsKey(id))throw new IllegalArgumentException("Duplicate type");
                var entry=entries.getConfigurationSection(id);if(entry==null)throw new IllegalArgumentException("Expected type section");
                var copy=copy(entry);copy.set("mythic-skill","__type_match__");
                var matcher=WeaponService.parse("basic-type:"+id,copy);
                types.put(id,new Type(id,entry.getString("display",id),material(entry,Material.IRON_SWORD),entry.getInt("custom-model-data",-1),entry.getInt("priority",0),matcher,new LinkedHashMap<>(entry.getValues(true))));
            }catch(Exception ex){warn("type "+id,ex);}
        }
        // Stable priority order resolves overlapping recognition rules before looking at equipped attacks.
        var ordered=types.values().stream().sorted(Comparator.comparingInt(Type::priority).reversed()).toList();types.clear();ordered.forEach(t->types.put(t.id(),t));
        for(var yaml:sections) {
            var entries=yaml.getConfigurationSection("attacks");if(entries==null)continue;
            for(String id:entries.getKeys(false))try {
                validateId(id);if(attacks.containsKey(id))throw new IllegalArgumentException("Duplicate attack");
                var entry=entries.getConfigurationSection(id);if(entry==null)throw new IllegalArgumentException("Expected attack section");
                if(!entry.getBoolean("enabled",true))continue;
                String typeId=entry.getString("type","");var type=types.get(typeId);if(type==null)throw new IllegalArgumentException("Unknown weapon type: "+typeId);
                if(entry.contains("conditions"))throw new IllegalArgumentException("Put weapon recognition conditions in the type, not the attack");
                var combat=new YamlConfiguration();type.defaults().forEach((key,value)->{if(!(value instanceof ConfigurationSection))combat.set(key,value);});
                entry.getValues(true).forEach((key,value)->{if(!(value instanceof ConfigurationSection))combat.set(key,value);});
                combat.set("weight",Integer.MAX_VALUE);
                var weapon=WeaponService.parse("basic:"+id,combat);
                attacks.put(id,new Attack(id,typeId,entry.getString("display",id),List.copyOf(entry.getStringList("lore")),material(entry,type.material()),entry.getInt("custom-model-data",-1),weapon));
            }catch(Exception ex){warn("attack "+id,ex);}
        }
        plugin.getLogger().info("Loaded "+types.size()+" basic attack types and "+attacks.size()+" command-granted attacks.");
    }
    private static void validateId(String id){if(!id.matches("[a-z0-9_-]+"))throw new IllegalArgumentException("Use lowercase a-z, 0-9, _ or - for IDs");}
    private static Material material(ConfigurationSection entry,Material fallback){var value=Material.matchMaterial(entry.getString("material",fallback.name()));if(value==null)throw new IllegalArgumentException("Invalid icon material");return value;}
    private static YamlConfiguration copy(ConfigurationSection entry){var out=new YamlConfiguration();entry.getValues(true).forEach((key,value)->{if(!(value instanceof ConfigurationSection))out.set(key,value);});return out;}
    private void warn(String id,Exception ex){plugin.getLogger().warning("Invalid BasicAttacks "+id+": "+ex.getMessage());}
    private PlayerSkillData data(Player player){return plugin.data().get(player.getUniqueId());}
    public List<String> ids(){return List.copyOf(attacks.keySet());}
    public Optional<Attack> get(String id){return Optional.ofNullable(id==null?null:attacks.get(id.toLowerCase(Locale.ROOT)));}
    public Optional<Type> type(Player player) {
        String job=data(player).jobId();return types.values().stream().filter(t->t.matcher().matches(player,job)).findFirst();
    }
    public Optional<WeaponDefinition> match(Player player) {
        if(KrRogueGuard.blocked(player))return Optional.empty();
        var type=type(player).orElse(null);if(type==null)return Optional.empty();
        var profile=data(player);String id=profile.basicAttackBindings().get(type.id());var attack=attacks.get(id);
        if(attack==null||!attack.type().equals(type.id())||!profile.basicAttacks().contains(id))return Optional.empty();
        return Optional.of(attack.weapon());
    }
    private boolean usable(Player player){return player.hasPermission("krskill.use")&&!KrRogueGuard.blocked(player)&&!player.isDead()&&player.getGameMode()!=GameMode.SPECTATOR;}
    public String grant(Player player,String id) {
        if(KrRogueGuard.blocked(player))return "目标档案尚未加载";
        var attack=get(id).orElse(null);if(attack==null)return "未知普攻："+id;
        if(!data(player).basicAttacks().add(attack.id()))return "玩家已拥有该普攻";
        plugin.data().save(player.getUniqueId());return "已获得普攻："+plugin.color(attack.name());
    }
    public String revoke(Player player,String id) {
        if(KrRogueGuard.blocked(player))return "目标档案尚未加载";
        String key=id.toLowerCase(Locale.ROOT);var profile=data(player);
        if(!profile.basicAttacks().remove(key))return "玩家未拥有该普攻";
        profile.basicAttackBindings().values().removeIf(key::equals);plugin.data().save(player.getUniqueId());return "已收回普攻："+id;
    }
    public String equip(Player player,String id) {
        if(!usable(player))return "当前无法修改普攻";
        var attack=get(id).orElse(null);var profile=data(player);
        if(attack==null||!profile.basicAttacks().contains(attack.id()))return "玩家未拥有该普攻或配置已移除";
        profile.basicAttackBindings().put(attack.type(),attack.id());plugin.data().save(player.getUniqueId());
        return "已装配"+plugin.color(types.get(attack.type()).name())+"普攻："+plugin.color(attack.name());
    }
    public String unequip(Player player,String type) {
        if(!usable(player))return "当前无法修改普攻";
        if(!types.containsKey(type))return "未知武器类型";
        if(data(player).basicAttackBindings().remove(type)==null)return "此类型未装配替换普攻";
        plugin.data().save(player.getUniqueId());return "已恢复此类型的 Weapon 默认普攻";
    }
    public Map<String,Object> state(Player player) {
        var result=new LinkedHashMap<String,Object>();var profile=data(player);var active=type(player).map(Type::id).orElse("");result.put("heldType",active);
        var typeRows=new ArrayList<Object>();
        for(var type:types.values()) {
            var row=new LinkedHashMap<String,Object>();row.put("id",type.id());row.put("name",plugin.color(type.name()));row.put("material",type.material().name().toLowerCase(Locale.ROOT));row.put("customModelData",type.customModelData());
            var bound=attacks.get(profile.basicAttackBindings().get(type.id()));
            row.put("equipped",bound!=null&&bound.type().equals(type.id())&&profile.basicAttacks().contains(bound.id())?bound.id():"");typeRows.add(row);
        }
        result.put("types",typeRows);var entries=new ArrayList<Object>();
        for(var attack:attacks.values())if(profile.basicAttacks().contains(attack.id())) {
            var row=new LinkedHashMap<String,Object>();row.put("id",attack.id());row.put("type",attack.type());row.put("typeName",plugin.color(types.get(attack.type()).name()));row.put("name",plugin.color(attack.name()));row.put("lore",attack.lore().stream().map(plugin::color).toList());row.put("material",attack.material().name().toLowerCase(Locale.ROOT));row.put("customModelData",attack.customModelData());
            row.put("equipped",attack.id().equals(profile.basicAttackBindings().get(attack.type())));row.put("active",attack.type().equals(active)&&Boolean.TRUE.equals(row.get("equipped")));row.put("speed",attack.weapon().baseAttackSpeed());row.put("chargedBow",attack.weapon().bowCharge().enabled());entries.add(row);
        }
        result.put("attacks",entries);return result;
    }
    public void open(Player player) {
        if(!usable(player))return;
        if(plugin.jobUi()!=null&&plugin.jobUi().openAttacks(player))return;
        openMenu(player,0,"");
    }
    private record Menu(Object profile,Map<String,Object> snapshot,int page,String selected,List<String> ids) implements InventoryHolder { public Inventory getInventory(){return null;} }
    private ItemStack icon(Material material,int model,String name,List<String> lore) {
        var item=new ItemStack(material);var meta=item.getItemMeta();meta.setDisplayName(plugin.color(name));meta.setLore(lore.stream().map(plugin::color).toList());if(model>=0)meta.setCustomModelData(model);item.setItemMeta(meta);return item;
    }
    private void openMenu(Player player,int page,String selected) {
        var available=attacks.values().stream().filter(a->data(player).basicAttacks().contains(a.id())).toList();page=Math.max(0,Math.min(page,Math.max(0,(available.size()-1)/28)));
        var holder=new Menu(data(player),state(player),page,selected,available.stream().map(Attack::id).toList());var inventory=Bukkit.createInventory(holder,54,"普攻替换");
        for(int i=0;i<28&&page*28+i<available.size();i++) {
            var attack=available.get(page*28+i);var lore=new ArrayList<>(attack.lore());lore.add("&e类型："+types.get(attack.type()).name());lore.add(attack.id().equals(data(player).basicAttackBindings().get(attack.type()))?"&a已装配":"&7点击查看，右下角装配");
            inventory.setItem((i/7)*9+i%7,icon(attack.material(),attack.customModelData(),attack.name(),lore));
        }
        var attack=attacks.get(selected);if(attack!=null&&holder.ids().contains(selected))inventory.setItem(34,icon(attack.material(),attack.customModelData(),attack.name(),attack.lore()));
        inventory.setItem(45,icon(Material.ARROW,-1,"&e上一页",List.of()));inventory.setItem(46,icon(Material.BOOK,-1,"&e返回职业与技能",List.of()));inventory.setItem(47,icon(Material.ARROW,-1,"&e下一页",List.of()));
        inventory.setItem(52,icon(Material.BARRIER,-1,"&e卸下",List.of("&7恢复所选类型的 Weapon 普攻")));inventory.setItem(53,icon(Material.EMERALD,-1,"&a装配",List.of("&7同类型只装配一个，覆盖所有 Weapon 权重")));player.openInventory(inventory);
    }
    @EventHandler public void click(InventoryClickEvent event) {
        if(!(event.getWhoClicked() instanceof Player player)||!(event.getView().getTopInventory().getHolder() instanceof Menu menu))return;
        event.setCancelled(true);if(!usable(player))return;
        if(menu.profile()!=data(player)||!menu.snapshot().equals(state(player))){openMenu(player,menu.page(),menu.selected());return;}
        int slot=event.getRawSlot();String selected=menu.selected();int page=menu.page();
        if(slot==45)page--;else if(slot==47)page++;else if(slot==46){plugin.jobs().open(player);return;}
        else if(slot==53){player.sendMessage(equip(player,selected));}
        else if(slot==52){var attack=attacks.get(selected);if(attack!=null)player.sendMessage(unequip(player,attack.type()));}
        else if(slot>=0&&slot<36&&slot%9<7){int index=page*28+(slot/9)*7+slot%9;if(index<menu.ids().size())selected=menu.ids().get(index);}
        else return;openMenu(player,page,selected);
    }
    @EventHandler public void drag(InventoryDragEvent event){if(event.getView().getTopInventory().getHolder() instanceof Menu)event.setCancelled(true);}
}
