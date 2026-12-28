package cn.kr.skill.model;

import org.bukkit.Material;
import cn.kr.skill.job.SkillFormula;

import java.util.List;

public record SkillDefinition(
        String id,
        String display,
        SkillMode mode,
        String mythicSkill,
        Material material,
        List<String> lore,
        String mainHandLore,
        double cooldownSeconds,
        int manaCost,
        double castTimeSeconds,
        double passiveIntervalSeconds,
        PassiveTrigger passiveTrigger,
        double passiveChance,
        List<String> attributeLines,
        PassiveCategory passiveCategory,
        List<PotionEffectDefinition> potionEffects,
        double soulCost,
        String summonMob,
        double summonRespawnSeconds,
        boolean defaultOwned,
        boolean defaultConfigured,
        java.util.Set<String> skillTypes,
        String equipmentId,
        int customModelData,
        int level,
        List<String> damageExpressions,
        List<SkillFormula> damageFormulas,
        String inscriptionType
) {
    public SkillDefinition {
        skillTypes=cn.kr.skill.api.mechanism.SkillTypes.normalize(skillTypes);
        equipmentId=equipmentId==null?"":equipmentId;
        level=Math.max(1, level);
        damageExpressions=damageExpressions==null?List.of():List.copyOf(damageExpressions);
        damageFormulas=damageFormulas==null?List.of():java.util.Collections.unmodifiableList(new java.util.ArrayList<>(damageFormulas));
        passiveCategory=passiveCategory==null?PassiveCategory.ASSOCIATE:passiveCategory;
        inscriptionType=inscriptionType==null||inscriptionType.isBlank()?passiveCategory.name().toLowerCase(java.util.Locale.ROOT):inscriptionType.trim();
    }
    public SkillDefinition(String id,String display,SkillMode mode,String mythicSkill,Material material,List<String> lore,String mainHandLore,
            double cooldownSeconds,int manaCost,double castTimeSeconds,double passiveIntervalSeconds,PassiveTrigger passiveTrigger,double passiveChance,
            List<String> attributeLines,PassiveCategory passiveCategory,List<PotionEffectDefinition> potionEffects,double soulCost,String summonMob,
            double summonRespawnSeconds,boolean defaultOwned,boolean defaultConfigured) {
        this(id,display,mode,mythicSkill,material,lore,mainHandLore,cooldownSeconds,manaCost,castTimeSeconds,passiveIntervalSeconds,passiveTrigger,passiveChance,
            attributeLines,passiveCategory,potionEffects,soulCost,summonMob,summonRespawnSeconds,defaultOwned,defaultConfigured,java.util.Set.of(),"",-1,
            1, java.util.List.of(), java.util.List.of(), passiveCategory == null ? "associate" : passiveCategory.name().toLowerCase(java.util.Locale.ROOT));
    }
}
