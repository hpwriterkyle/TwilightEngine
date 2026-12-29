package cn.kr.skill;

import cn.kr.skill.command.KrSkillCommand;
import cn.kr.skill.command.SvNowCommand;
import cn.kr.skill.command.SvSettingCommand;
import cn.kr.skill.config.SkillRegistry;
import cn.kr.skill.data.PlayerDataStore;
import cn.kr.skill.gui.SkillGuiListener;
import cn.kr.skill.gui.SkillGuiService;
import cn.kr.skill.listener.DeathSpectatorListener;
import cn.kr.skill.listener.PlayerDataListener;
import cn.kr.skill.listener.SkillBookListener;
import cn.kr.skill.listener.SkillTriggerListener;
import cn.kr.skill.service.ActionBarService;
import cn.kr.skill.service.SkillHudService;
import cn.kr.skill.service.SkillBookService;
import cn.kr.skill.service.PassiveSkillService;
import cn.kr.skill.service.SkillCastService;
import cn.kr.skill.service.SkillSummonService;
import cn.kr.skill.service.AutoAttackService;
import cn.kr.skill.scroll.SkillScrollService;
import cn.kr.skill.scroll.SkillScrollListener;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;

public final class KrSkillPlugin extends JavaPlugin {
    private cn.kr.skill.gem.GemService gems;
    public cn.kr.skill.gem.GemService gems() { return gems; }
    private dev.twilight.bukkit.api.TwilightModules.Endpoint views;
    public dev.twilight.bukkit.api.TwilightModules.Endpoint views() { return views; }
    private cn.kr.skill.job.JobUiService jobUi;
    public cn.kr.skill.job.JobUiService jobUi() { return jobUi; }
    private cn.kr.skill.job.JobService jobService;
    public cn.kr.skill.job.JobService jobs() { return jobService; }
    private cn.kr.skill.weapon.BasicAttackService basicAttackService;
    public cn.kr.skill.weapon.BasicAttackService basicAttacks() { return basicAttackService; }
    private cn.kr.skill.weapon.WeaponService weaponService;
    public cn.kr.skill.weapon.WeaponService weapons() { return weaponService; }
    private cn.kr.skill.mechanism.MechanismService mechanismService;
    public cn.kr.skill.mechanism.MechanismService mechanisms() { return mechanismService; }
    private SkillRegistry skillRegistry;
    private PlayerDataStore dataStore;
    private SkillCastService castService;
    private SkillGuiService guiService;
    private PassiveSkillService passiveService;
    private DeathSpectatorListener deathSpectatorListener;
    private ActionBarService actionBarService;
    private SkillHudService skillHudService;
    private cn.kr.skill.service.CombatHudService combatHudService;
    public cn.kr.skill.service.CombatHudService combatHud() { return combatHudService; }
    private SkillBookService bookService;
    private SkillScrollService scrollService;
    private SkillSummonService summonService;
    private BukkitTask dataFlushTask;
    private AutoAttackService autoAttackService;
    private cn.kr.skill.combat.CombatService combatService;
    public cn.kr.skill.combat.CombatService combat() { return combatService; }

