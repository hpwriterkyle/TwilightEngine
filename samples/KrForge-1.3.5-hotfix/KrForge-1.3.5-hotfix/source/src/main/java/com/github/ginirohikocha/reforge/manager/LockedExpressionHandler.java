package com.github.ginirohikocha.reforge.manager;
import github.saukiya.sxitem.data.random.INode;
import org.bukkit.entity.Player;
import java.util.Map;
/** Both legacy policy adapters use the same replay implementation. */
final class LockedExpressionHandler extends cn.krstrengthen.service.LockedExpressionHandler {
 LockedExpressionHandler(Player p, Map<String,INode> m, Map<String,String> l){super(p,m,l);}
 LockedExpressionHandler(Player p, Map<String,INode> m, Map<String,String> l, boolean expand){super(p,m,l,expand);}
 static void appendLockedValue(Map<String,String> locks,String key,String value){var values=new java.util.ArrayList<>(cn.krforge.ForgeRules.slots(locks.get(key)));if(!values.contains(value))values.add(value);locks.put(key,String.join(MULTI_VALUE_SEPARATOR,values));}
}
