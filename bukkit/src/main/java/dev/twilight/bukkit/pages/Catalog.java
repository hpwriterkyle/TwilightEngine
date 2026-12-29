package dev.twilight.bukkit.pages;

import dev.twilight.protocol.HtmlTransfer;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** A reload either replaces the complete catalog or leaves the last good generation in service. */
record Catalog(Map<String, Template> pages, Map<String, String> aliases, Map<String, Template> skins,
               Map<String, String> overrides, Set<String> excluded, int interval) {
    static Catalog read(Path folder) throws IOException, InvalidConfigurationException {
        Map<String, Template> pages = readFolder(folder.resolve("pages"), false);
        Map<String, String> commands = new HashMap<>();
        for (var page : pages.values()) {
            for (String alias : page.aliases()) if (commands.put(alias, page.id()) != null)
                throw new IllegalArgumentException("duplicate command: " + alias);
            for (var button : page.buttons().values()) if (button.kind().equals("tw-open") && !pages.containsKey(button.value()))
                throw new IllegalArgumentException(page.id() + ": missing target " + button.value());
        }
        Path dir = folder.resolve("menus/trmenu"), file = dir.resolve("bridge.yml");
        var config = new YamlConfiguration();
        if (Files.exists(file)) config.loadFromString(Files.readString(file));
        boolean enabled = config.getBoolean("enabled", true);
        var skins = enabled ? readFolder(dir, true) : Map.<String, Template>of();
        var overrides = new HashMap<String, String>();
        var mappings = config.getConfigurationSection("overrides");
        if (enabled && mappings != null) for (var entry : mappings.getValues(false).entrySet()) {
            String target = entry.getValue().toString();
            if (!skins.containsKey(target)) throw new IllegalArgumentException("unknown TrMenu skin: " + target);
            overrides.put(entry.getKey(), target);
        }
        return new Catalog(pages, Map.copyOf(commands), skins, Map.copyOf(overrides), Set.copyOf(config.getStringList("exclude")),
                Math.clamp(config.getInt("interval", 5), 1, 40));
    }
    Template skin(String menu) {
        return excluded.contains(menu) ? null : skins.get(overrides.getOrDefault(menu, menu + ".html"));
    }
    private static Map<String, Template> readFolder(Path dir, boolean bridge) throws IOException {
        var items = new HashMap<String, Template>();
        Files.createDirectories(dir);
        try (var paths = Files.newDirectoryStream(dir, "*.html")) {
            for (Path path : paths) {
                String file = path.getFileName().toString();
                if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) continue;
                if (Files.size(path) > HtmlTransfer.MAX_BYTES) throw new IllegalArgumentException(file + " too large");
                try {
                    var item = Template.compile(file.substring(0, file.length()-5), Files.readString(path), bridge);
                    if (items.put(bridge ? file : item.id(), item) != null) throw new IllegalArgumentException("duplicate page id " + item.id());
                } catch (IllegalArgumentException ex) { throw new IllegalArgumentException(path + ": " + ex.getMessage(), ex); }
            }
        }
        return Map.copyOf(items);
    }
}
