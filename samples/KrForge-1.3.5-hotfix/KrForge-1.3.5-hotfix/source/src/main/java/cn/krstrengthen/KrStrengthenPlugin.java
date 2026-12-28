package cn.krstrengthen;
import cn.krstrengthen.config.PluginConfig;
import cn.krstrengthen.service.*;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import java.io.File;
/** Shared configuration/economy context for migrated strengthening rules. */
public class KrStrengthenPlugin extends JavaPlugin {
 private PluginConfig pluginConfig;private EconomyService economyService;
 private cn.krforge.ForgeConfiguration.Snapshot configuration;
 @Override public void onEnable(){reloadPluginConfig();}
 public cn.krforge.ForgeConfiguration.Snapshot validateConfigurationFiles() throws Exception {
  return cn.krforge.ForgeConfiguration.load(getDataFolder());
 }
 public void initializeConfigurationFiles(){
  try {
   if(cn.krforge.ForgeConfiguration.initialize(getDataFolder(),this::getResource))
    getLogger().info("已拆分重铸/强化/继承配置，原文件已保存到 migration-backup；语言文本位于 config.yml 的 language 下");
   applyConfiguration(validateConfigurationFiles());
  }catch(Exception ex){throw new IllegalStateException("工坊配置加载失败："+ex.getMessage(),ex);}
 }
 public void reloadPluginConfig(){
  try {applyConfiguration(validateConfigurationFiles());hookEconomy();}
  catch(Exception ex){throw new IllegalStateException("工坊配置加载失败："+ex.getMessage(),ex);}
 }
 public void applyConfiguration(cn.krforge.ForgeConfiguration.Snapshot snapshot){configuration=snapshot;pluginConfig=snapshot.strengthening();}
 public org.bukkit.configuration.file.FileConfiguration runtimeConfig(){return configuration.runtime();}
 public org.bukkit.configuration.file.FileConfiguration languageConfig(){return configuration.language();}
 @SuppressWarnings({"rawtypes","unchecked"}) private void hookEconomy(){Object provider=null;if(getServer().getPluginManager().isPluginEnabled("Vault")){try{Class api=Class.forName("net.milkbowl.vault.economy.Economy");var registration=getServer().getServicesManager().getRegistration(api);if(registration!=null)provider=registration.getProvider();}catch(ClassNotFoundException ex){getLogger().warning("Vault API 不可用");}}economyService=new EconomyService(provider);}
 public PluginConfig pluginConfig(){return pluginConfig;}
 public EconomyService economyService(){return economyService;}
 public boolean isEconomyAvailable(){return economyService!=null&&economyService.isAvailable();}
 public boolean hasEconomy(OfflinePlayer p,double amount){return EconomyBridge.has(economyService.economy(),p,amount);}
 public boolean withdrawEconomy(OfflinePlayer p,double amount){return EconomyBridge.withdraw(economyService.economy(),p,amount);}
}
