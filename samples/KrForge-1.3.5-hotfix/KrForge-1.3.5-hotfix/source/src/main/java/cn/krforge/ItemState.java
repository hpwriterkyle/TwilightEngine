package cn.krforge;
import com.github.ginirohikocha.reforge.manager.ReforgeManager;
import github.saukiya.sxitem.SXItem;
import org.bukkit.inventory.ItemStack;
import java.util.*;
public record ItemState(String template,Map<String,String> locks) {
 public ItemState { locks=Collections.unmodifiableMap(new LinkedHashMap<>(locks)); }
 public static ItemState read(ItemStack i){if(i==null||i.getAmount()!=1)throw new IllegalArgumentException("请放入单件 SX-Item 装备");String key=SXItem.getItemManager().getItemKey(i);if(key==null||SXItem.getItemManager().getGenerator(i)==null)throw new IllegalArgumentException("无法识别 SX-Item 模板");return new ItemState(key,ReforgeManager.readLockData(i));}
}
