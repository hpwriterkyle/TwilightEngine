package dev.twilight.bukkit;

import com.google.gson.JsonObject;
import dev.twilight.bukkit.api.TwilightModules;
import dev.twilight.protocol.Frame;
import dev.twilight.protocol.HtmlTransfer;
import dev.twilight.protocol.Snapshots;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jsoup.Jsoup;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.logging.Level;
import static dev.twilight.protocol.Frame.Type.*;

final class ModuleRegistry implements TwilightModules {
    private final Thread thread = Thread.currentThread();
    private final Map<String, Module> modules = new HashMap<>();
    private final Map<UUID, Link> links = new HashMap<>();
    private long nextSession;

    private void checkThread() {
        if (thread != Thread.currentThread()) throw new IllegalStateException("Use the Bukkit main thread");
    }

    @Override public Endpoint register(Plugin owner, String name, int version,
            Map<String, BiConsumer<Player, JsonObject>> actions, Consumer<Player> onReady, Consumer<Player> onReset) {
        return registerHtml(owner, name, version, actions, onReady, onReset, Set.of());
    }

    @Override public Endpoint registerHtml(Plugin owner, String name, int version,
            Map<String, BiConsumer<Player, JsonObject>> actions, Consumer<Player> onReady, Consumer<Player> onReset,
            Set<String> templates) {
        checkThread();
        if (templates.size() > 32 || !templates.stream().allMatch(Frame::validName)) throw new IllegalArgumentException("Invalid templates");
        if (!owner.isEnabled() || !Frame.validName(name) || version <= 0 || version > 999999999
                || !actions.keySet().stream().allMatch(Frame::validName)) throw new IllegalArgumentException(name);
        Module module = new Module(owner, name, version, Map.copyOf(actions),
                Objects.requireNonNull(onReady), Objects.requireNonNull(onReset), Set.copyOf(templates));
        if (modules.putIfAbsent(name, module) != null) throw new IllegalStateException("Duplicate module: " + name);
        for (Link link : List.copyOf(links.values())) link.attach(module);
        return module;
    }

    void reloadHtml() {
        checkThread();
        var updates = new HashMap<Module, JsonObject>();
        for (var module : modules.values()) if (!module.templates.isEmpty()) {
            var html = module.loadHtml();
            if (!html.equals(module.html)) updates.put(module, html);
        }
        updates.forEach((module, html) -> {
            module.html = html;
            for (Link link : List.copyOf(links.values())) {
                if (link.active.containsKey(module)) link.sendHtml(module);
                else link.attach(module); // also recover an invalid template fixed after plugin startup
            }
        });
    }

    void closeOwnedBy(Plugin owner) {
        for (Module module : List.copyOf(modules.values())) if (owner == module.owner) module.close();
    }

    final class Link {
        private final Player player;
        private final Consumer<byte[]> send;
        private final Map<Module, Long> active = new HashMap<>();
        private final Set<Module> pendingHtml = new HashSet<>();
        private boolean htmlAllowed;
        private JsonObject capabilities;
        private long serial;

        Link(Player player, Consumer<byte[]> send) { this.player = player; this.send = send; }

        void allowHtml() {
            htmlAllowed = true;
            for (Module module : List.copyOf(modules.values())) if (!module.templates.isEmpty()) attach(module);
        }

        void receive(Frame frame) {
            if (frame.type() == MODULES && capabilities == null) {
                capabilities = frame.data();
                links.put(player.getUniqueId(), this);
                for (Module module : List.copyOf(modules.values())) attach(module);
            } else if (frame.type() == EVENT) {
                for (var entry : active.entrySet()) {
                    if (entry.getValue() != frame.session()) continue;
                    Module module = entry.getKey();
                    if (pendingHtml.contains(module)) {
                        if (frame.key().equals("twilight.ready") && frame.data().size() == 0) {
                            pendingHtml.remove(module);
                            notify(module, module.onReady);
                        }
                        return;
                    }
                    var handler = module.actions.get(frame.key());
                    if (handler != null && module.owner.isEnabled()) handler.accept(player, frame.data());
                    return;
                }
            }
        }

