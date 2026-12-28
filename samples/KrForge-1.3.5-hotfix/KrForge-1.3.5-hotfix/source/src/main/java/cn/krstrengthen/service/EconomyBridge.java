package cn.krstrengthen.service;
import org.bukkit.OfflinePlayer;
public final class EconomyBridge {
 private EconomyBridge(){}
 public static boolean has(Object e,OfflinePlayer p,double amount){return call(e,p,amount,"has");}
 public static boolean withdraw(Object e,OfflinePlayer p,double amount){return call(e,p,amount,"withdrawPlayer");}
 private static boolean call(Object e,OfflinePlayer p,double amount,String method){if(e==null||p==null)return false;try{Class<?> api=Class.forName("net.milkbowl.vault.economy.Economy");Object result=api.getMethod(method,OfflinePlayer.class,double.class).invoke(e,p,amount);return result instanceof Boolean b?b:result!=null&&(Boolean)result.getClass().getMethod("transactionSuccess").invoke(result);}catch(ReflectiveOperationException ex){throw new IllegalStateException("Vault 经济调用失败",ex);}}
}
