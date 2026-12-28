package cn.kr.skill.job;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import java.util.List;
import java.util.ArrayList;
import java.util.Collections;

public record JobDefinition(String id, String name, List<String> description, boolean defaultOwned,
        ConfigurationSection passive, String passiveMythicSkill, double passiveIntervalSeconds,
        List<Ability> active, Ability ultimate, Material material, int customModelData) {
    public record Ability(String id, String name, List<String> lore, String mythicSkill,
                          double cooldown, double rageCost, int manaCost, double castTime,
                          int level, String damage, SkillFormula formula, java.util.Set<String> skillTypes,
                          Material material, int customModelData, List<String> damageExpressions, List<SkillFormula> damageFormulas,
                          String mainHandLore) {
        public Ability {
            skillTypes=cn.kr.skill.api.mechanism.SkillTypes.normalize(skillTypes);
            var expressions = new ArrayList<String>(damageExpressions == null ? List.of() : damageExpressions);
            var formulas = new ArrayList<SkillFormula>(damageFormulas == null ? List.of() : damageFormulas);
            if (expressions.isEmpty() && damage != null && !damage.isBlank()) expressions.add(damage);
            if (formulas.isEmpty() && formula != null) formulas.add(formula);
            while (expressions.size() < 10) expressions.add("");
            while (formulas.size() < 10) formulas.add(null);
            if (expressions.size() > 10) expressions = new ArrayList<>(expressions.subList(0, 10));
            if (formulas.size() > 10) formulas = new ArrayList<>(formulas.subList(0, 10));
            damageExpressions = Collections.unmodifiableList(expressions);
            damageFormulas = Collections.unmodifiableList(formulas);
            mainHandLore = mainHandLore == null ? "" : mainHandLore;
        }
        public List<String> damageExpressions() { return damageExpressions; }
        public List<SkillFormula> damageFormulas() { return damageFormulas; }
        public boolean hasDamageFormulas() { return damageFormulas.stream().anyMatch(java.util.Objects::nonNull); }
        public Ability(String id,String name,List<String> lore,String mythicSkill,double cooldown,double rageCost,int manaCost,double castTime,int level,String damage,SkillFormula formula) {
            this(id,name,lore,mythicSkill,cooldown,rageCost,manaCost,castTime,level,damage,formula,java.util.Set.of(),Material.IRON_SWORD,-1, List.of(), List.of(), "");
        }
    }

    public JobDefinition(String id, String name, List<String> description, boolean defaultOwned, ConfigurationSection passive, String passiveMythicSkill, double passiveIntervalSeconds, List<Ability> active, Ability ultimate) {
        this(id, name, description, defaultOwned, passive, passiveMythicSkill, passiveIntervalSeconds, active, ultimate, Material.NAME_TAG, -1);
    }
}
