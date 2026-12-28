package cn.kr.skill.service;

import cn.kr.skill.KrSkillPlugin;
import cn.kr.skill.model.SkillDefinition;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Optional;
import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

public final class SkillBookService {
    private final KrSkillPlugin plugin;
    // A book can be consumed before the MONITOR listener sees its event.
    // Track that event explicitly instead of treating all cancelled events as books.
    private final Set<Event> handledInteractions = Collections.newSetFromMap(new WeakHashMap<>());

    public SkillBookService(KrSkillPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean tryLearn(Player player, ItemStack item) {
        Optional<SkillDefinition> skill = resolveSkill(item);
        if (skill.isEmpty()) {
            return false;
        }

        SkillDefinition definition = skill.get();
        boolean alreadyLearned = plugin.data().get(player.getUniqueId()).learnedSkills().stream()
                .anyMatch(value -> value.equalsIgnoreCase(definition.id()));
        if (alreadyLearned) {
            player.sendMessage(plugin.prefixed("skill-book-already-learned")
                    .replace("%skill%", plugin.color(definition.display())));
            return true;
        }

        plugin.data().get(player.getUniqueId()).learnedSkills().add(definition.id());
        plugin.data().save(player.getUniqueId());
        player.sendMessage(plugin.prefixed("skill-book-learned").replace("%skill%", plugin.color(definition.display())));
        consumeOne(player, item);
        return true;
    }

    public boolean isSkillBook(ItemStack item) {
        return resolveSkill(item).isPresent();
    }

    public void markInteractionHandled(Event event) {
        handledInteractions.add(event);
    }

    public boolean wasInteractionHandled(Event event) {
        return handledInteractions.contains(event);
    }

    private Optional<SkillDefinition> resolveSkill(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return Optional.empty();
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return Optional.empty();
        }
        String configuredPrefix = plugin.getConfig().getString("skill-book.prefix", "&f技能书 ");
        String prefix = comparable(configuredPrefix);
        if (prefix.isEmpty()) return Optional.empty();

        // MythicMobs versions may write Display to either legacy displayName
        // or the modern itemName component. Check both so the item format does
        // not affect skill-book recognition.
        List<String> names = new ArrayList<>();
        if (meta.hasDisplayName()) names.add(meta.getDisplayName());
        if (meta.hasItemName()) names.add(meta.getItemName());
        for (String rawName : names) {
            String display = comparable(rawName);
            if (!display.startsWith(prefix)) continue;
            String skillName = display.substring(prefix.length());
            if (skillName.isEmpty()) continue;
            Optional<SkillDefinition> match = plugin.skills().all().stream()
                    .filter(skill -> comparable(skill.display()).equalsIgnoreCase(skillName)
                            || comparable(skill.id()).equalsIgnoreCase(skillName))
                    .findFirst();
            if (match.isPresent()) return match;
        }
        return Optional.empty();
    }

    /** Converts both '&' and '§' formatted names to the same plain text. */
    private String plain(String value) {
        return ChatColor.stripColor(plugin.color(value == null ? "" : value))
                .replace("\u00A0", " ")
                .trim();
    }

    /** Compares names without legacy colors or formatting whitespace. */
    private String comparable(String value) {
        return plain(value).replaceAll("\\s+", "");
    }

    private void consumeOne(Player player, ItemStack item) {
        if (player.getGameMode() == org.bukkit.GameMode.CREATIVE) {
            return;
        }
        int amount = item.getAmount();
        if (amount <= 1) {
            player.getInventory().removeItem(item);
            return;
        }
        item.setAmount(amount - 1);
    }
}
