package cn.krstrengthen.config;

import org.bukkit.Material;

import java.util.List;

public final class ItemIcon {
    private final Material material;
    private final int data;
    private final String name;
    private final List<String> lore;

    public ItemIcon(Material material, int data, String name, List<String> lore) {
        this.material = material;
        this.data = data;
        this.name = name;
        this.lore = lore;
    }

    public Material material() {
        return material;
    }

    public int data() {
        return data;
    }

    public String name() {
        return name;
    }

    public List<String> lore() {
        return lore;
    }
}
