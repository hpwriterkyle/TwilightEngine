package cn.kr.skill.data;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.model.SkillDefinition;
import cn.kr.skill.model.SkillSource;
import cn.kr.skill.model.SkillTrigger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class PlayerDataStore {
    private final KrSkillPlugin plugin;
    private final File file;
    private final YamlConfiguration yaml;
    private final Map<UUID, PlayerSkillData> cache = new HashMap<>();
    private boolean dirty;

    public PlayerDataStore(KrSkillPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "player-data-v2.yml");
        this.yaml = YamlConfiguration.loadConfiguration(file);
        this.yaml.set("schema-version", 2);
    }

    public PlayerSkillData get(UUID uuid) {
        var run=runs.get(uuid);if(run!=null)return run.data();
        org.bukkit.entity.Player online=plugin.getServer().getPlayer(uuid);
        if(online!=null&&cn.kr.skill.KrRogueGuard.isolated(online))return quarantine.computeIfAbsent(uuid,k->new PlayerSkillData());
        return cache.computeIfAbsent(uuid, this::load);
    }

    public void save(UUID uuid) {
        var run=runs.get(uuid);if(run!=null){exportRun(uuid,run.state());run.persist().run();return;}
        org.bukkit.entity.Player online=plugin.getServer().getPlayer(uuid);
        if(online!=null&&cn.kr.skill.KrRogueGuard.isolated(online))return;
        PlayerSkillData data = get(uuid);
        save(uuid, data);
    }

    /** Applies explicitly configured default ownership and persists changes. */
    public boolean syncDefaults(UUID uuid) {
        org.bukkit.entity.Player online=plugin.getServer().getPlayer(uuid);
        if(hasRun(uuid)||(online!=null&&cn.kr.skill.KrRogueGuard.isolated(online)))return false;
        PlayerSkillData data = cache.computeIfAbsent(uuid, this::load);
        boolean changed = false;
        for (SkillDefinition skill : plugin.skills().all()) {
            if (!skill.defaultConfigured()) {
                continue;
            }
            if (skill.defaultOwned()) {
                boolean alreadyOwned = data.learnedSkills().stream()
                        .anyMatch(value -> value != null && value.equalsIgnoreCase(skill.id()));
                if (!alreadyOwned) {
                    data.learnedSkills().add(skill.id());
                    changed = true;
                }
            } else {
                changed |= data.removeSkill(skill.id());
            }
        }
        if (changed) {
            save(uuid, data);
        }
        return changed;
    }

    private void save(UUID uuid, PlayerSkillData data) {
        PlayerSkillCodec.write(yaml.createSection("players."+uuid),data);dirty=true;
    }

    public void save() {
        if (!dirty) {
            return;
        }
        try {
            yaml.save(file);
            dirty = false;
        } catch (IOException exception) {
            plugin.getLogger().warning("Failed to save players.yml: " + exception.getMessage());
        }
    }

    private PlayerSkillData load(UUID uuid) {return PlayerSkillCodec.read(yaml.getConfigurationSection("players."+uuid));}

    private record RunContext(UUID instance,PlayerSkillData data,ConfigurationSection state,Runnable persist) {}
    private final Map<UUID,RunContext> runs=new HashMap<>();
    private final Map<UUID,PlayerSkillData> quarantine=new HashMap<>();
    public boolean hasRun(UUID uuid){return runs.containsKey(uuid);}
    public long runCooldown(UUID uuid,String key){var run=runs.get(uuid);return run==null?0:run.state().getLong("cooldowns."+key);}
    public void runCooldown(UUID uuid,String key,long until){var run=runs.get(uuid);if(run!=null){run.state().set("cooldowns."+key,until);run.persist().run();}}
    public void resetRunCooldowns(UUID id){var run=runs.get(id);if(run!=null){run.state().set("cooldowns",null);run.persist().run();}}
    public void flushRuns(){for(UUID id:new java.util.ArrayList<>(runs.keySet()))save(id);}
    public Object scope(UUID uuid){var run=runs.get(uuid);return run==null?null:run.instance();}
    public void beginRun(UUID uuid,UUID instance,ConfigurationSection state,Runnable persist){
        var old=runs.get(uuid);if(old!=null&&old.instance().equals(instance))return;
        if(old!=null)throw new IllegalStateException("Different KrSkill run already active");
        PlayerSkillData data=PlayerSkillCodec.read(state.getConfigurationSection("data"));
        if(!state.contains("data"))data.deathSpectatorEnabled(false);
        runs.put(uuid,new RunContext(instance,data,state,persist));quarantine.remove(uuid);
        cn.kr.skill.KrRogueGuard.activate(uuid);
        if (plugin.gems() != null) plugin.gems().profileChanged(uuid);
    }
    public void exportRun(UUID uuid,ConfigurationSection state){var run=runs.get(uuid);if(run!=null)PlayerSkillCodec.write(state.createSection("data"),run.data());}
    public void endRun(UUID uuid){runs.remove(uuid);quarantine.remove(uuid);cn.kr.skill.KrRogueGuard.deactivate(uuid);if (plugin.gems() != null) plugin.gems().profileChanged(uuid);}
    public void grantClass(UUID uuid,ConfigurationSection profile){
        var run=runs.get(uuid);if(run==null)throw new IllegalStateException("No local skill profile");
        PlayerSkillData data=PlayerSkillCodec.read(profile);
        if(!profile.contains("settings.death-spectator"))data.deathSpectatorEnabled(false);
        run.state().createSection("profile",profile.getValues(true));
        runs.put(uuid,new RunContext(run.instance(),data,run.state(),run.persist()));save(uuid);if (plugin.gems() != null) plugin.gems().profileChanged(uuid);
    }
    public String equipmentAutoTrigger(UUID uuid){var run=runs.get(uuid);return run==null?"":run.state().getString("profile.equipment-auto-trigger","LEFT");}
    public boolean automaticEquipmentPassives(UUID uuid){var run=runs.get(uuid);return run!=null&&run.state().getBoolean("profile.equipment-passives",true);}
}
