package cn.kr.skill.data;

import cn.kr.skill.model.SkillSource;
import cn.kr.skill.model.SkillTrigger;
import org.bukkit.inventory.ItemStack;

import java.util.EnumMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.Locale;

public final class PlayerSkillData {
    private final Set<String> basicAttacks = new LinkedHashSet<>();
    private final Map<String, String> basicAttackBindings = new java.util.LinkedHashMap<>();
    public Set<String> basicAttacks() { return basicAttacks; }
    public Map<String, String> basicAttackBindings() { return basicAttackBindings; }

    private final Map<String, ItemStack> gemItems = new java.util.LinkedHashMap<>();
    private final Set<String> extractedDefaults = new LinkedHashSet<>();
    public Set<String> extractedDefaults() { return extractedDefaults; }
    private final Map<String, ItemStack> defaultGemItems = new java.util.LinkedHashMap<>();
    private final Map<String, String> gemBindings = new java.util.LinkedHashMap<>();
    public Map<String, ItemStack> gemItems() { return gemItems; }
    public Map<String, ItemStack> defaultGemItems() { return defaultGemItems; }
    public Map<String, String> gemBindings() { return gemBindings; }
    public void clearGemBinding(SkillTrigger trigger) { gemBindings.remove(jobId + ":" + trigger.name()); }

    public static final int INSCRIPTION_SLOTS = 5;
    private final List<String> inscriptions = new ArrayList<>(Collections.nCopies(INSCRIPTION_SLOTS, null));
    private final Set<Integer> unlockedInscriptions = new HashSet<>();
    private final Set<String> duplicateInscriptions = new LinkedHashSet<>();
    private final Map<String, Integer> inscriptionLevels = new java.util.LinkedHashMap<>();
    public String inscription(int slot) { return slot >= 0 && slot < INSCRIPTION_SLOTS ? inscriptions.get(slot) : null; }
    public boolean inscriptionUnlocked(int slot) { return slot >= 0 && slot < INSCRIPTION_SLOTS && (slot < 2 || unlockedInscriptions.contains(slot)); }
    public Set<Integer> unlockedInscriptions() { return unlockedInscriptions; }
    public Set<String> duplicateInscriptions() { return duplicateInscriptions; }
    public Map<String, Integer> inscriptionLevels() { return inscriptionLevels; }
    public int inscriptionLevel(String skillId, int fallback) {
        if (skillId == null || skillId.isBlank()) return Math.max(1, fallback);
        return Math.max(1, inscriptionLevels.getOrDefault(skillId.toLowerCase(Locale.ROOT), Math.max(1, fallback)));
    }
    public void setInscriptionLevel(String skillId, int level) {
        if (skillId != null && !skillId.isBlank()) inscriptionLevels.put(skillId.toLowerCase(Locale.ROOT), Math.max(1, level));
    }
    public void markDuplicateInscription(String skillId) { if (skillId != null && !skillId.isBlank()) duplicateInscriptions.add(skillId); }
    public void inscription(int slot, String id) {
        if (!inscriptionUnlocked(slot)) return;
        if (id != null && !id.isBlank()) for (int i = 0; i < inscriptions.size(); i++)
            if (id.equalsIgnoreCase(inscriptions.get(i))) inscriptions.set(i, null);
        inscriptions.set(slot, blankToNull(id));
    }
    public record Loadout(String active, boolean initialized, Map<SkillTrigger, String> jobs,
                          Map<SkillSource, Map<SkillTrigger, String>> sources) {}
    private final Map<String, Loadout> loadouts = new java.util.LinkedHashMap<>();
    public Map<String, Loadout> loadouts() { return loadouts; }
    public void rememberLoadout() {
        if (jobId.isBlank()) return;
        Map<SkillSource, Map<SkillTrigger, String>> sources = new EnumMap<>(SkillSource.class);
        bindings.forEach((source, values) -> sources.put(source, new EnumMap<>(values)));
        loadouts.put(jobId, new Loadout(jobActive, jobBindingsInitialized, new EnumMap<>(jobBindings), sources));
    }
    public boolean restoreLoadout(String id) {
        Loadout saved = loadouts.get(id);
        if (saved == null) return false;
        jobActive = saved.active(); jobBindingsInitialized = saved.initialized();
        jobBindings.clear(); jobBindings.putAll(saved.jobs());
        bindings.values().forEach(Map::clear);
        saved.sources().forEach((source, values) -> bindings.get(source).putAll(values));
        return true;
    }
    private int skillPoints;
    private final Map<String, Integer> jobSkillLevels = new java.util.HashMap<>();
    public int skillPoints() { return skillPoints; }
    public void skillPoints(int value) { if (value < 0) throw new IllegalArgumentException("Negative skill points"); skillPoints = value; }
    public Map<String, Integer> jobSkillLevels() { return jobSkillLevels; }
    private boolean jobBindingsInitialized;
    public boolean jobBindingsInitialized() { return jobBindingsInitialized; }
    public void jobBindingsInitialized(boolean value) { jobBindingsInitialized = value; }
    private String jobId = "";
    private String jobActive = "";
    private final EnumMap<SkillTrigger, String> jobBindings = new EnumMap<>(SkillTrigger.class);
    public String jobId() { return jobId; }
    public void jobId(String value) { jobId = value == null ? "" : value; }
    public String jobActive() { return jobActive; }
    public void jobActive(String value) { jobActive = value == null ? "" : value; }
    public Optional<String> jobBinding(SkillTrigger trigger) { return Optional.ofNullable(jobBindings.get(trigger)); }
    public void jobBind(SkillTrigger trigger, String skillId) {
        if (trigger == null || !trigger.isBindable()) return;
        jobBindingsInitialized = true;
        clearGemBinding(trigger);
        if (skillId == null || skillId.isBlank()) jobBindings.remove(trigger);
        else {
            for (var sourceBindings : bindings.values()) sourceBindings.remove(trigger);
            jobBindings.put(trigger, skillId);
        }
    }
    public void jobUnbind(SkillTrigger trigger) { if (trigger != null) { jobBindingsInitialized = true; jobBindings.remove(trigger); } }
    public void clearJobBindings() { jobBindingsInitialized = true; jobBindings.clear(); }
    public Map<SkillTrigger, String> jobBindings() { return jobBindings; }
    private final Set<String> learnedSkills = new HashSet<>();
    private final Set<String> completedScrollTasks = new HashSet<>();
    private final Set<String> activeScrollTasks = new HashSet<>();
    private final Map<String, Integer> scrollProgress = new java.util.HashMap<>();
    private final Map<SkillSource, EnumMap<SkillTrigger, String>> bindings = new EnumMap<>(SkillSource.class);
    private String mainPassive;
    private final List<String> associatePassives = new ArrayList<>(Collections.nCopies(4, null));
    private final List<String> jewelryPassives = new ArrayList<>(Collections.nCopies(3, null));
    private final List<ItemStack> jewelryItems = new ArrayList<>(Collections.nCopies(3, null));
    private final List<String> soulPassives = new ArrayList<>(Collections.nCopies(6, null));
    private String finalPassive;
    private boolean showCastMessages = true;
    private boolean showCooldownMessages = true;
    private boolean deathSpectatorEnabled = true;
    private boolean autoAttackEnabled;
    private final List<ItemStack> autoUseItems = new ArrayList<>(Collections.nCopies(2, null));
    private final List<String> autoUseConditions = new ArrayList<>(Collections.nCopies(2, "HEALTH"));
    private final List<Double> autoUseHealthPercent = new ArrayList<>(java.util.Arrays.asList(50.0D, 50.0D));

