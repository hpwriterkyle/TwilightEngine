package cn.krstrengthen.config;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

public final class GuiItems {
    private final ItemIcon filler;
    private final ItemIcon equipmentIcon;
    private final ItemIcon stoneIcon;
    private final ItemIcon luckyIcon;
    private final ItemIcon confirm;

    private GuiItems(ItemIcon filler, ItemIcon equipmentIcon, ItemIcon stoneIcon, ItemIcon luckyIcon, ItemIcon confirm) {
        this.filler = filler;
        this.equipmentIcon = equipmentIcon;
        this.stoneIcon = stoneIcon;
        this.luckyIcon = luckyIcon;
        this.confirm = confirm;
    }

    public static GuiItems load(ConfigurationSection section) {
        return new GuiItems(
                PluginConfig.loadIcon(child(section, "filler"), "BLACK_STAINED_GLASS_PANE", " "),
                PluginConfig.loadIcon(child(section, "equipment-icon"), "DIAMOND_CHESTPLATE", "&e放入装备"),
                PluginConfig.loadIcon(child(section, "stone-icon"), "EMERALD", "&a放入强化石"),
                PluginConfig.loadIcon(child(section, "lucky-icon"), "NETHER_STAR", "&b放入幸运石"),
                PluginConfig.loadIcon(child(section, "confirm"), "ANVIL", "&6开始强化")
        );
    }

    private static ConfigurationSection child(ConfigurationSection section, String path) {
        return section == null ? null : section.getConfigurationSection(path);
    }

    public ItemIcon filler() {
        return filler;
    }

    public ItemIcon equipmentIcon() {
        return equipmentIcon;
    }

    public ItemIcon stoneIcon() {
        return stoneIcon;
    }

    public ItemIcon luckyIcon() {
        return luckyIcon;
    }

    public ItemIcon confirm() {
        return confirm;
    }
}
