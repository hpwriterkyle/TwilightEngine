package cn.krforge;
import cn.krstrengthen.service.*;
import com.github.ginirohikocha.reforge.ChaReforge;
import com.github.ginirohikocha.reforge.entity.Reforge;
import com.github.ginirohikocha.reforge.manager.ReforgeManager;
import github.saukiya.sxitem.SXItem;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import java.util.*;
import java.util.regex.Pattern;
/** Server authority: callers only commit returned clones after all checks pass. */
public final class ForgeService {
 public record Affix(String key,int index,String value,String text){public String id(){return key+"#"+index;}}
 public record Comparison(String id,String original,String candidate,boolean changed,boolean locked){}
 public record Roll(ItemStack original,ItemStack candidate,List<String> changes,List<Comparison> comparisons){}
 private final ChaReforge plugin;
 private final NamespacedKey lockKey;
 private final StrengthenService strengthen;
 public ForgeService(ChaReforge p){plugin=p;lockKey=new NamespacedKey(p,"protected_slots");strengthen=new StrengthenService(p);}
 public StrengthenService strength(){return strengthen;}
 public List<Affix> affixes(ItemStack item){
  if(empty(item))return List.of();var out=new ArrayList<Affix>();var generator=SXItem.getItemManager().getGenerator(item);if(generator==null)return List.of();var visibility=AffixVisibility.slots(generator.getConfig().getStringList("Lore"),ReforgeManager.readLockData(item));var available=new ArrayList<>(lore(item).stream().map(AffixVisibility::plain).toList());
  for(var e:ReforgeManager.readLockData(item).entrySet().stream().sorted(java.util.Comparator.<Map.Entry<String,String>>comparingInt(e->e.getKey().contains("前缀")?0:1).thenComparing(Map.Entry::getKey)).toList())if((e.getKey().contains("前缀")||e.getKey().contains("后缀"))&&!e.getKey().startsWith("__")&&!e.getKey().equals(plugin.runtimeConfig().getString("reforge-settings.mirror-key","极品后缀"))){
   var values=ForgeRules.slots(e.getValue());for(int i=0;i<values.size();i++)if(!values.get(i).isBlank()&&!values.get(i).equals("空")){String id=e.getKey()+"#"+i;String text=StableRenderer.affixText(item,e.getKey(),i,values.get(i));if((!visibility.declared().contains(id)||visibility.visible().contains(id))&&AffixVisibility.consumeLore(available,text))out.add(new Affix(e.getKey(),i,values.get(i),text));}
  }return out;
 }
 public Set<String> locked(ItemStack i){if(empty(i)||!i.hasItemMeta())return Set.of();String s=i.getItemMeta().getPersistentDataContainer().get(lockKey,PersistentDataType.STRING);return s==null||s.isBlank()?Set.of():new LinkedHashSet<>(Arrays.asList(s.split("\n")));}
 public ItemStack lock(ItemStack item,int index){ItemState.read(item);var list=affixes(item);if(index<0||index>=list.size())throw new IllegalArgumentException("请选择可锁定的词条");var locks=new LinkedHashSet<>(locked(item));if(!locks.add(list.get(index).id()))throw new IllegalArgumentException("该词条已锁定");if(locks.size()>=list.size())throw new IllegalArgumentException("至少保留一条可重铸词条");return withLocks(item,locks);}
 public ItemStack unlock(ItemStack item,int index){var list=affixes(item);if(index<0||index>=list.size())throw new IllegalArgumentException("请选择词条");var locks=new LinkedHashSet<>(locked(item));if(!locks.remove(list.get(index).id()))throw new IllegalArgumentException("该词条未锁定");return withLocks(item,locks);}
 private ItemStack withLocks(ItemStack item,Set<String> ids){ItemStack out=item.clone();var m=out.getItemMeta();if(ids.isEmpty())m.getPersistentDataContainer().remove(lockKey);else m.getPersistentDataContainer().set(lockKey,PersistentDataType.STRING,String.join("\n",ids));out.setItemMeta(m);return out;}
 public Roll roll(Player p,ItemStack item,ItemStack material){
  ItemState before=ItemState.read(item);Reforge rule=ReforgeManager.getReforge(material);if(rule==null)throw new IllegalArgumentException("请放入有效的重铸道具");
  if(ReforgeManager.hasAction(rule,"duplicate-item"))throw new IllegalArgumentException("魔镜复制请使用背包快捷右键");
  // Establish a reproducible baseline before allowing a legacy policy to alter it.
  ItemStack prepared=StableRenderer.prepare(p,item);
  var protectedIds=locked(prepared);var oldSlots=affixes(prepared);
  String action=plugin.runtimeConfig().getString("reforge."+rule.getId()+".action","");
  var eligible=new ArrayList<Affix>();
  for(var slot:oldSlots){boolean prefix=slot.key().contains("前缀"),suffix=slot.key().contains("后缀");boolean selected=switch(action){case "reroll-any-affix"->true;case "reroll-prefix"->prefix;case "reroll-suffix"->suffix;default->false;};if(selected&&!slot.key().contains("染噬")&&!protectedIds.contains(slot.id()))eligible.add(slot);}
  ItemStack result;
  Map<String,String> resultLocks;
  if(Set.of("corrupt","reroll-corrupt","reroll-corrupt-suffix").contains(action)){
   resultLocks=ReforgeManager.corruptionState(p,prepared,rule);
  }else {
  if(Set.of("reroll-any-affix","reroll-prefix","reroll-suffix").contains(action)){
   if(eligible.isEmpty())throw new IllegalArgumentException("没有未锁定的可重铸词条");
   var chosen=eligible.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(eligible.size()));
   result=StableRenderer.rerollSlot(p,prepared,chosen);
  }else result=StableRenderer.legacyOperation(()->ReforgeManager.applySafely(p,prepared,rule));
  if(empty(result))throw new IllegalArgumentException("重铸生成失败，未消耗材料");
  resultLocks=new LinkedHashMap<>(ReforgeManager.readLockData(result));
  }
  for(var oldSlot:oldSlots){var values=ForgeRules.slots(resultLocks.get(oldSlot.key()));if(oldSlot.index()>=values.size()||!oldSlot.value().equals(values.get(oldSlot.index())))cn.krstrengthen.service.LockedExpressionHandler.forgetSlot(resultLocks,oldSlot.key(),oldSlot.index());}
  result=StableRenderer.prepare(p,StableRenderer.replace(p,prepared,resultLocks));
  if(!before.template().equals(SXItem.getItemManager().getItemKey(result)))throw new IllegalStateException("模板发生意外变化");
  var afterSlots=new HashMap<String,String>();for(var slot:affixes(result))afterSlots.put(slot.id(),slot.value());
  for(var slot:oldSlots)if(protectedIds.contains(slot.id())&&!slot.value().equals(afterSlots.get(slot.id())))throw new IllegalArgumentException("本操作会改动已锁定词条，已取消");
  boolean affixAttempt=action.startsWith("reroll-")&&(action.contains("affix")||action.contains("prefix")||action.contains("suffix")||action.contains("corrupt")||action.contains("god-forge"));
  ItemStack original=affixAttempt?withLocks(prepared,Set.of()):prepared;
  result=withLocks(result,affixAttempt?Set.of():protectedIds);
  StableRenderer.validate(result);
  List<Affix> beforeAffixes=affixes(original);
  List<Affix> afterAffixes=affixes(result);
  Map<String,Affix> beforeMap=new LinkedHashMap<>();
  for(Affix a:beforeAffixes) beforeMap.put(a.id(),a);
  Map<String,Affix> afterMap=new LinkedHashMap<>();
  for(Affix a:afterAffixes) afterMap.put(a.id(),a);
  Set<String> comparisonIds=new LinkedHashSet<>();
  comparisonIds.addAll(beforeMap.keySet());comparisonIds.addAll(afterMap.keySet());
  List<Comparison> rows=new ArrayList<>();
  for(String id:comparisonIds){
    Affix a=beforeMap.get(id);Affix b=afterMap.get(id);
    String av=a==null?"—":a.text();String bv=b==null?"—":b.text();
    rows.add(new Comparison(id,av,bv,!av.equals(bv),protectedIds.contains(id)));
  }
  return new Roll(original,result,ForgeRules.diff(lore(original),lore(result)),rows);
 }
 public ItemStack inherit(Player p,ItemStack source,ItemStack target,ItemStack mat){
  ItemState a=ItemState.read(source),b=ItemState.read(target);boolean relic=matches(mat,"relic-inherit-item","遗物继承石");if(!relic&&!matches(mat,"inherit-item","强化继承石"))throw new IllegalArgumentException("请放入正确的继承石");
  String key=relic?"遗物强化倍率":"强化系数";int from=ForgeRules.integer(a.locks().get(key)),to=ForgeRules.integer(b.locks().get(key));
  if(!ForgeRules.canInherit(group(source),group(target),from,to))throw new IllegalArgumentException("须为同类装备，且来源强化系数高于目标");
  return StableRenderer.change(p,target,Map.of(key,String.valueOf(from)));
 }
 public String group(ItemStack i){var g=SXItem.getItemManager().getGenerator(i);if(g==null)return null;String configured=g.getGroup();String text=String.join(" ",lore(i));if(text.contains("副手"))return "副手";if(text.contains("穿戴: 主手")||text.contains("长剑")||text.contains("法杖")||text.contains("长弓")||text.contains("匕首"))return "武器";String type=i.getType().name();if(type.endsWith("HELMET")||type.endsWith("CHESTPLATE")||type.endsWith("LEGGINGS")||type.endsWith("BOOTS"))return "盔甲";if(text.contains("饰品"))return "饰品";return Set.of("武器","盔甲","饰品","副手").contains(configured==null?"":configured)?configured:null;}
 public boolean matches(ItemStack i,String key,String def){if(empty(i))return false;if(i.hasItemMeta()&&key.equals(i.getItemMeta().getPersistentDataContainer().get(new NamespacedKey(plugin,"material"),PersistentDataType.STRING)))return true;String wanted=plugin.runtimeConfig().getString("forge."+key,def);String sx=SXItem.getItemManager().getItemKey(i);return wanted.equals(sx)||wanted.equals(name(i));}
 public static boolean empty(ItemStack i){return i==null||i.getType().isAir()||i.getAmount()<1;}
 public static String name(ItemStack i){return empty(i)?"":i.hasItemMeta()&&i.getItemMeta().hasDisplayName()?ChatColor.stripColor(i.getItemMeta().getDisplayName()):i.getType().name();}
 public static List<String> lore(ItemStack i){return empty(i)||!i.hasItemMeta()||!i.getItemMeta().hasLore()?List.of():i.getItemMeta().getLore();}
}