    public PlayerSkillData() {
        for (SkillSource source : SkillSource.values()) {
            bindings.put(source, new EnumMap<>(SkillTrigger.class));
        }
    }

    public Set<String> learnedSkills() {
        return learnedSkills;
    }

    public Set<String> completedScrollTasks() { return completedScrollTasks; }
    public Set<String> activeScrollTasks() { return activeScrollTasks; }
    public Map<String, Integer> scrollProgress() { return scrollProgress; }

    public boolean isScrollTaskCompleted(String key) { return completedScrollTasks.contains(key); }
    public boolean isScrollTaskActive(String key) { return activeScrollTasks.contains(key); }
    public int scrollTaskProgress(String key) { return scrollProgress.getOrDefault(key, 0); }
    public void setScrollTaskProgress(String key, int value) { scrollProgress.put(key, Math.max(0, value)); }
    public void activateScrollTask(String key) { activeScrollTasks.add(key); }
    public void completeScrollTask(String key) { activeScrollTasks.remove(key); completedScrollTasks.add(key); scrollProgress.remove(key); }

    public String mainPassive() {
        return mainPassive;
    }

    public void mainPassive(String skillId) {
        mainPassive = blankToNull(skillId);
    }

    public List<String> associatePassives() {
        return associatePassives;
    }

    public String jewelryPassive(int index) { return index >= 0 && index < jewelryPassives.size() ? jewelryPassives.get(index) : null; }
    public void jewelryPassive(int index, String skillId) { if (index >= 0 && index < jewelryPassives.size()) jewelryPassives.set(index, blankToNull(skillId)); }
    public ItemStack jewelryItem(int index) { return index >= 0 && index < jewelryItems.size() && jewelryItems.get(index) != null ? jewelryItems.get(index).clone() : null; }
    public void jewelryItem(int index, ItemStack item) { if (index >= 0 && index < jewelryItems.size()) jewelryItems.set(index, item == null ? null : item.clone()); }
    public List<ItemStack> jewelryItems() { return jewelryItems.stream().map(value -> value == null ? null : value.clone()).toList(); }
    public String soulPassive(int index) { return index >= 0 && index < soulPassives.size() ? soulPassives.get(index) : null; }
    public void soulPassive(int index, String skillId) { if (index >= 0 && index < soulPassives.size()) soulPassives.set(index, blankToNull(skillId)); }
    public String finalPassive() { return finalPassive; }
    public void finalPassive(String skillId) { finalPassive = blankToNull(skillId); }