    @Override
    public void onEnable() {
        getServer().getScheduler().runTask(this, this::registerKrRogueHook);
        saveDefaultConfig();
        if (!new java.io.File(getDataFolder(), "examples/mythicmobs/KrSkill-Roll.yml").exists())
            saveResource("examples/mythicmobs/KrSkill-Roll.yml", false);
        if (!new java.io.File(getDataFolder(), "examples/mythicmobs/KrSkill-Mechanisms.yml").exists())
            saveResource("examples/mythicmobs/KrSkill-Mechanisms.yml", false);
        for (String resource : List.of("examples/gems/unique-inscriptions.yml", "examples/gems/rage-gems.yml", "examples/gems/gems.yml", "examples/gems/README.txt", "examples/gems/sx-item.yml", "examples/gems/mythic-skills.yml", "examples/gems/default-active.yml", "examples/gems/default-ultimate.yml", "examples/mythicmobs/KrSkill-Gems.yml")) if (!new java.io.File(getDataFolder(), resource).exists()) saveResource(resource, false);
        reloadServices();
        jobUi = new cn.kr.skill.job.JobUiService(this);
        views = jobUi.register(java.util.Objects.requireNonNull(
                getServer().getServicesManager().load(dev.twilight.bukkit.api.TwilightModules.class), "TwilightEngine with server HTML required"));
        jobUi.start();

        KrSkillCommand command = new KrSkillCommand(this);
        getCommand("krskill").setExecutor(command);
        getCommand("krskill").setTabCompleter(command);
        getCommand("svnow").setExecutor(new SvNowCommand(this));
        getCommand("svsetting").setExecutor(new SvSettingCommand(this));

        getServer().getPluginManager().registerEvents(new SkillTriggerListener(this), this);
        getServer().getPluginManager().registerEvents(new cn.kr.skill.weapon.WeaponListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerDataListener(this), this);
        getServer().getPluginManager().registerEvents(new SkillGuiListener(this), this);
        this.bookService = new SkillBookService(this);
        getServer().getPluginManager().registerEvents(new SkillBookListener(this), this);
        this.scrollService = new SkillScrollService(this);
        getServer().getPluginManager().registerEvents(new SkillScrollListener(this), this);
        this.summonService = new SkillSummonService(this);
        getServer().getPluginManager().registerEvents(summonService, this);
        this.deathSpectatorListener = new DeathSpectatorListener(this);
        getServer().getPluginManager().registerEvents(deathSpectatorListener, this);
        this.passiveService = new PassiveSkillService(this);
        getServer().getPluginManager().registerEvents(passiveService, this);
        passiveService.start();
        if (getServer().getPluginManager().isPluginEnabled("AttributePlus")) {
            var stamina = new cn.kr.skill.combat.StaminaService(this);
            combatService = new cn.kr.skill.combat.CombatService(this, stamina);
            getServer().getPluginManager().registerEvents(combatService, this);
            new cn.kr.skill.combat.AttributeShieldListener(combatService).register(this);
            combatService.start();
        } else getLogger().warning("AttributePlus is unavailable; stamina, custom blocking and rolling are disabled.");
        mechanismService = new cn.kr.skill.mechanism.MechanismService(this);
        mechanismService.start();
        this.actionBarService = new ActionBarService(this);
        actionBarService.start();
        autoAttackService = new AutoAttackService(this);
        autoAttackService.start();
        this.skillHudService = new SkillHudService(this);
        skillHudService.start();
        combatHudService = new cn.kr.skill.service.CombatHudService(this);
        combatHudService.start();
    }

    @Override
    public void onDisable() {
        if (gems != null) gems.stop();
        if (mechanismService != null) mechanismService.stop();
        if (jobUi != null) jobUi.stop();
        if (combatService != null) combatService.stop();
        if (autoAttackService != null) autoAttackService.stop();
        if(castService!=null)castService.invalidatePending();
        if(jobService!=null)jobService.cancelAll();
        if(dataStore!=null)dataStore.flushRuns();
        if (passiveService != null) {
            passiveService.stop();
        }
        if (summonService != null) {
            summonService.stop();
        }
        if (deathSpectatorListener != null) {
            deathSpectatorListener.cancelAll();
        }
        if (actionBarService != null) {
            actionBarService.stop();
        }
        if (skillHudService != null) skillHudService.stop();
        if (combatHudService != null) combatHudService.stop();
        if (views != null) views.close();
        if (dataStore != null) {
            dataStore.save();
        }
        if (dataFlushTask != null) {
            dataFlushTask.cancel();
            dataFlushTask = null;
        }
    }

