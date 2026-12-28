package cn.kr.skill.data;
import cn.kr.skill.model.*;
import org.bukkit.configuration.ConfigurationSection;
import java.util.*;

/** Same codec for canonical data and temporary KrRogue profiles. */
public final class PlayerSkillCodec {
    private PlayerSkillCodec() {}
    public static void write(ConfigurationSection yaml,PlayerSkillData data) {
        for(String key:new java.util.HashSet<>(yaml.getKeys(false)))yaml.set(key,null);
        data.rememberLoadout();
        yaml.set("gems.extracted-defaults", data.extractedDefaults().stream().sorted().toList());
        yaml.set("basic-attacks.owned", data.basicAttacks().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList());
        data.basicAttackBindings().forEach((type, id) -> yaml.set("basic-attacks.equipped." + encode(type), id));
        data.gemItems().forEach((id, item) -> yaml.set("gems.items." + encode(id), item));
        data.defaultGemItems().forEach((id, item) -> yaml.set("gems.defaults." + encode(id), item));
        data.gemBindings().forEach((id, value) -> yaml.set("gems.bindings." + encode(id), value));
        yaml.set("learned", data.learnedSkills().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList());
        yaml.set("job.skill-points", data.skillPoints());
        for (var entry : data.jobSkillLevels().entrySet()) {
            String key = Base64.getUrlEncoder().withoutPadding().encodeToString(entry.getKey().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            yaml.set("job.skill-levels." + key, entry.getValue());
        }
        yaml.set("job.id", data.jobId());
        yaml.set("job.active", data.jobActive());
        yaml.set("job.bindings-initialized", data.jobBindingsInitialized());
        for (Map.Entry<SkillTrigger, String> entry : data.jobBindings().entrySet()) {
            yaml.set("job.bindings." + entry.getKey().name(), entry.getValue());
        }
        for (var entry : data.loadouts().entrySet()) {
            String base = "job.loadouts." + encode(entry.getKey());
            var saved = entry.getValue();
            yaml.set(base + ".active", saved.active());
            yaml.set(base + ".initialized", saved.initialized());
            saved.jobs().forEach((trigger, id) -> yaml.set(base + ".bindings." + trigger.name(), id));
            saved.sources().forEach((source, values) -> values.forEach((trigger, id) -> yaml.set(base + ".sources." + source.name() + "." + trigger.name(), id)));
        }
        yaml.set("inscriptions.version", 1);
        yaml.set("inscriptions.unlocked", data.unlockedInscriptions().stream().sorted().toList());
        for (int i = 0; i < PlayerSkillData.INSCRIPTION_SLOTS; i++) yaml.set("inscriptions.slots." + i, data.inscription(i));
        data.inscriptionLevels().forEach((id, level) -> yaml.set("inscriptions.levels." + encode(id), level));
        yaml.set("scrolls.completed", data.completedScrollTasks().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList());
        yaml.set("scrolls.active", data.activeScrollTasks().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList());
        for (Map.Entry<String, Integer> entry : data.scrollProgress().entrySet()) {
            yaml.set("scrolls.progress." + entry.getKey(), entry.getValue());
        }
        yaml.set("passives.main", data.mainPassive());
        for (int i = 0; i < 4; i++) {
            yaml.set("passives.associate." + i, data.associatePassive(i));
        }
        for (int i = 0; i < 3; i++) yaml.set("passives.jewelry." + i, data.jewelryPassive(i));
        for (int i = 0; i < 3; i++) yaml.set("passives.jewelry-items." + i, data.jewelryItem(i));
        for (int i = 0; i < 6; i++) yaml.set("passives.soul." + i, data.soulPassive(i));
        yaml.set("passives.final", data.finalPassive());
        yaml.set("settings.cast-messages", data.showCastMessages());
        yaml.set("settings.cooldown-messages", data.showCooldownMessages());
        yaml.set("settings.death-spectator", data.deathSpectatorEnabled());
        yaml.set("settings.auto-attack.enabled", data.autoAttackEnabled());
        for (int i = 0; i < 2; i++) {
            yaml.set("settings.auto-attack.items." + i, data.autoUseItem(i));
            yaml.set("settings.auto-attack.conditions." + i + ".type", data.autoUseCondition(i));
            yaml.set("settings.auto-attack.conditions." + i + ".health-percent", data.autoUseHealthPercent(i));
        }
        for (SkillSource source : SkillSource.values()) {
            for (Map.Entry<SkillTrigger, String> entry : data.bindings(source).entrySet()) {
                yaml.set("bindings." + source.name().toLowerCase(Locale.ROOT) + "." + entry.getKey().name(), entry.getValue());
            }
        }
    }
    public static PlayerSkillData read(ConfigurationSection yaml) {
        PlayerSkillData data = new PlayerSkillData();
        if(yaml==null)return data;
        data.extractedDefaults().addAll(yaml.getStringList("gems.extracted-defaults"));
        data.basicAttacks().addAll(yaml.getStringList("basic-attacks.owned"));
        var attackBindings = yaml.getConfigurationSection("basic-attacks.equipped");
        if (attackBindings != null) for (String key : attackBindings.getKeys(false)) {
            try {
                String type = new String(Base64.getUrlDecoder().decode(key), java.nio.charset.StandardCharsets.UTF_8);
                String id = attackBindings.getString(key, "");
                if (!type.isBlank() && data.basicAttacks().contains(id)) data.basicAttackBindings().put(type, id);
            } catch (IllegalArgumentException ignored) { }
        }
        data.skillPoints(Math.max(0, yaml.getInt("job.skill-points", 0)));
        var levels = yaml.getConfigurationSection("job.skill-levels");
        if (levels != null) for (String key : levels.getKeys(false)) {
            try {
                String identity = new String(Base64.getUrlDecoder().decode(key), java.nio.charset.StandardCharsets.UTF_8);
                data.jobSkillLevels().put(identity, Math.max(1, levels.getInt(key, 1)));
            } catch (IllegalArgumentException ignored) { /* Ignore malformed legacy keys. */ }
        }
        data.jobId(yaml.getString("job.id", ""));
        data.jobActive(yaml.getString("job.active", ""));
        data.jobBindingsInitialized(yaml.getBoolean("job.bindings-initialized", yaml.isConfigurationSection("job.bindings")));
        ConfigurationSection jobBindings = yaml.getConfigurationSection("job.bindings");
        if (jobBindings != null) {
            for (String key : jobBindings.getKeys(false)) {
                legacyTrigger(key).ifPresent(trigger -> { if (!jobBindings.contains(trigger.name()) || key.equals(trigger.name())) data.jobBind(trigger, jobBindings.getString(key)); });
            }
        }
        data.learnedSkills().addAll(yaml.getStringList("learned"));
        data.completedScrollTasks().addAll(yaml.getStringList("scrolls.completed"));
        data.activeScrollTasks().addAll(yaml.getStringList("scrolls.active"));
        ConfigurationSection progress = yaml.getConfigurationSection("scrolls.progress");
        if (progress != null) {
            for (String key : progress.getKeys(false)) {
                data.setScrollTaskProgress(key, progress.getInt(key));
            }
        }
        data.mainPassive(yaml.getString("passives.main"));
        for (int i = 0; i < 4; i++) {
            data.associatePassive(i, yaml.getString("passives.associate." + i));
        }
        for (int i = 0; i < 3; i++) data.jewelryPassive(i, yaml.getString("passives.jewelry." + i));
        for (int i = 0; i < 3; i++) data.jewelryItem(i, yaml.getItemStack("passives.jewelry-items." + i));
        for (int i = 0; i < 6; i++) data.soulPassive(i, yaml.getString("passives.soul." + i));
        data.finalPassive(yaml.getString("passives.final"));
        data.showCastMessages(yaml.getBoolean("settings.cast-messages", true));
        data.showCooldownMessages(yaml.getBoolean("settings.cooldown-messages", true));
        data.deathSpectatorEnabled(yaml.getBoolean("settings.death-spectator", true));
        data.autoAttackEnabled(yaml.getBoolean("settings.auto-attack.enabled", false));
        for (int i = 0; i < 2; i++) {
            data.autoUseItem(i, yaml.getItemStack("settings.auto-attack.items." + i));
            data.autoUseCondition(i, yaml.getString("settings.auto-attack.conditions." + i + ".type", "HEALTH"));
            data.autoUseHealthPercent(i, yaml.getDouble("settings.auto-attack.conditions." + i + ".health-percent", 50.0D));
        }
        ConfigurationSection bindings = yaml.getConfigurationSection("bindings");
        if (bindings != null) {
            for (SkillSource source : SkillSource.values()) {
                ConfigurationSection sourceSection = bindings.getConfigurationSection(source.name().toLowerCase(Locale.ROOT));
                if (sourceSection == null) {
                    continue;
                }
                for (String key : sourceSection.getKeys(false)) {
                    legacyTrigger(key).ifPresent(trigger -> { if (!sourceSection.contains(trigger.name()) || key.equals(trigger.name())) data.bind(source, trigger, sourceSection.getString(key)); });
                }
            }
        }
        if (yaml.contains("inscriptions.version")) {
            yaml.getIntegerList("inscriptions.unlocked").stream().filter(i -> i >= 2 && i < 5).forEach(data.unlockedInscriptions()::add);
            Set<String> seenInscriptions = new HashSet<>();
            for (int i = 0; i < 5; i++) {
                String inscription = yaml.getString("inscriptions.slots." + i);
                if (inscription != null && !inscription.isBlank()
                        && !seenInscriptions.add(inscription.toLowerCase(Locale.ROOT))) data.markDuplicateInscription(inscription);
                data.inscription(i, inscription);
            }
            var inscriptionLevels = yaml.getConfigurationSection("inscriptions.levels");
            if (inscriptionLevels != null) for (String key : inscriptionLevels.getKeys(false)) {
                try {
                    String id = new String(Base64.getUrlDecoder().decode(key), java.nio.charset.StandardCharsets.UTF_8);
                    data.setInscriptionLevel(id, inscriptionLevels.getInt(key, 1));
                } catch (IllegalArgumentException ignored) { }
            }
        } else {
            // Preserve old fields for recovery; only the two free slots become active.
            List<String> legacy = new ArrayList<>();
            if (data.mainPassive() != null) legacy.add(data.mainPassive());
            legacy.addAll(data.associatePassives());
            for (int i = 0; i < 6; i++) legacy.add(data.soulPassive(i));
            for (int i = 0; i < 3; i++) legacy.add(data.jewelryPassive(i));
            legacy.add(data.finalPassive());
            var selected = legacy.stream().filter(Objects::nonNull).distinct().limit(2).toList();
            for (int i = 0; i < selected.size(); i++) data.inscription(i, selected.get(i));
        }
        var loadouts = yaml.getConfigurationSection("job.loadouts");
        if (loadouts != null) for (String key : loadouts.getKeys(false)) {
            try {
                String id = new String(Base64.getUrlDecoder().decode(key), java.nio.charset.StandardCharsets.UTF_8);
                var saved = loadouts.getConfigurationSection(key);
                if (saved == null) continue;
                Map<SkillSource, Map<SkillTrigger, String>> sources = new EnumMap<>(SkillSource.class);
                for (var source : SkillSource.values()) sources.put(source, readBindings(saved.getConfigurationSection("sources." + source.name())));
                data.loadouts().put(id, new PlayerSkillData.Loadout(saved.getString("active", ""), saved.getBoolean("initialized", true), readBindings(saved.getConfigurationSection("bindings")), sources));
            } catch (IllegalArgumentException ignored) { }
        }
        for (String section : List.of("items", "defaults", "bindings")) {
            var values = yaml.getConfigurationSection("gems." + section);
            if (values != null) for (String key : values.getKeys(false)) {
                String id = new String(Base64.getUrlDecoder().decode(key), java.nio.charset.StandardCharsets.UTF_8);
                if (section.equals("bindings")) data.gemBindings().put(id, values.getString(key));
                else { var item = values.getItemStack(key); if (item != null) (section.equals("items") ? data.gemItems() : data.defaultGemItems()).put(id, item); }
            }
        }
        return data;
    }
    private static String encode(String value) { return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
    private static Optional<SkillTrigger> legacyTrigger(String key) {
        return SkillTrigger.parse(switch (key.toUpperCase(Locale.ROOT)) { case "LEFT" -> "Q"; case "RIGHT", "SWITCH_F" -> "F"; default -> key; }).filter(SkillTrigger::isBindable);
    }
    private static Map<SkillTrigger, String> readBindings(ConfigurationSection section) {
        var result = new EnumMap<SkillTrigger, String>(SkillTrigger.class);
        if (section != null) for (String key : section.getKeys(false)) legacyTrigger(key).ifPresent(trigger -> {
            if (!section.contains(trigger.name()) || key.equals(trigger.name())) result.put(trigger, section.getString(key));
        });
        return result;
    }
}
