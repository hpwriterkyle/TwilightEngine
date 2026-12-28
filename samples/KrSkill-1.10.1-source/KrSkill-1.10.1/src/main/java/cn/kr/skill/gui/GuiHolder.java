package cn.kr.skill.gui;

import cn.kr.skill.model.SkillSource;

public record GuiHolder(GuiType type, SkillSource source, String skillId, int page, String mode) implements org.bukkit.inventory.InventoryHolder {
    @Override
    public org.bukkit.inventory.Inventory getInventory() {
        return null;
    }
}
