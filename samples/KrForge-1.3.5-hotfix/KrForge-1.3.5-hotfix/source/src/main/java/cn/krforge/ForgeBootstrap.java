package cn.krforge;
import com.github.ginirohikocha.reforge.ChaReforge;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.command.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import java.io.*;
import java.nio.file.*;
import java.util.*;
public final class ForgeBootstrap {
 private ForgeBootstrap(){}
 public static void migrate(ChaReforge p){
  File target=new File(p.getDataFolder(),"config.yml");if(target.exists())return;
  p.saveDefaultConfig();var merged=YamlConfiguration.loadConfiguration(target);var sources=new ArrayList<String>();
  File parent=p.getDataFolder().getParentFile();
  for(String name:new String[]{"ChaReforge","KrReforge","KrStrengthen","KrStrenghthen"}){
   File source=new File(new File(parent,name),"config.yml");if(!source.isFile())continue;
   try{var input=new YamlConfiguration();input.load(source);File backup=new File(p.getDataFolder(),"migration-backup/"+name+"-config.yml");Files.createDirectories(backup.toPath().getParent());Files.copy(source.toPath(),backup.toPath());
    for(var e:input.getValues(true).entrySet())if(!(e.getValue() instanceof org.bukkit.configuration.ConfigurationSection))merged.set(e.getKey(),e.getValue());sources.add(source.getAbsolutePath());
    File language=new File(source.getParentFile(),"lang.yml");if(language.isFile()&&!new File(p.getDataFolder(),"lang.yml").exists())Files.copy(language.toPath(),new File(p.getDataFolder(),"lang.yml").toPath());
    File upgrade=new File(source.getParentFile(),"upgrade-stones.yml");if(upgrade.isFile()&&!new File(p.getDataFolder(),"upgrade-stones.yml").exists())Files.copy(upgrade.toPath(),new File(p.getDataFolder(),"upgrade-stones.yml").toPath());
   }catch(Exception ex){throw new IllegalStateException("旧配置迁移失败: "+source,ex);}
  }
  merged.set("config-version",null); // imported/default seed is split by ForgeConfiguration next
  try{merged.save(target);Files.writeString(new File(p.getDataFolder(),"migration-report.txt").toPath(),"KrForge 配置导入来源：\n"+(sources.isEmpty()?"使用随附的部分配置默认值":String.join("\n",sources))+"\n旧目录未修改。物品在首次操作前严格校验，不随机补全。\n");}catch(IOException ex){throw new IllegalStateException(ex);}
 }
 public static boolean admin(ChaReforge p,CommandSender sender,String[] args){
  if(args.length==0)return false;String cmd=args[0].toLowerCase(java.util.Locale.ROOT);if(!Set.of("give","inspect","reset").contains(cmd))return false;
  if(!sender.hasPermission("krforge.admin")){sender.sendMessage("§c没有权限");return true;}
  if(!(sender instanceof Player player)){sender.sendMessage("请由玩家执行");return true;}
  try{switch(cmd){case "give"->{if(args.length<2)throw new IllegalArgumentException("用法：/krforge give lock|inherit|relic-inherit [数量]");String type=args[1];if(!Set.of("lock","inherit","relic-inherit").contains(type))throw new IllegalArgumentException("未知道具类型");int count=args.length>2?Integer.parseInt(args[2]):1;if(count<1||count>64)throw new IllegalArgumentException("数量范围 1–64");if(player.getInventory().firstEmpty()<0)throw new IllegalArgumentException("请留出背包空格");String config=type.equals("lock")?"lock-item":type+"-item";String def=switch(type){case "lock"->"词条锁定石";case "inherit"->"强化继承石";default->"遗物继承石";};var item=new ItemStack(type.equals("lock")?Material.TRIPWIRE_HOOK:Material.NETHER_STAR,count);var meta=item.getItemMeta();meta.setDisplayName("§6"+p.runtimeConfig().getString("forge."+config,def));meta.getPersistentDataContainer().set(new NamespacedKey(p,"material"),PersistentDataType.STRING,config);item.setItemMeta(meta);player.getInventory().addItem(item);sender.sendMessage("§a已发放道具");}
   case "inspect"->{ItemStack item=player.getInventory().getItemInMainHand();var state=ItemState.read(item);sender.sendMessage("§e模板："+state.template()+" · Lock 键数："+state.locks().size());StableRenderer.prepare(player,item);sender.sendMessage("§a可准确回放；未改变物品");}
   case "reset"->{ItemStack item=player.getInventory().getItemInMainHand();player.getInventory().setItemInMainHand(StableRenderer.change(player,item,Map.of("强化系数","0")));sender.sendMessage("§a强化系数已归零并同步显示");}
  }}catch(Exception ex){sender.sendMessage("§c"+ex.getMessage());}return true;
 }
}
