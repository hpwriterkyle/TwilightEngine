package cn.krstrengthen.service;
import cn.krstrengthen.KrStrengthenPlugin;
import cn.krforge.StableRenderer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import java.util.*;
/** Compatibility facade. All display changes use the unified renderer. */
public final class SxItemRegenerateService {
 private final KrStrengthenPlugin plugin;
 public SxItemRegenerateService(KrStrengthenPlugin p,SxItemNbtService n){plugin=p;}
 public ItemStack regenerate(Player p,ItemStack i,String key,int level){try{return StableRenderer.change(p,i,Map.of(key,String.valueOf(level)));}catch(Exception e){p.sendMessage("§c"+e.getMessage());plugin.getLogger().warning(e.toString());return null;}}
 public ItemStack regenerateRandomLevel(Player p,ItemStack i,String key,int old,int next,Map<String,String> updates){try{return StableRenderer.change(p,i,updates);}catch(Exception e){p.sendMessage("§c"+e.getMessage());plugin.getLogger().warning("升阶生成失败: "+e);return null;}}
}