    public void reloadServices() {
        if (mechanismService != null) mechanismService.reset();
        if (jobUi != null) jobUi.invalidate();
        if (summonService != null) {
            summonService.stop();
        }
        reloadConfig();
        migrateLegacyManaConfig();
        migrateCombatConfig();
        if (combatService != null) combatService.reload();
        this.skillRegistry = new SkillRegistry(this);
        if (mechanismService != null) mechanismService.reloadSkillRules();
        if (this.dataStore != null) {
            this.dataStore.save();
        }
        if(this.dataStore==null)this.dataStore = new PlayerDataStore(this);
        for (Player player : Bukkit.getOnlinePlayers()) {
            this.dataStore.syncDefaults(player.getUniqueId());
        }
        if(castService!=null)castService.invalidatePending();
        this.castService = new SkillCastService(this);
        this.guiService = new SkillGuiService(this);
        if (jobService == null) {
            jobService = new cn.kr.skill.job.JobService(this);
            getServer().getPluginManager().registerEvents(jobService, this);
        } else jobService.reload();
        if (gems == null) { gems = new cn.kr.skill.gem.GemService(this); gems.start(); } else gems.reload();
        if (basicAttackService == null) {
            if (!new java.io.File(getDataFolder(), "BasicAttacks").exists()) saveResource("BasicAttacks/examples.yml", false);
            basicAttackService = new cn.kr.skill.weapon.BasicAttackService(this);
            getServer().getPluginManager().registerEvents(basicAttackService, this);
        } else basicAttackService.reload();
        if (weaponService == null) {
            if (!new java.io.File(getDataFolder(), "Weapon").exists()) saveResource("Weapon/examples.yml", false);
            weaponService = new cn.kr.skill.weapon.WeaponService(this);
        } else weaponService.reload();
        if (this.scrollService != null) {
            this.scrollService.reload();
        }
        if (passiveService != null) {
            passiveService.stop();
            passiveService.start();
        }
        if (actionBarService != null) {
            actionBarService.stop();
            actionBarService.start();
        }
        startDataFlushTask();
        // A KrRogue reload can replace the ServicesManager provider. Reconnect
        // on every KrSkill reload instead of relying on the one-time enable task.
        reconnectKrRogueHook();
    }

    private void migrateCombatConfig() {
        boolean changed = false;
        // Preserve customized values from the pre-direction roll configuration.
        if (!getConfig().contains("combat.roll.global-cooldown-ticks", true)) {
            getConfig().set("combat.roll.global-cooldown-ticks", getConfig().getLong("combat.roll.cooldown-ticks", 16));
            changed = true;
        }
        for (String direction : List.of("forward", "back", "left", "right")) {
            String path = "combat.roll.directions." + direction + ".x";
            if (!getConfig().contains(path, true)) {
                getConfig().set(path, getConfig().getDouble("combat.roll.speed", 0.9)); changed = true;
            }
        }
        for (String obsolete : List.of("combat.roll.speed", "combat.roll.cooldown-ticks", "combat.roll.animation")) {
            if (getConfig().contains(obsolete, true)) { getConfig().set(obsolete, null); changed = true; }
        }
        var defaults = getConfig().getDefaults();
        if (defaults != null) for (String section : List.of("stamina", "combat")) {
            var values = defaults.getConfigurationSection(section);
            if (values == null) continue;
            for (String key : values.getKeys(true)) {
                String path = section + "." + key;
                if (!values.isConfigurationSection(key) && !getConfig().contains(path, true)) {
                    getConfig().set(path, values.get(key)); changed = true;
                }
            }
        }
        String text = getConfig().getString("actionbar.text", "");
        if (!text.isBlank() && !text.contains("%ap_jlnow") && !text.contains("%attributeplus_jlnow")) {
            getConfig().set("actionbar.text", text + " &8| &a精力 &f%ap_jlnow:max%&7/&f%ap_jlmax:max%"); changed = true;
        }
        if (changed) saveConfig();
    }

    private void startDataFlushTask() {
        if (dataFlushTask != null) {
            dataFlushTask.cancel();
        }
        long interval = Math.max(20L, getConfig().getLong("storage.flush-interval-ticks", 600L));
        dataFlushTask = getServer().getScheduler().runTaskTimer(this, () -> {
            if (dataStore != null) {
                dataStore.save();
            }
        }, interval, interval);
    }

    private void migrateLegacyManaConfig() {
        boolean changed = false;
        String manaSource = getConfig().getString("resources.mana-source", "");
        if ("AUTO".equalsIgnoreCase(manaSource.trim())
                || "SKILLSYSTEM".equalsIgnoreCase(manaSource.trim())
                || "SKILL_SYSTEM".equalsIgnoreCase(manaSource.trim())) {
            getConfig().set("resources.mana-source", "PAPI");
            changed = true;
        }
        String manaPlaceholder = getConfig().getString("resources.mana-placeholder", "");
        if ("%ap_mana%".equalsIgnoreCase(manaPlaceholder.trim())) {
            getConfig().set("resources.mana-placeholder", "%ap_mlnow:max%");
            changed = true;
        }

        List<String> consumeCommands = getConfig().getStringList("resources.mana-consume-commands");
        if (isLegacyManaCommand(consumeCommands)) {
            getConfig().set("resources.mana-consume-commands", List.of());
            changed = true;
        }

        if (!getConfig().contains("resources.mana-attribute-source")) {
            getConfig().set("resources.mana-attribute-source", "永夜-魔力当前");
            changed = true;
        }

        String actionBarText = getConfig().getString("actionbar.text", "");
        if (actionBarText.contains("%ap_mana%")) {
            getConfig().set("actionbar.text", actionBarText.replace("%ap_mana%", "%ap_mlnow:max%"));
            changed = true;
        }

        if (changed) {
            saveConfig();
            getLogger().info("Migrated the legacy mana variable to %ap_mlnow:max%.");
        }
    }

