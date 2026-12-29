package cn.krforge;
import cn.krstrengthen.service.StrengthenResult;
import com.google.gson.*;
import dev.twilight.bukkit.api.TwilightModules;
import com.github.ginirohikocha.reforge.ChaReforge;
import github.saukiya.sxitem.SXItem;
import github.saukiya.sxitem.event.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.*;
import java.util.*;
import static cn.krforge.ForgeService.*;
public final class ForgeMenu implements Listener {
 public static final String TITLE="KrForge · 装备工坊";
 public static final int SIZE=54,EQUIP=10,MATERIAL=12,AUX=14,TARGET=19,CANDIDATE=25,EXECUTE=45,ACCEPT=46,CANCEL=47,LOCK=48,UNLOCK=49;
 private final ChaReforge plugin;private final ForgeService service;private final TwilightModules.Endpoint workshop;
 private static final Gson JSON = new Gson();
 private final Map<UUID,Session> sessions=new HashMap<>();
 private enum Tab { REFORGE, STRENGTHEN, INHERIT }
 private static final class Session implements InventoryHolder {
  final UUID owner;final UUID id=UUID.randomUUID();Inventory inv;Tab tab=Tab.REFORGE;ItemStack candidate;PreviewGuard<ItemStack> guard;long version;int selected;List<String> changes=List.of();List<ForgeService.Comparison> comparisons=List.of();long last;
  Session(UUID u){owner=u;}public Inventory getInventory(){return inv;}
 }
 public ForgeMenu(ChaReforge p){
  plugin=p;
  service=new ForgeService(p);
  var modules=Objects.requireNonNull(p.getServer().getServicesManager().load(TwilightModules.class),"TwilightEngine with server HTML required");
  workshop=modules.registerHtml(p,"krforge",2,Map.of("operate",this::operate),this::publish,player -> {},java.util.Set.of("workshop"));
 }
 private void operate(Player player,JsonObject request){
  if(!request.has("session") || !request.has("version") || !request.has("action"))return;
  String session,operation,affix;
  long version;
  try {
   session=request.get("session").getAsString();
   version=Long.parseLong(request.get("version").getAsString());
   operation=request.get("action").getAsString();
   affix=request.has("affix")?request.get("affix").getAsString():"";
  }catch(RuntimeException invalid){return;}
  action(player,session,version,operation,affix);
 }
 public ForgeService service(){return service;}
 public void open(Player p){open(p,0);}
 public void open(Player p,int page){p.closeInventory();Session s=new Session(p.getUniqueId());s.tab=Tab.values()[Math.max(0,Math.min(2,page))];s.inv=Bukkit.createInventory(s,SIZE,TITLE);sessions.put(s.owner,s);draw(s);p.openInventory(s.inv);publish(p,s);}
 private void draw(Session s){
  for(int i=0;i<SIZE;i++)if(!input(i))s.inv.setItem(i,icon(Material.BROWN_STAINED_GLASS_PANE," ",List.of()));
  s.inv.setItem(0,icon(Material.ANVIL,"§6重铸",List.of(s.tab==Tab.REFORGE?"§a当前功能":"§7点击切换")));
  s.inv.setItem(1,icon(Material.SMITHING_TABLE,"§6强化",List.of(s.tab==Tab.STRENGTHEN?"§a当前功能":"§7点击切换")));
  s.inv.setItem(2,icon(Material.HOPPER,"§6继承",List.of(s.tab==Tab.INHERIT?"§a当前功能":"§7点击切换")));
  s.inv.setItem(9,icon(Material.PAPER,"§e装备",List.of("§7将装备放入下方槽位")));
  s.inv.setItem(11,icon(Material.PAPER,"§e道具",List.of("§7放入重铸石、强化石或继承石")));
  s.inv.setItem(13,icon(Material.PAPER,"§e辅助",List.of("§7幸运石或锁词条道具")));
  s.inv.setItem(18,icon(Material.PAPER,"§e继承目标",List.of(s.tab==Tab.INHERIT?"§7目标装备放在下方":"§8继承功能使用")));
  s.inv.setItem(CANDIDATE,s.candidate==null?icon(Material.MAP,"§7候选结果",List.of("§7右侧查看词条对比")):s.candidate.clone());
  s.inv.setItem(EXECUTE,icon(Material.LIME_DYE,s.tab==Tab.REFORGE?"§a执行重铸":s.tab==Tab.STRENGTHEN?"§a执行强化":"§a生成继承预览",s.tab==Tab.STRENGTHEN?service.strength().routeHints(s.inv.getItem(EQUIP)):List.of("§7点击执行当前功能")));
  s.inv.setItem(ACCEPT,icon(Material.EMERALD,s.tab==Tab.INHERIT?"§a确认继承":"§a采用新结果",List.of("§7重铸候选确认后才替换装备")));
  s.inv.setItem(CANCEL,icon(Material.RED_DYE,"§c保留原装备",List.of("§7放弃当前候选")));
  s.inv.setItem(LOCK,icon(Material.TRIPWIRE_HOOK,"§6锁定词条",List.of("§7辅助槽放锁词条道具","§7点击右侧词条后执行")));
  s.inv.setItem(UNLOCK,icon(Material.SHEARS,"§e解锁词条",List.of("§7点击右侧词条后执行")));
  var slots=service.affixes(s.inv.getItem(EQUIP));int page=s.selected/9;for(int i=page*9;i<Math.min(slots.size(),page*9+9);i++){var a=slots.get(i);s.inv.setItem(27+i-page*9,icon(i==s.selected?Material.GLOWSTONE_DUST:Material.PAPER,"§e"+(i+1)+" "+cn.krforge.ui.ForgeLayout.affixLabel(a.key()),List.of(a.text(),service.locked(s.inv.getItem(EQUIP)).contains(a.id())?"§6已锁定":"§7点击选中")));}
  s.inv.setItem(36,icon(Material.ARROW,"§e上一页",List.of()));s.inv.setItem(37,icon(Material.ARROW,"§e下一页",List.of()));
 }
 private static ItemStack snapshot(ItemStack i){return empty(i)?null:i.clone();}
 private static void guard(Session s){if(s.guard==null||!s.guard.matches(snapshot(s.inv.getItem(EQUIP)),snapshot(s.inv.getItem(MATERIAL)),snapshot(s.inv.getItem(TARGET))))throw new IllegalArgumentException("物品已变化，请先取消候选后重新操作");}
 private static void capture(Session s){s.guard=new PreviewGuard<>(snapshot(s.inv.getItem(EQUIP)),snapshot(s.inv.getItem(MATERIAL)),snapshot(s.inv.getItem(TARGET)));}
 private static boolean input(int i){return i==EQUIP||i==MATERIAL||i==AUX||i==TARGET;}
 private static ItemStack icon(Material m,String title,List<String> lore){var i=new ItemStack(m);var meta=i.getItemMeta();meta.setDisplayName(title);meta.setLore(lore);i.setItemMeta(meta);return i;}
 @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void click(InventoryClickEvent e){
  if(!(e.getWhoClicked() instanceof Player p))return;
  if(!(e.getView().getTopInventory().getHolder() instanceof Session s)){quick(e,p);return;}
  e.setCancelled(true);if(!s.owner.equals(p.getUniqueId())||sessions.get(s.owner)!=s)return;int raw=e.getRawSlot();if(raw<0)return;
  if(e.getClick()!=ClickType.LEFT&&e.getClick()!=ClickType.RIGHT&&e.getClick()!=ClickType.SHIFT_LEFT&&e.getClick()!=ClickType.SHIFT_RIGHT)return;
  try{
   // Vanilla applies ordinary player-inventory clicks after this event. A full resync here would
   // send the pre-click cursor/stack and undo the prediction on the client.
   if(raw>=SIZE && !e.isShiftClick()){e.setCancelled(false);return;}
   if(raw>=SIZE){if(s.candidate!=null)throw new IllegalArgumentException("请先处理当前候选");ItemStack item=e.getCurrentItem();if(empty(item))return;boolean material=service.strength().findStoneRule(item)!=null||service.strength().isUpgradeStone(item)||com.github.ginirohikocha.reforge.manager.ReforgeManager.getReforge(item)!=null||service.matches(item,"inherit-item","强化继承石")||service.matches(item,"relic-inherit-item","遗物继承石");
   int dst=service.matches(item,"lock-item","词条锁定石")?AUX:material?MATERIAL:(empty(s.inv.getItem(EQUIP))?EQUIP:TARGET);if(!empty(s.inv.getItem(dst)))return;s.inv.setItem(dst,item.clone());e.setCurrentItem(null);}
   else if(input(raw)){if(s.candidate!=null)throw new IllegalArgumentException("请先采用或放弃候选");if(e.isShiftClick()){ItemStack i=s.inv.getItem(raw);if(!empty(i)){var remaining=p.getInventory().addItem(i.clone());s.inv.setItem(raw,remaining.isEmpty()?null:remaining.values().iterator().next());}}else{ItemStack cursor=p.getItemOnCursor(),slot=s.inv.getItem(raw);if((raw==EQUIP||raw==TARGET)&&!empty(cursor)&&cursor.getAmount()!=1)throw new IllegalArgumentException("装备槽只支持单件物品");s.inv.setItem(raw,empty(cursor)?null:cursor.clone());p.setItemOnCursor(empty(slot)?null:slot.clone());}}
   else if(raw<3){if(s.candidate!=null)throw new IllegalArgumentException("请先处理当前候选");s.tab=Tab.values()[raw];s.changes=List.of();s.comparisons=List.of();}
   else if(raw>=27&&raw<36)s.selected=s.selected/9*9+raw-27;
   else {long now=System.currentTimeMillis();if(now-s.last<200)return;s.last=now;switch(raw){case 36->{s.selected=Math.max(0,(s.selected/9-1)*9);}case 37->{int n=service.affixes(s.inv.getItem(EQUIP)).size();s.selected=Math.max(0,Math.min(Math.max(0,n-1),(s.selected/9+1)*9));}case EXECUTE->execute(p,s);case ACCEPT->accept(p,s);case CANCEL->{s.candidate=null;s.guard=null;s.changes=List.of();s.comparisons=List.of();}case LOCK->lock(p,s,true);case UNLOCK->lock(p,s,false);default->{}}}
   s.version++;draw(s);publish(p,s);
  }catch(Exception ex){p.sendMessage("§c"+ex.getMessage());plugin.getLogger().fine(ex.toString());}p.updateInventory();
 }
 private void execute(Player p,Session s){ItemStack item=s.inv.getItem(EQUIP),mat=s.inv.getItem(MATERIAL);
  if(empty(mat)||empty(item))throw new IllegalArgumentException("请放入装备和材料");
  if(s.candidate!=null)guard(s);
  switch(s.tab){case REFORGE->{var roll=service.roll(p,item,mat);OperationLog.record(plugin,p,"reforge-preview",item,roll.candidate());s.inv.setItem(EQUIP,roll.original());consume(s.inv,MATERIAL);s.candidate=roll.candidate();s.changes=roll.changes();s.comparisons=roll.comparisons();capture(s);}
   case STRENGTHEN->{if(s.candidate!=null)throw new IllegalArgumentException("请先处理候选");var r=service.strength().strengthen(p,item,mat,s.inv.getItem(AUX));applyStrength(p,s.inv,r);s.changes=List.of(strengthMessage(r));p.sendMessage(strengthMessage(r));}
   case INHERIT->{s.candidate=service.inherit(p,item,s.inv.getItem(TARGET),mat);s.changes=List.of("§c确认后销毁来源："+name(item),"§a目标："+name(s.inv.getItem(TARGET)),"§e请点击采用新结果 / 确认继承");capture(s);}}
 }
 private void accept(Player p,Session s){if(s.candidate==null)throw new IllegalArgumentException("请先生成候选");guard(s);if(s.tab==Tab.INHERIT){ItemStack verified=service.inherit(p,s.inv.getItem(EQUIP),s.inv.getItem(TARGET),s.inv.getItem(MATERIAL));OperationLog.record(plugin,p,"inherit-source-destroy",s.inv.getItem(EQUIP),verified);OperationLog.record(plugin,p,"inherit-target",s.inv.getItem(TARGET),verified);s.inv.setItem(TARGET,verified);s.inv.setItem(EQUIP,null);consume(s.inv,MATERIAL);}else {OperationLog.record(plugin,p,"accept-candidate",s.inv.getItem(EQUIP),s.candidate);s.inv.setItem(EQUIP,s.candidate.clone());}s.candidate=null;s.guard=null;s.comparisons=List.of();s.changes=List.of("§a已采用结果");}
 private void lock(Player p,Session s,boolean add){if(s.candidate!=null)throw new IllegalArgumentException("请先处理候选");if(add&&!service.matches(s.inv.getItem(AUX),"lock-item","词条锁定石"))throw new IllegalArgumentException("请在辅助槽放入词条锁定石");var out=add?service.lock(StableRenderer.prepare(p,s.inv.getItem(EQUIP)),s.selected):service.unlock(s.inv.getItem(EQUIP),s.selected);s.inv.setItem(EQUIP,out);if(add)consume(s.inv,AUX);}
 private String strengthMessage(StrengthenResult r){if(!r.detail().isEmpty())return "§c"+r.detail();return plugin.pluginConfig().message(r.messageKey()).replace("{level}",String.valueOf(r.level())).replace("{chance}",String.format(java.util.Locale.ROOT,"%.1f",r.chance())).replace("{cost}",String.valueOf(r.ecoCost())).replace("{min}",String.valueOf(r.minLevel())).replace("{max}",String.valueOf(r.maxLevel()));}
 private void applyStrength(Player p,Inventory inv,StrengthenResult r){if(r.type()==StrengthenResult.Type.ERROR)throw new IllegalArgumentException(strengthMessage(r));OperationLog.record(plugin,p,"strengthen",inv.getItem(EQUIP),r.equipment());if(r.consumeEco()&&!plugin.withdrawEconomy(p,r.ecoCost()))throw new IllegalArgumentException("经济扣款失败，未消耗材料");if(r.type()==StrengthenResult.Type.SUCCESS)inv.setItem(EQUIP,r.equipment());if(r.consumeStone())consume(inv,MATERIAL);if(r.consumeLucky())consume(inv,AUX);}
 private void quick(InventoryClickEvent e,Player p){if(e.getView().getTopInventory().getType()!=InventoryType.CRAFTING||e.getClickedInventory()!=p.getInventory()||e.getClick()!=ClickType.RIGHT)return;ItemStack item=e.getCurrentItem(),mat=e.getCursor();if(empty(item)||empty(mat)||SXItem.getItemManager().getGenerator(item)==null)return;
  boolean str=service.strength().findStoneRule(mat)!=null||service.strength().isUpgradeStone(mat);var rule=com.github.ginirohikocha.reforge.manager.ReforgeManager.getReforge(mat);if(!str&&rule==null)return;e.setCancelled(true);
  try{if(str){ItemState.read(item);var r=service.strength().strengthen(p,item,mat,null);if(r.type()==StrengthenResult.Type.ERROR)throw new IllegalArgumentException(strengthMessage(r));OperationLog.record(plugin,p,"quick-strengthen",item,r.equipment());if(r.consumeEco()&&!plugin.withdrawEconomy(p,r.ecoCost()))throw new IllegalArgumentException("经济扣款失败");if(r.type()==StrengthenResult.Type.SUCCESS)e.setCurrentItem(r.equipment());if(r.consumeStone())p.setItemOnCursor(oneLess(mat));p.sendMessage(strengthMessage(r));}
   else if(com.github.ginirohikocha.reforge.manager.ReforgeManager.hasAction(rule,"duplicate-item")){ItemState.read(item);if(p.getInventory().firstEmpty()<0)throw new IllegalArgumentException("请先留一个空背包格");OperationLog.record(plugin,p,"duplicate-item",item,item);p.getInventory().addItem(item.clone());p.setItemOnCursor(oneLess(mat));p.sendMessage("§a已复制装备");}
   else{var roll=service.roll(p,item,mat);OperationLog.record(plugin,p,"quick-reforge",item,roll.candidate());e.setCurrentItem(roll.candidate());p.setItemOnCursor(oneLess(mat));roll.changes().forEach(p::sendMessage);p.sendMessage("§a已快捷重铸");}
  }catch(Exception ex){p.sendMessage("§c"+ex.getMessage());}p.updateInventory();
 }
 private static ItemStack oneLess(ItemStack i){if(i.getAmount()<=1)return null;var c=i.clone();c.setAmount(c.getAmount()-1);return c;}
 private static void consume(Inventory inv,int slot){inv.setItem(slot,oneLess(inv.getItem(slot)));}
 @EventHandler public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof Session&&e.getRawSlots().stream().anyMatch(i->i<54))e.setCancelled(true);}
 @EventHandler public void close(InventoryCloseEvent e){if(e.getInventory().getHolder() instanceof Session s&&e.getPlayer() instanceof Player p)release(p,s);}
 @EventHandler(priority=EventPriority.LOWEST) public void death(org.bukkit.event.entity.PlayerDeathEvent e){Player p=e.getEntity();Session s=sessions.remove(p.getUniqueId());if(s==null)return;s.candidate=null;for(int slot:new int[]{EQUIP,MATERIAL,AUX,TARGET}){ItemStack i=s.inv.getItem(slot);s.inv.setItem(slot,null);if(empty(i))continue;if(e.getKeepInventory())p.getInventory().addItem(i).values().forEach(e.getDrops()::add);else e.getDrops().add(i);}p.closeInventory();}
 @EventHandler public void quit(PlayerQuitEvent e){Session s=sessions.get(e.getPlayer().getUniqueId());if(s!=null)release(e.getPlayer(),s);}
 private void release(Player p,Session s){if(!sessions.remove(s.owner,s))return;s.candidate=null;for(int slot:new int[]{EQUIP,MATERIAL,AUX,TARGET}){var item=s.inv.getItem(slot);s.inv.setItem(slot,null);if(!empty(item))p.getInventory().addItem(item).values().forEach(i->p.getWorld().dropItemNaturally(p.getLocation(),i));}}
 public void shutdown(){for(var entry:new ArrayList<>(sessions.values())){var p=Bukkit.getPlayer(entry.owner);if(p!=null){p.closeInventory();release(p,entry);}}workshop.close();}
 // Fresh SX items receive a full replay map at creation; render recursion is suppressed.
 @EventHandler(priority=EventPriority.HIGH) public void spawn(SXItemSpawnEvent e){if(StableRenderer.RENDERING.get()||e instanceof SXItemUpdateEvent||e.getIg()==null||!(e.getIg().getConfigString().contains("强化系数")||e.getIg().getConfigString().contains("遗物强化倍率")||e.getIg().getConfigString().contains("s_only:")))return;try{e.setItem(StableRenderer.initialize(e.getPlayer(),e.getItem()));}catch(Exception ex){plugin.getLogger().warning("新装备随机状态持久化失败: "+ex.getMessage());}}
 @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void update(SXItemUpdateEvent e){if(StableRenderer.RENDERING.get())return; // Updates of known replay values go through KrForge, avoiding independent random regeneration.
  if(e.getOldItem().hasItemMeta()&&e.getOldItem().getItemMeta().getPersistentDataContainer().has(new NamespacedKey(plugin,"state_version")))e.setCancelled(true);
 }
 public void publish(Player p){Session s=sessions.get(p.getUniqueId());if(s!=null)publish(p,s);}
 public void action(Player p,String session,long version,String action,String affix){
  Session s=sessions.get(p.getUniqueId());if(s==null||!s.id.toString().equals(session)||p.getOpenInventory().getTopInventory()!=s.inv)return;
  if(s.version!=version){publish(p,s);return;}
  long now=System.currentTimeMillis();if(now-s.last<150)return;s.last=now;
  try {
   if(action.startsWith("tab:")){if(s.candidate!=null)throw new IllegalArgumentException("请先采用或放弃当前候选");s.tab=Tab.valueOf(action.substring(4));s.changes=List.of();s.comparisons=List.of();s.selected=0;}
   else if(Set.of("select","lock","unlock").contains(action)){var current=service.affixes(s.inv.getItem(EQUIP));int index=-1;for(int i=0;i<current.size();i++)if(current.get(i).id().equals(affix)){index=i;break;}if(index<0)throw new IllegalArgumentException("词条已变化，请刷新界面");s.selected=index;if(action.equals("lock"))lock(p,s,true);if(action.equals("unlock"))lock(p,s,false);}
   else switch(action){case "execute"->execute(p,s);case "accept"->accept(p,s);case "cancel"->{s.candidate=null;s.guard=null;s.changes=List.of();s.comparisons=List.of();}default->throw new IllegalArgumentException("未知操作");}
  }catch(Exception ex){p.sendMessage("§c"+ex.getMessage());}
  s.version++;draw(s);publish(p,s);p.updateInventory();
 }
 private List<String> publishedChanges(Session s){if(s.tab!=Tab.STRENGTHEN)return s.changes;var out=new ArrayList<>(s.changes);out.addAll(service.strength().routeHints(s.inv.getItem(EQUIP)));return out;}
 private void publish(Player p,Session s){
  if(!workshop.ready(p))return;
  var affixes=service.affixes(s.inv.getItem(EQUIP));var locks=service.locked(s.inv.getItem(EQUIP));
  boolean preview=cn.krforge.ui.ForgeLayout.showReforgeResult(s.candidate!=null,s.tab.name())&&!s.comparisons.isEmpty();
  var rows=preview?s.comparisons:affixes.stream().map(a->new ForgeService.Comparison(a.id(),a.text(),"",false,locks.contains(a.id()))).toList();
  var view=Map.of("session",s.id.toString(),"version",s.version,"tab",s.tab.name(),"candidate",s.candidate!=null,
   "affixes",affixes.stream().map(a->Map.of("id",a.id(),"key",a.key(),"index",a.index(),"value",a.text(),"locked",locks.contains(a.id()))).toList(),
   "comparisons",rows.stream().map(c->Map.of("id",c.id(),"original",c.original(),"candidate",c.candidate(),"changed",c.changed(),"locked",c.locked())).toList(),
   "changes",publishedChanges(s));
  workshop.publish(p,"workshop",JSON.toJsonTree(view).getAsJsonObject());
 }
}