    public String associatePassive(int index) {
        return index >= 0 && index < associatePassives.size() ? associatePassives.get(index) : null;
    }

    public void associatePassive(int index, String skillId) {
        if (index < 0 || index >= associatePassives.size()) {
            return;
        }
        associatePassives.set(index, blankToNull(skillId));
    }

    public String passiveAt(String slotKey) {
        if ("main".equalsIgnoreCase(slotKey)) {
            return mainPassive;
        }
        int index = associateIndex(slotKey);
        if (index >= 0) return associatePassives.get(index);
        index = indexedSlot(slotKey, "jewelry-");
        if (index >= 0) return jewelryPassives.get(index);
        index = indexedSlot(slotKey, "soul-");
        if (index >= 0) return soulPassives.get(index);
        return "final".equalsIgnoreCase(slotKey) ? finalPassive : null;
    }

    public boolean installPassive(String slotKey, String skillId) {
        if (slotKey == null || skillId == null || skillId.isBlank()) {
            return false;
        }
        if ("main".equalsIgnoreCase(slotKey)) {
            removePassive(skillId);
            mainPassive = skillId;
            return true;
        }
        int index = associateIndex(slotKey);
        removePassive(skillId);
        if (index >= 0) { associatePassives.set(index, skillId); return true; }
        index = indexedSlot(slotKey, "jewelry-");
        if (index >= 0) { jewelryPassives.set(index, skillId); return true; }
        index = indexedSlot(slotKey, "soul-");
        if (index >= 0) { soulPassives.set(index, skillId); return true; }
        if ("final".equalsIgnoreCase(slotKey)) { finalPassive = skillId; return true; }
        return false;
    }

    public boolean uninstallPassive(String slotKey) {
        if ("main".equalsIgnoreCase(slotKey)) {
            boolean changed = mainPassive != null;
            mainPassive = null;
            return changed;
        }
        int index = associateIndex(slotKey);
        if (index >= 0) { boolean changed = associatePassives.get(index) != null; associatePassives.set(index, null); return changed; }
        index = indexedSlot(slotKey, "jewelry-");
        if (index >= 0) { boolean changed = jewelryPassives.get(index) != null; jewelryPassives.set(index, null); return changed; }
        index = indexedSlot(slotKey, "soul-");
        if (index >= 0) { boolean changed = soulPassives.get(index) != null; soulPassives.set(index, null); return changed; }
        if ("final".equalsIgnoreCase(slotKey)) { boolean changed = finalPassive != null; finalPassive = null; return changed; }
        return false;
    }

    public boolean isPassiveEquipped(String skillId) {
        if (skillId == null || skillId.isBlank()) {
            return false;
        }
        return inscriptions.stream()
                .anyMatch(value -> value != null && value.equalsIgnoreCase(skillId));
    }

    public Set<String> equippedPassiveSkillIds() {
        Set<String> result = new LinkedHashSet<>();
        inscriptions.stream().filter(value -> value != null && !value.isBlank()).forEach(result::add);
        return result;
    }

    public void removePassive(String skillId) {
        if (skillId == null) {
            return;
        }
        for (int i = 0; i < inscriptions.size(); i++) if (equalsSkill(inscriptions.get(i), skillId)) inscriptions.set(i, null);
        if (mainPassive != null && mainPassive.equalsIgnoreCase(skillId)) {
            mainPassive = null;
        }
        for (int i = 0; i < associatePassives.size(); i++) {
            String value = associatePassives.get(i);
            if (value != null && value.equalsIgnoreCase(skillId)) {
                associatePassives.set(i, null);
            }
        }
        for (int i = 0; i < jewelryPassives.size(); i++) if (equalsSkill(jewelryPassives.get(i), skillId)) jewelryPassives.set(i, null);
        for (int i = 0; i < soulPassives.size(); i++) if (equalsSkill(soulPassives.get(i), skillId)) soulPassives.set(i, null);
        if (equalsSkill(finalPassive, skillId)) finalPassive = null;
    }