    private boolean isLegacyManaCommand(List<String> commands) {
        if (commands.size() != 1 || commands.get(0) == null) {
            return false;
        }
        String command = commands.get(0).trim();
        if (command.startsWith("/")) {
            command = command.substring(1).trim();
        }
        return command.equalsIgnoreCase("ap variable set %player% mana %next%")
                || command.equalsIgnoreCase("ap variable set %player% mlnow %next%");
    }

    public SkillRegistry skills() {
        return skillRegistry;
    }

    public PlayerDataStore data() {
        return dataStore;
    }

    public SkillCastService caster() {
        return castService;
    }

    public SkillGuiService gui() {
        return guiService;
    }

    public SkillBookService book() {
        return bookService;
    }

    public SkillScrollService scrolls() { return scrollService; }

    public PassiveSkillService passives() { return passiveService; }

    public SkillSummonService summons() { return summonService; }

    public DeathSpectatorListener deathSpectator() { return deathSpectatorListener; }

    public String msg(String key) {
        return color(getConfig().getString("messages." + key, key));
    }

    public String prefixed(String key) {
        return color(getConfig().getString("messages.prefix", "") + getConfig().getString("messages." + key, key));
    }

    public String color(String text) {
        return org.bukkit.ChatColor.translateAlternateColorCodes('&', text == null ? "" : text);
    }

    public void reconnectKrRogueHook() {
        registerKrRogueHook();
    }

    private void registerKrRogueHook() {
        if (!getServer().getPluginManager().isPluginEnabled("KrRogue")) return;
        // Replace only this plugin's RunSkill provider. The isolation bridge is
        // registered once, so repeated reloads do not accumulate callbacks.
        for(var registration:getServer().getServicesManager().getRegistrations(cn.kr.rogue.api.RunSkillHook.class))if(registration.getPlugin()==this)getServer().getServicesManager().unregister(cn.kr.rogue.api.RunSkillHook.class, registration.getProvider());
        registerRunSkillHook();
        boolean isolationAlreadyRegistered=getServer().getServicesManager().getRegistrations(cn.kr.rogue.api.QueDPIsolationHook.class).stream()
            .anyMatch(r->r.getPlugin()==this);
        if(isolationAlreadyRegistered)return;
        getServer().getServicesManager().register(cn.kr.rogue.api.QueDPIsolationHook.class,
            new cn.kr.rogue.api.QueDPIsolationHook() {
                public void enter(java.util.UUID id, java.util.UUID instance) {
                    org.bukkit.entity.Player p = getServer().getPlayer(id); if (p == null) return;
                    if(!dataStore.hasRun(id)){passiveService.isolate(p);summonService.reconcile(p, java.util.Set.of());castService.changeScope(id);}
                }
                public void leave(java.util.UUID id, java.util.UUID instance) {
                    org.bukkit.entity.Player p = getServer().getPlayer(id); if (p == null) return;
                    if(dataStore.hasRun(id))removeRunSkills(id);
                }
            }, this, org.bukkit.plugin.ServicePriority.Normal);
    }

