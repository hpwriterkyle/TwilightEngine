package cn.krforge;
import cn.krstrengthen.service.*;
import com.github.ginirohikocha.reforge.manager.ReforgeManager;
import github.saukiya.sxitem.SXItem;
import github.saukiya.sxitem.data.item.IGenerator;
import github.saukiya.sxitem.data.random.INode;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import java.util.*;
import java.util.regex.Pattern;
import java.util.regex.Matcher;
/** One renderer for strengthening, inheritance and affix operations. */
public final class StableRenderer {
 public static final ThreadLocal<Boolean> RENDERING=ThreadLocal.withInitial(()->false);
 private static final SxItemNbtService NBT=new SxItemNbtService();
 @SuppressWarnings("unchecked") public static Map<String,INode> randoms(IGenerator g){try{return (Map<String,INode>)g.getClass().getMethod("getRandomMap").invoke(g);}catch(Exception e){return Map.of();}}
 private static ItemStack render(Player p,ItemStack source,Map<String,String> locks){return render(p,source,locks,null);}
 private static ItemStack render(Player p,ItemStack source,Map<String,String> locks,List<LockedExpressionHandler.SlotReplay> replay){
  var generator=SXItem.getItemManager().getGenerator(source);if(generator==null)throw new IllegalArgumentException("SX-Item 模板不存在");
  boolean old=RENDERING.get();RENDERING.set(true);
  try{var handler=new LockedExpressionHandler(p,randoms(generator),locks);ItemStack generated=SXItem.getItemManager().getItem(generator,p,handler);handler.finishReplay();if(replay!=null)replay.addAll(handler.slotReplays());if(ForgeService.empty(generated))throw new IllegalStateException("SX-Item 渲染未返回物品");
   ItemStack out=source.clone();var meta=out.getItemMeta();var fresh=generated.getItemMeta();meta.setDisplayName(fresh.hasDisplayName()?fresh.getDisplayName():null);
   var lines=new ArrayList<>(ForgeService.lore(generated));var runes=new ArrayList<String>();for(String s:ForgeService.lore(source))if(s.contains("符文"))runes.add(s);int n=0;for(int i=0;i<lines.size()&&n<runes.size();i++)if(lines.get(i).contains("符文"))lines.set(i,runes.get(n++));
   if(n!=runes.size())throw new IllegalArgumentException("符文槽无法准确保留");meta.setLore(lines);out.setItemMeta(meta);preserveSections(source,out);ReforgeManager.writeLockData(out,locks);var managed=out.getItemMeta();managed.getPersistentDataContainer().set(new NamespacedKey("krforge","state_version"),org.bukkit.persistence.PersistentDataType.INTEGER,1);out.setItemMeta(managed);ReforgeManager.restoreAffixLore(p,out);validate(out);return out;
  }finally{RENDERING.set(old);}
 }
 public static ItemStack legacyOperation(java.util.function.Supplier<ItemStack> action){boolean previous=RENDERING.get();RENDERING.set(true);try{return action.get();}finally{RENDERING.set(previous);}}
 public static ItemStack prepare(Player p,ItemStack source){ItemState.read(source);Map<String,String> locks=new LinkedHashMap<>(ReforgeManager.readLockData(source));ReforgeManager.captureStableRandomLocks(source,locks);
  var replay=new ArrayList<LockedExpressionHandler.SlotReplay>();
  ItemStack before=render(p,source,locks,replay);
  if(!same(source,before)&&LegacyAffixReplay.reconcile(source,before,locks,replay))before=render(p,source,locks);
  ItemStack again=render(p,source,new LinkedHashMap<>(locks));
  if(!same(before,again))throw mismatch(source,before,again,"重复回放不一致");
  if(!same(source,before))throw mismatch(source,source,before,"装备与回放不一致");
  return before;
 }
 public static ItemStack change(Player p,ItemStack source,Map<String,String> changes){ItemStack stable=prepare(p,source);var locks=new LinkedHashMap<>(ReforgeManager.readLockData(stable));locks.putAll(changes);return prepare(p,render(p,stable,locks));}
 public static ItemStack replace(Player p,ItemStack source,Map<String,String> state){return render(p,source,new LinkedHashMap<>(state));}
 public static ItemStack rerollSlot(Player p,ItemStack source,ForgeService.Affix slot){var locks=new LinkedHashMap<>(ReforgeManager.readLockData(source));String pool=slot.key().replaceFirst("[1-9]$","");if(pool.startsWith("ChaReforge_点金"))pool=pool.replace("ChaReforge_点金",detectGroup(source)+"_");
  var values=new ArrayList<>(ForgeRules.slots(locks.get(slot.key())));String replacement=null;var excluded=new java.util.HashSet<String>();String kind=slot.key().contains("前缀")?"前缀":"后缀";for(var e:locks.entrySet())if(e.getKey().contains(kind)&&!e.getKey().startsWith("__"))excluded.addAll(ForgeRules.slots(e.getValue()));
  for(int attempt=0;attempt<60;attempt++){String next=github.saukiya.sxitem.data.random.RandomManager.random(pool,randoms(SXItem.getItemManager().getGenerator(source)));if(next==null)next=SXItem.getRandomManager().random(pool);if(next!=null&&!next.isBlank()&&!excluded.contains(next)){replacement=next;break;}}
  if(replacement==null&&LockedExpressionHandler.hasSlotRandomness(locks,slot.key(),slot.index()))replacement=slot.value();if(replacement==null)throw new IllegalArgumentException("词条池没有其他可用结果");LockedExpressionHandler.forgetSlot(locks,slot.key(),slot.index());values.set(slot.index(),replacement);locks.put(slot.key(),String.join(LockedExpressionHandler.MULTI_VALUE_SEPARATOR,values));return render(p,source,locks);
 }
 private static String detectGroup(ItemStack i){String l=String.join(" ",ForgeService.lore(i));return l.contains("副手")?"副手":i.getType().name().matches(".*(HELMET|CHESTPLATE|LEGGINGS|BOOTS)")?"盔甲":"武器";}
 private static void preserveSections(ItemStack source,ItemStack result){
  var plugin=com.github.ginirohikocha.reforge.ChaReforge.instance;if(plugin==null||plugin.pluginConfig()==null)return;
  var old=ForgeService.lore(source);var lines=new ArrayList<>(ForgeService.lore(result));
  for(var rule:plugin.pluginConfig().keepLoreSections()){
   int a=find(old,rule.start(),0),b=a<0?-1:find(old,rule.end(),a+1);if(a<0||b<0)continue;
   int c=find(lines,rule.start(),0),d=c<0?-1:find(lines,rule.end(),c+1);if(c<0||d<0)throw new IllegalArgumentException("外部 Lore 区段无法保留："+rule.id());
   lines.subList(c+1,d).clear();lines.addAll(c+1,old.subList(a+1,b));
  }
  var meta=result.getItemMeta();meta.setLore(lines);result.setItemMeta(meta);
 }
 private static int find(List<String> lines,String target,int start){String wanted=ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&',target)).replace(" ","");for(int i=start;i<lines.size();i++)if(ChatColor.stripColor(lines.get(i)).replace(" ","").contains(wanted))return i;return -1;}
 public static String affixText(ItemStack source,String key,int index,String value){try{var g=SXItem.getItemManager().getGenerator(source);if(g==null)return value;var h=new LockedExpressionHandler(null,randoms(g),new LinkedHashMap<>(ReforgeManager.readLockData(source)));return ChatColor.translateAlternateColorCodes('&',h.renderSlotValue(key,index,value));}catch(Exception ex){return value;}}
 public static ItemStack initialize(Player p,ItemStack source){var locks=new LinkedHashMap<>(ReforgeManager.readLockData(source));return render(p,source,locks);}
 private static String display(ItemStack i){return i.hasItemMeta()&&i.getItemMeta().hasDisplayName()?i.getItemMeta().getDisplayName():"";}
 private static IllegalArgumentException mismatch(ItemStack source,ItemStack a,ItemStack b,String reason){
  String location="名称";String actual=display(a),expected=display(b);
  if(Objects.equals(actual,expected)) {var left=ForgeService.lore(a);var right=ForgeService.lore(b);int i=0;while(i<Math.min(left.size(),right.size())&&Objects.equals(left.get(i),right.get(i)))i++;
   location="Lore 第 "+(i+1)+" 行";actual=i<left.size()?left.get(i):"<无此行>";expected=i<right.size()?right.get(i):"<无此行>";}
  var plugin=com.github.ginirohikocha.reforge.ChaReforge.instance;
  if(plugin!=null)plugin.getLogger().warning("物品回放失败: template="+SXItem.getItemManager().getItemKey(source)+", "+reason+", "+location+", 原值="+compact(actual)+", 回放="+compact(expected));
  return new IllegalArgumentException("装备随机数据无法准确还原（"+location+"）；请管理员查看后台差异，未消耗材料");
 }
 private static String compact(String value){String s=String.valueOf(value).replace('\n',' ');return s.length()>200?s.substring(0,200)+"…":s;}
 private static boolean same(ItemStack a,ItemStack b){return Objects.equals(display(a),display(b))&&ForgeService.lore(a).equals(ForgeService.lore(b));}
 public static void validate(ItemStack i){String s=ForgeService.name(i)+String.join("\n",ForgeService.lore(i));if(s.contains("<DeleteLore>")||s.matches("(?s).*<(?:s_only|s|l|c|d|i|b):.*"))throw new IllegalStateException("物品包含未解析表达式");}
}