        private void attach(Module module) {
            if (!module.templates.isEmpty() && (!htmlAllowed || module.html == null)) return;
            if (modules.get(module.name) != module || capabilities == null || !capabilities.has(module.name)
                    || capabilities.get(module.name).getAsInt() != module.version || active.containsKey(module)) return;
            long session = ++nextSession;
            JsonObject data = new JsonObject();
            data.addProperty("version", module.version);
            send.accept(new Frame(ATTACH, session, module.name, data).encode());
            active.put(module, session);
            if (module.templates.isEmpty()) notify(module, module.onReady);
            else {
                pendingHtml.add(module);
                sendHtml(module);
            }
        }

        private void sendHtml(Module module) {
            Snapshots.publish(active.get(module), "twilight.html", module.html, ++serial, send);
        }

        private void notify(Module module, Consumer<Player> callback) {
            try { callback.accept(player); }
            catch (RuntimeException ex) { module.owner.getLogger().log(Level.WARNING, "Module lifecycle: " + module.name, ex); }
        }

        void disconnect() {
            links.remove(player.getUniqueId(), this);
            capabilities = null;
            htmlAllowed = false;
            pendingHtml.clear();
            var detached = List.copyOf(active.keySet());
            active.clear();
            for (Module module : detached) notify(module, module.onReset);
        }
    }

    private final class Module implements Endpoint {
        private final Plugin owner;
        private final String name;
        private final int version;
        private final Map<String, BiConsumer<Player, JsonObject>> actions;
        private final Consumer<Player> onReady, onReset;
        private final Set<String> templates;
        private JsonObject html;

        Module(Plugin owner, String name, int version, Map<String, BiConsumer<Player, JsonObject>> actions,
               Consumer<Player> onReady, Consumer<Player> onReset, Set<String> templates) {
            this.owner = owner; this.name = name; this.version = version;
            this.actions = actions; this.onReady = onReady; this.onReset = onReset;
            this.templates = templates;
            try { html = loadHtml(); }
            catch (IllegalArgumentException ex) {
                owner.getLogger().warning("HTML module " + name + " inactive until /twpage reload: " + ex.getMessage());
            }
        }

        private JsonObject loadHtml() {
            var result = new JsonObject();
            for (String key : templates) {
                String resource = "ui/" + key + ".html";
                Path path = owner.getDataFolder().toPath().resolve(resource);
                if (!Files.exists(path)) owner.saveResource(resource, false);
                try {
                    if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.size(path) > HtmlTransfer.MAX_BYTES)
                        throw new IllegalArgumentException("Invalid template: " + path);
                    String text = Files.readString(path);
                    if (text.length() > HtmlTransfer.MAX_CHARS || Jsoup.parse(text).getAllElements().stream()
                            .filter(e -> e.id().equals(key)).limit(2).count() != 1)
                        throw new IllegalArgumentException("Invalid size or missing/duplicate #" + key + " in " + path);
                    result.addProperty(key, text);
                } catch (IOException ex) { throw new IllegalArgumentException("Cannot read " + path, ex); }
            }
            if (result.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > Snapshots.MAX_BYTES)
                throw new IllegalArgumentException("Template bundle too large: " + name);
            return result;
        }

        public boolean ready(Player player) {
            checkThread();
            Link link = links.get(player.getUniqueId());
            return link != null && link.player == player && link.active.containsKey(this) && !link.pendingHtml.contains(this) && owner.isEnabled();
        }

        public boolean publish(Player player, String topic, JsonObject snapshot) {
            if (!ready(player) || (!templates.isEmpty() && topic.equals("twilight.html"))) return false;
            Link link = links.get(player.getUniqueId());
            return Snapshots.publish(link.active.get(this), topic, snapshot, ++link.serial, link.send);
        }

        public void close() {
            checkThread();
            if (!modules.remove(name, this)) return;
            for (Link link : List.copyOf(links.values())) {
                link.pendingHtml.remove(this);
                Long session = link.active.remove(this);
                if (session == null) continue;
                link.send.accept(Frame.control(DETACH, session).encode());
                link.notify(this, onReset);
            }
        }
    }
}