    private void removeRunSkills(java.util.UUID id){
        if(jobService!=null)jobService.cancelCast(id);
        org.bukkit.entity.Player p=getServer().getPlayer(id);
        if(p!=null){passiveService.isolate(p);summonService.reconcile(p,java.util.Set.of());}
        castService.changeScope(id);dataStore.endRun(id);
    }
    private void registerRunSkillHook(){
        for(var registration:getServer().getServicesManager().getRegistrations(cn.kr.rogue.api.ProfessionHook.class))if(registration.getPlugin()==this)getServer().getServicesManager().unregister(cn.kr.rogue.api.ProfessionHook.class,registration.getProvider());
        getServer().getServicesManager().register(cn.kr.rogue.api.ProfessionHook.class,new cn.kr.rogue.api.ProfessionHook(){
            public java.util.List<cn.kr.rogue.api.ProfessionHook.Profession> professions(){return jobs().ids().stream().map(id->jobs().get(id).orElseThrow()).map(j->new cn.kr.rogue.api.ProfessionHook.Profession(j.id(),j.name(),j.description())).toList();}
            public String selected(org.bukkit.entity.Player player){var job=jobs().current(player);return job==null?"":job.id();}
            public boolean select(org.bukkit.entity.Player player,String id){return jobs().set(player,id);}
            public void exportSelected(org.bukkit.entity.Player player,org.bukkit.configuration.ConfigurationSection target){
                if(cn.kr.skill.KrRogueGuard.isolated(player))throw new IllegalStateException("Cannot export an isolated profile");
                var job=jobs().current(player);if(job==null)throw new IllegalStateException("No selected profession");
                var source=data().get(player.getUniqueId());
                var clean=new cn.kr.skill.data.PlayerSkillData();clean.jobId(job.id());clean.jobActive(source.jobActive());
                clean.jobBindingsInitialized(source.jobBindingsInitialized());
                source.jobBindings().forEach(clean::jobBind);
                clean.deathSpectatorEnabled(false);
                cn.kr.skill.data.PlayerSkillCodec.write(target,clean);
            }
        },this,org.bukkit.plugin.ServicePriority.Normal);


        getServer().getServicesManager().register(cn.kr.rogue.api.RunSkillHook.class,new cn.kr.rogue.api.RunSkillHook(){
            public void load(java.util.UUID id,java.util.UUID instance,org.bukkit.configuration.ConfigurationSection state,Runnable persist){
                if(!dataStore.hasRun(id))castService.changeScope(id);
                dataStore.beginRun(id,instance,state,persist);
            }
            public void openMenu(java.util.UUID id){var player=getServer().getPlayer(id);if(player==null||!dataStore.hasRun(id))throw new IllegalStateException("No local skill profile");guiService.openMain(player);}
            public void openMenu(java.util.UUID id,java.util.UUID instance,org.bukkit.configuration.ConfigurationSection state,Runnable persist){
                var player=getServer().getPlayer(id);if(player==null)throw new IllegalStateException("Player is offline");
                load(id,instance,state,persist);
                guiService.openMain(player);
            }
            public void save(java.util.UUID id,org.bukkit.configuration.ConfigurationSection state){dataStore.exportRun(id,state);}
            public void remove(java.util.UUID id){if(dataStore.hasRun(id))removeRunSkills(id);}
            public void validateClass(org.bukkit.configuration.ConfigurationSection profile){
                var data=cn.kr.skill.data.PlayerSkillCodec.read(profile);
                if(!data.jobId().isBlank() && jobs().get(data.jobId()).isEmpty())throw new IllegalArgumentException("Unknown KrSkill profession: "+data.jobId());
                java.util.Set<String> ids=new java.util.HashSet<>(data.learnedSkills());ids.addAll(data.boundSkillIds());ids.addAll(data.equippedPassiveSkillIds());
                for(String id:ids)if(skills().get(id).isEmpty())throw new IllegalArgumentException("Unknown KrSkill class skill: "+id);
                var triggers=profile.getConfigurationSection("bindings");
                if(triggers!=null)for(String source:triggers.getKeys(false)){
                    if(!java.util.Set.of("learned","equipment").contains(source))throw new IllegalArgumentException("Invalid skill binding source: "+source);
                    var bindings=triggers.getConfigurationSection(source);if(bindings!=null)for(String trigger:bindings.getKeys(false))if(cn.kr.skill.model.SkillTrigger.parse(trigger).isEmpty())throw new IllegalArgumentException("Invalid trigger: "+trigger);
                }
                for(String id:data.bindings(cn.kr.skill.model.SkillSource.LEARNED).values())if(data.learnedSkills().stream().noneMatch(learned->learned.equalsIgnoreCase(id)))throw new IllegalArgumentException("Class binding not in learned list: "+id);
                String trigger=profile.getString("equipment-auto-trigger","LEFT");if(!trigger.isBlank()&&cn.kr.skill.model.SkillTrigger.parse(trigger).isEmpty())throw new IllegalArgumentException("Invalid equipment-auto-trigger");
            }
            public void grantClass(java.util.UUID id,org.bukkit.configuration.ConfigurationSection profile){validateClass(profile);dataStore.grantClass(id,profile);}
        },this,org.bukkit.plugin.ServicePriority.Normal);
    }
}
