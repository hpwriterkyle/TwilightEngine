package dev.twilight.bukkit;

import com.google.gson.JsonObject;
import dev.twilight.bukkit.api.TwilightUi;
import dev.twilight.bukkit.api.TwilightPages;
import dev.twilight.bukkit.pages.PageRuntime;
import dev.twilight.bukkit.api.TwilightModules;
import dev.twilight.protocol.Frame;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.*;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.*;
import java.util.logging.Level;

public final class TwilightPlugin extends JavaPlugin implements Listener, TwilightUi {
    private ModuleRegistry modules;
    private UiCommand uiCommand;
    private final Map<UUID, Peer> connections = new HashMap<>();

    @Override public void onEnable() {
        saveDefaultConfig();
        uiCommand = new UiCommand(connections, getConfig().getBoolean("ui-enabled", true), enabled -> {
            getConfig().set("ui-enabled", enabled);
            saveConfig();
        });
        var command = Objects.requireNonNull(getCommand("twui"));
        command.setExecutor(uiCommand);
        command.setTabCompleter(uiCommand);
        var server = getServer();
        var messenger = server.getMessenger();
        messenger.registerOutgoingPluginChannel(this, Frame.CHANNEL);
        messenger.registerIncomingPluginChannel(this, Frame.CHANNEL, (channel, player, bytes) -> {
            Peer peer = connections.get(player.getUniqueId());
            if (peer == null) return;
            try { peer.receive(bytes); }
            catch (RuntimeException ex) { getLogger().log(Level.WARNING, "UI action failed for " + player.getUniqueId(), ex); }
        });
        server.getPluginManager().registerEvents(this, this);
        server.getServicesManager().register(TwilightUi.class, this, this, ServicePriority.Normal);
        modules = new ModuleRegistry();
        server.getServicesManager().register(TwilightModules.class, modules, this, ServicePriority.Normal);
        var pages = new PageRuntime(this, this, modules, modules::reloadHtml);
        pages.enable();
        server.getServicesManager().register(TwilightPages.class, pages, this, ServicePriority.Normal);
        server.getScheduler().runTaskTimer(this, () -> connections.values().forEach(Peer::expireHtml), 20, 20);
        server.getOnlinePlayers().forEach(this::hello);
    }

    private void hello(Player player) {
        if (!player.isOnline() || !player.getListeningPluginChannels().contains(Frame.CHANNEL)) return;
        if (connections.containsKey(player.getUniqueId())) return;
        java.util.function.Consumer<byte[]> send = bytes -> player.sendPluginMessage(this, Frame.CHANNEL, bytes);
        Peer peer = new Peer(send, modules.new Link(player, send));
        connections.put(player.getUniqueId(), peer);
        peer.setEnabled(uiCommand.enabled());
    }

    @EventHandler public void registered(PlayerRegisterChannelEvent event) {
        if (Frame.CHANNEL.equals(event.getChannel())) hello(event.getPlayer());
    }
    @EventHandler public void join(PlayerJoinEvent event) {
        getServer().getScheduler().runTask(this, () -> hello(event.getPlayer()));
    }
    @EventHandler public void unregistered(PlayerUnregisterChannelEvent event) {
        if (Frame.CHANNEL.equals(event.getChannel())) forget(event.getPlayer());
    }
    @EventHandler public void quit(PlayerQuitEvent event) { forget(event.getPlayer()); }
    @EventHandler public void disabled(PluginDisableEvent event) {
        modules.closeOwnedBy(event.getPlugin());
        connections.values().forEach(peer -> peer.closeOwnedBy(event.getPlugin()));
    }
    private void forget(Player player) {
        Peer peer = connections.remove(player.getUniqueId());
        if (peer != null) peer.disconnect();
    }
    @Override public void onDisable() {
        // Bukkit no longer permits outgoing messages from a disabled plugin.
        connections.values().forEach(Peer::disconnect);
        connections.clear();
        getServer().getServicesManager().unregisterAll(this);
        getServer().getMessenger().unregisterIncomingPluginChannel(this);
        getServer().getMessenger().unregisterOutgoingPluginChannel(this);
    }
    @Override public boolean ready(Player player) {
        if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("Use the Bukkit main thread");
        Peer peer = connections.get(player.getUniqueId());
        return peer != null && peer.ready();
    }
    @Override public Session open(Plugin owner, Player player, Layer layer, String page, JsonObject data, Map<String, Action> actions) {
        if (!ready(player)) throw new IllegalStateException("Client not ready");
        return connections.get(player.getUniqueId()).open(owner, layer, page, data, actions);
    }
    @Override public boolean supportsHtml(Player player) {
        return ready(player) && connections.get(player.getUniqueId()).supportsHtml();
    }
    @Override public Session openHtml(Plugin owner, Player player, Layer layer, String page, String html, JsonObject data, Map<String, Action> actions) {
        if (!supportsHtml(player)) throw new IllegalStateException("Client not ready for HTML");
        return connections.get(player.getUniqueId()).openHtml(owner, layer, page, html, data, actions);
    }
}