    /** Removes every player-owned reference to a skill. */
    public boolean removeSkill(String skillId) {
        if (skillId == null || skillId.isBlank()) {
            return false;
        }
        boolean changed = learnedSkills.removeIf(value -> value != null && value.equalsIgnoreCase(skillId));
        boolean hadPassive = isPassiveEquipped(skillId);
        removePassive(skillId);
        changed |= hadPassive;
        for (EnumMap<SkillTrigger, String> sourceBindings : bindings.values()) {
            changed |= sourceBindings.entrySet().removeIf(entry -> entry.getValue() != null
                    && entry.getValue().equalsIgnoreCase(skillId));
        }
        changed |= loadouts.values().stream().flatMap(saved -> saved.sources().values().stream())
                .flatMap(values -> values.values().stream()).anyMatch(value -> value.equalsIgnoreCase(skillId));
        loadouts.replaceAll((job, saved) -> {
            Map<SkillSource, Map<SkillTrigger, String>> sources = new EnumMap<>(SkillSource.class);
            saved.sources().forEach((source, values) -> { var copy = new EnumMap<SkillTrigger, String>(SkillTrigger.class); copy.putAll(values); copy.values().removeIf(v -> v.equalsIgnoreCase(skillId)); sources.put(source, copy); });
            return new Loadout(saved.active(), saved.initialized(), saved.jobs(), sources);
        });
        return changed;
    }

    private int associateIndex(String slotKey) {
        if (slotKey == null || !slotKey.toLowerCase(java.util.Locale.ROOT).startsWith("associate-")) {
            return -1;
        }
        try {
            int index = Integer.parseInt(slotKey.substring("associate-".length()));
            return index >= 0 && index < associatePassives.size() ? index : -1;
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    private int indexedSlot(String slotKey, String prefix) {
        if (slotKey == null || !slotKey.toLowerCase(java.util.Locale.ROOT).startsWith(prefix)) return -1;
        try {
            int index = Integer.parseInt(slotKey.substring(prefix.length()));
            int max = prefix.equals("jewelry-") ? jewelryPassives.size() : soulPassives.size();
            return index >= 0 && index < max ? index : -1;
        } catch (NumberFormatException ignored) { return -1; }
    }

    private boolean equalsSkill(String value, String skillId) { return value != null && value.equalsIgnoreCase(skillId); }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    public Optional<String> binding(SkillSource source, SkillTrigger trigger) {
        return Optional.ofNullable(bindings.get(source).get(trigger));
    }

    public void bind(SkillSource source, SkillTrigger trigger, String skillId) {
        if (trigger == null || !trigger.isBindable() || skillId == null || skillId.isBlank()) return;
        jobUnbind(trigger);
        clearGemBinding(trigger);
        for (var sourceBindings : bindings.values()) sourceBindings.remove(trigger);
        bindings.get(source).put(trigger, skillId);
    }

    public void unbind(SkillSource source, SkillTrigger trigger) {
        bindings.get(source).remove(trigger);
    }

    public Map<SkillTrigger, String> bindings(SkillSource source) {
        return bindings.get(source);
    }

    public Set<String> boundSkillIds() {
        return bindings.values().stream()
                .flatMap(map -> map.values().stream())
                .collect(Collectors.toCollection(HashSet::new));
    }

    public boolean showCastMessages() {
        return showCastMessages;
    }

    public void showCastMessages(boolean showCastMessages) {
        this.showCastMessages = showCastMessages;
    }

    public boolean showCooldownMessages() {
        return showCooldownMessages;
    }

    public void showCooldownMessages(boolean showCooldownMessages) {
        this.showCooldownMessages = showCooldownMessages;
    }

    public boolean deathSpectatorEnabled() {
        return deathSpectatorEnabled;
    }

    public void deathSpectatorEnabled(boolean deathSpectatorEnabled) {
        this.deathSpectatorEnabled = deathSpectatorEnabled;
    }

    public boolean autoAttackEnabled() { return autoAttackEnabled; }
    public void autoAttackEnabled(boolean value) { autoAttackEnabled = value; }
    public ItemStack autoUseItem(int index) { return index >= 0 && index < 2 && autoUseItems.get(index) != null ? autoUseItems.get(index).clone() : null; }
    public void autoUseItem(int index, ItemStack value) { if (index >= 0 && index < 2) autoUseItems.set(index, value == null ? null : value.clone()); }
    public String autoUseCondition(int index) { return index >= 0 && index < 2 ? autoUseConditions.get(index) : "HEALTH"; }
    public void autoUseCondition(int index, String value) { if (index >= 0 && index < 2) autoUseConditions.set(index, "COOLDOWN".equalsIgnoreCase(value) ? "COOLDOWN" : "HEALTH"); }
    public double autoUseHealthPercent(int index) { return index >= 0 && index < 2 ? autoUseHealthPercent.get(index) : 50.0D; }
    public void autoUseHealthPercent(int index, double value) { if (index >= 0 && index < 2) autoUseHealthPercent.set(index, Math.max(1.0D, Math.min(100.0D, value))); }
}
