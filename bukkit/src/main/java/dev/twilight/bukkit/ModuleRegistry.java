package dev.twilight.bukkit;

import com.google.gson.JsonObject;
import dev.twilight.bukkit.api.TwilightModules;
import dev.twilight.protocol.Frame;
import dev.twilight.protocol.Snapshots;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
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
        checkThread();
        if (!owner.isEnabled() || !Frame.validName(name) || version <= 0 || version > 999999999
                || !actions.keySet().stream().allMatch(Frame::validName)) throw new IllegalArgumentException(name);
        Module module = new Module(owner, name, version, Map.copyOf(actions),
                Objects.requireNonNull(onReady), Objects.requireNonNull(onReset));
        if (modules.putIfAbsent(name, module) != null) throw new IllegalStateException("Duplicate module: " + name);
        for (Link link : List.copyOf(links.values())) link.attach(module);
        return module;
    }

    void closeOwnedBy(Plugin owner) {
        for (Module module : List.copyOf(modules.values())) if (owner == module.owner) module.close();
    }

    final class Link {
        private final Player player;
        private final Consumer<byte[]> send;
        private final Map<Module, Long> active = new HashMap<>();
        private JsonObject capabilities;
        private long serial;

        Link(Player player, Consumer<byte[]> send) { this.player = player; this.send = send; }

        void receive(Frame frame) {
            if (frame.type() == MODULES && capabilities == null) {
                capabilities = frame.data();
                links.put(player.getUniqueId(), this);
                for (Module module : List.copyOf(modules.values())) attach(module);
            } else if (frame.type() == EVENT) {
                for (var entry : active.entrySet()) {
                    if (entry.getValue() != frame.session()) continue;
                    Module module = entry.getKey();
                    var handler = module.actions.get(frame.key());
                    if (handler != null && module.owner.isEnabled()) handler.accept(player, frame.data());
                    return;
                }
            }
        }

        private void attach(Module module) {
            if (modules.get(module.name) != module || capabilities == null || !capabilities.has(module.name)
                    || capabilities.get(module.name).getAsInt() != module.version || active.containsKey(module)) return;
            long session = ++nextSession;
            JsonObject data = new JsonObject();
            data.addProperty("version", module.version);
            send.accept(new Frame(ATTACH, session, module.name, data).encode());
            active.put(module, session);
            notify(module, module.onReady);
        }

        private void notify(Module module, Consumer<Player> callback) {
            try { callback.accept(player); }
            catch (RuntimeException ex) { module.owner.getLogger().log(Level.WARNING, "Module lifecycle: " + module.name, ex); }
        }

        void disconnect() {
            links.remove(player.getUniqueId(), this);
            capabilities = null;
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

        Module(Plugin owner, String name, int version, Map<String, BiConsumer<Player, JsonObject>> actions,
               Consumer<Player> onReady, Consumer<Player> onReset) {
            this.owner = owner; this.name = name; this.version = version;
            this.actions = actions; this.onReady = onReady; this.onReset = onReset;
        }

        public boolean ready(Player player) {
            checkThread();
            Link link = links.get(player.getUniqueId());
            return link != null && link.player == player && link.active.containsKey(this) && owner.isEnabled();
        }

        public boolean publish(Player player, String topic, JsonObject snapshot) {
            if (!ready(player)) return false;
            Link link = links.get(player.getUniqueId());
            return Snapshots.publish(link.active.get(this), topic, snapshot, ++link.serial, link.send);
        }

        public void close() {
            checkThread();
            if (!modules.remove(name, this)) return;
            for (Link link : List.copyOf(links.values())) {
                Long session = link.active.remove(this);
                if (session == null) continue;
                link.send.accept(Frame.control(DETACH, session).encode());
                link.notify(this, onReset);
            }
        }
    }
}
