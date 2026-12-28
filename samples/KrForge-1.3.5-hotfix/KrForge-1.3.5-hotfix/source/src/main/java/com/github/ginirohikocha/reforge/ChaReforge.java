package com.github.ginirohikocha.reforge;

import com.github.ginirohikocha.reforge.cache.ConfigCache;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.HandlerList;
import cn.krstrengthen.KrStrengthenPlugin;

import java.io.File;

public final class ChaReforge extends KrStrengthenPlugin {
    public static ChaReforge instance;

    private static PluginConfig configYaml;
    private static PluginLang langYaml;
    private static PluginLog log;
    private cn.krforge.ForgeMenu forgeMenu;

    @Override
    public void onLoad() {
        instance = this;
        cn.krforge.ForgeBootstrap.migrate(this);
        initializeConfigurationFiles();
        configYaml = new PluginConfig(this);
        langYaml = new PluginLang(this);
        log = new PluginLog(this);
        log.setDebug(configYaml.getBoolean("debug"));
    }

    @Override
    public void onEnable() {
        for (String old : new String[]{"ChaReforge","KrReforge","KrStrengthen","KrStrenghthen"}) {
            if (getServer().getPluginManager().getPlugin(old)!=null) {getLogger().severe("请先移除旧插件 " + old + "，避免同时修改装备");getServer().getPluginManager().disablePlugin(this);return;}
        }
        super.onEnable();
        log.banner();
        ConfigCache.load();
        forgeMenu = new cn.krforge.ForgeMenu(this);
        Bukkit.getPluginManager().registerEvents(forgeMenu, this);
        org.bukkit.command.CommandExecutor command = (sender, cmd, label, args) -> {
            if (cn.krforge.ForgeBootstrap.admin(this,sender,args)) return true;
            if (args.length>0 && args[0].equalsIgnoreCase("reload")) {
                if (!sender.hasPermission("krforge.admin")) {sender.sendMessage("§c没有权限");return true;}
                cn.krforge.ForgeConfiguration.Snapshot pending;
                try { pending = validateConfigurationFiles(); }
                catch(Exception ex){sender.sendMessage("§c配置校验失败："+ex.getMessage());return true;}
                forgeMenu.shutdown();
                applyConfiguration(pending);
                reloadViews();
                forgeMenu = new cn.krforge.ForgeMenu(this);
                org.bukkit.event.HandlerList.unregisterAll(this);
                Bukkit.getPluginManager().registerEvents(forgeMenu,this);
                sender.sendMessage("§aKrForge 已重载");return true;
            }
            if(sender instanceof org.bukkit.entity.Player p) forgeMenu.open(p,cmd.getName().equalsIgnoreCase("krstrengthen")||args.length>0&&args[0].equalsIgnoreCase("strengthen")?1:args.length>0&&args[0].equalsIgnoreCase("inherit")?2:0);
            else sender.sendMessage("请由玩家打开工坊");
            return true;
        };
        for (String name : new String[]{"krforge","ChaReforge","krstrengthen"}) getCommand(name).setExecutor(command);
        log.enabled();
    }

    @Override
    public void onDisable() {
        if (forgeMenu != null) forgeMenu.shutdown();
        HandlerList.unregisterAll(this);
        if (log!=null) log.disabled();
    }

    public static void reload() {
        instance.reloadPluginConfig();
        reloadViews();
    }

    private static void reloadViews() {
        langYaml.reload();
        log.setDebug(configYaml.getBoolean("debug"));
        ConfigCache.load();
    }

    public static PluginConfig getConfigYaml() {
        return configYaml;
    }

    public static PluginLang getLangYaml() {
        return langYaml;
    }

    public static PluginLog getLog() {
        return log;
    }

    private static void saveResourceIfMissing(String name) {
        File file = new File(instance.getDataFolder(), name);
        if (!file.exists()) {
            instance.saveResource(name, false);
        }
    }

    public static final class PluginConfig {
        private final ChaReforge plugin;

        private PluginConfig(ChaReforge plugin) {
            this.plugin = plugin;
        }

        public void reload() {
            plugin.reloadPluginConfig();
        }

        public boolean getBoolean(String path) {
            return getConfig().getBoolean(path);
        }

        public FileConfiguration getConfig() {
            return plugin.runtimeConfig();
        }
    }

    public static final class PluginLang {
        private final ChaReforge plugin;
        private FileConfiguration config;

        private PluginLang(ChaReforge plugin) {
            this.plugin = plugin;
            reload();
        }

        public void reload() {
            config = plugin.languageConfig();
        }

        public String getLang(String key) {
            return config.getString(key, "缺少语言: " + key);
        }
    }

    public static final class PluginLog {
        private final ChaReforge plugin;
        private boolean debug;

        private PluginLog(ChaReforge plugin) {
            this.plugin = plugin;
        }

        public void setDebug(boolean debug) {
            this.debug = debug;
        }

        public void banner() {
            plugin.getLogger().info("ChaReforge loading");
        }

        public void enabled() {
            plugin.getLogger().info("ChaReforge enabled");
        }

        public void disabled() {
            plugin.getLogger().info("ChaReforge disabled");
        }

        public void debug(String message) {
            if (debug) {
                plugin.getLogger().info(message);
            }
        }

        public void warning(String message) {
            plugin.getLogger().warning(message);
        }

        public void error(Throwable throwable) {
            plugin.getLogger().warning(throwable.getMessage());
            throwable.printStackTrace();
        }
    }
}



