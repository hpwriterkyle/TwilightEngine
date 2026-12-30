package dev.twilight.bukkit.pages;

import com.google.gson.JsonObject;
import dev.twilight.bukkit.api.*;
import dev.twilight.protocol.Frame;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import java.lang.reflect.Method;
import java.util.*;
import java.util.function.BiConsumer;

/** File-backed screens share TwilightUi's existing HTML cache, session checks and transport. */
public final class PageRuntime implements TwilightPages, Listener, CommandExecutor {
    private record Handler(Plugin owner, BiConsumer<Player, TwilightUi.Session> fn) {}
    private final JavaPlugin plugin;
    private final TwilightUi ui;
    private final Map<String, Handler> handlers = new HashMap<>();
    private final Map<UUID, View> views = new HashMap<>();
    private final TrMenuBridge bridge;
    private final Runnable reloadHtml;
    private Catalog catalog;
    private Method placeholders;
    private long ticks;

    public PageRuntime(JavaPlugin plugin, TwilightUi ui, TwilightModules modules, Runnable reloadHtml) {
        this.reloadHtml = reloadHtml;
        this.plugin = plugin;
        this.ui = ui;
        bridge = new TrMenuBridge(plugin, ui, modules);
    }
    public void enable() {
        if (!plugin.getDataFolder().toPath().resolve("pages").toFile().exists()) plugin.saveResource("pages/welcome.html", false);
        if (!plugin.getDataFolder().toPath().resolve("menus/trmenu").toFile().exists()) {
            plugin.saveResource("menus/trmenu/bridge.yml", false);
            plugin.saveResource("menus/trmenu/example.html.disabled", false);
        }
        plugin.getCommand("twpage").setExecutor(this);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        reload(plugin.getServer().getConsoleSender());
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
    }
    private void reload(CommandSender sender) {
        Catalog next;
        try { next = Catalog.read(plugin.getDataFolder().toPath()); reloadHtml.run(); }
        catch (Exception ex) { sender.sendMessage("[Twilight] 保留旧配置，加载失败：" + ex.getMessage()); return; }
        for (View view : List.copyOf(views.values())) view.session.close();
        views.clear();
        catalog = next;
        placeholders = null;
        Plugin papi = plugin.getServer().getPluginManager().getPlugin("PlaceholderAPI");
        if (papi != null && papi.isEnabled()) try {
            placeholders = papi.getClass().getClassLoader().loadClass("me.clip.placeholderapi.PlaceholderAPI")
                    .getMethod("setPlaceholders", OfflinePlayer.class, String.class);
        } catch (ReflectiveOperationException | LinkageError ex) { plugin.getLogger().warning("PlaceholderAPI unavailable: " + ex); }
        bridge.reload(next);
        sender.sendMessage("[Twilight] 页面 " + next.pages().size() + "，TrMenu 模板 " + next.skins().size());
    }
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            if (sender.hasPermission("twilight.pages.reload")) reload(sender);
            else sender.sendMessage("没有重载页面的权限。");
        } else if (sender instanceof Player player && args.length == 2 && args[0].equalsIgnoreCase("open")) {
            open(player, args[1]);
        } else return false;
        return true;
    }
    // Exact, argument-free shortcuts only. Never intercept a registered plugin command or a cancelled event.
    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void shortcut(PlayerCommandPreprocessEvent event) {
        if (catalog == null || !event.getMessage().startsWith("/")) return;
        String alias = event.getMessage().substring(1).toLowerCase(Locale.ROOT);
        String target = catalog.aliases().get(alias);
        if (target == null || plugin.getServer().getPluginCommand(alias) != null
                || plugin.getServer().getHelpMap().getHelpTopic("/" + alias) != null) return;
        event.setCancelled(true);
        open(event.getPlayer(), target);
    }
    @EventHandler public void disabled(PluginDisableEvent event) {
        handlers.values().removeIf(h -> h.owner() == event.getPlugin());
        if (event.getPlugin().getName().equals("PlaceholderAPI")) placeholders = null;
        if (event.getPlugin().getName().equals("TrMenu")) bridge.disable();
    }
    @Override public void register(Plugin owner, String key, BiConsumer<Player, TwilightUi.Session> handler) {
        String id = owner.getName().toLowerCase(Locale.ROOT) + ":" + key;
        if (!owner.isEnabled() || !Frame.validName(key) || handlers.putIfAbsent(id, new Handler(owner, Objects.requireNonNull(handler))) != null)
            throw new IllegalArgumentException("Invalid or duplicate action: " + id);
    }
    @Override public boolean open(Player player, String id) {
        Template page = catalog == null ? null : catalog.pages().get(id);
        if (page == null || !allowed(player, page.permission())) { player.sendMessage("页面不存在或无权访问。"); return false; }
        if (!ui.supportsHtml(player)) { player.sendMessage("页面暂不可用，请检查服务器 UI 开关、客户端版本和 Vellum 的服务端页面设置。"); return false; }
        var view = new View(player, page);
        Map<String, TwilightUi.Action> actions = new HashMap<>();
        page.buttons().forEach((name, button) -> actions.put(name, (session, ignored) -> view.click(name, button)));
        try {
            view.data = view.snapshot();
            view.session = ui.openHtml(plugin, player, TwilightUi.Layer.SCREEN, "pages:" + id, page.html(), view.data, actions);
            views.put(player.getUniqueId(), view);
            return true;
        } catch (IllegalArgumentException ex) { player.sendMessage("页面数据超过限制。"); return false; }
    }
    private static boolean allowed(Player p, String permission) { return permission.isEmpty() || p.hasPermission(permission); }
    private String resolve(Player p, String token) {
        if (placeholders == null) return "";
        try {
            String text = (String) placeholders.invoke(null, p, token);
            return text == null || text.equals(token) ? "" : text;
        } catch (ReflectiveOperationException | LinkageError ex) { return ""; }
    }
    private void tick() {
        ticks++;
        if (catalog == null) return;
        if (ticks % catalog.interval() == 0) bridge.tick();
        if (views.isEmpty()) return;
        for (var view : List.copyOf(views.values())) {
            if (!view.session.active() || !view.player.isOnline()) views.remove(view.player.getUniqueId(), view);
            else if (view.page.refresh() > 0 && ticks % view.page.refresh() == 0) view.update();
        }
    }
    private final class View {
        final Player player;
        final Template page;
        final Map<String, Long> cooldowns = new HashMap<>();
        TwilightUi.Session session;
        JsonObject data;
        View(Player player, Template page) { this.player = player; this.page = page; }
        JsonObject snapshot() {
            var root = new JsonObject();
            var who = new JsonObject();
            who.addProperty("name", player.getName());
            who.addProperty("health", player.getHealth());
            who.addProperty("level", player.getLevel());
            who.addProperty("world", player.getWorld().getName());
            root.add("player", who);
            var server = new JsonObject();
            server.addProperty("online", plugin.getServer().getOnlinePlayers().size());
            root.add("server", server);
            var flags = new JsonObject();
            page.buttons().forEach((k, b) -> flags.addProperty(k, allowed(player, b.permission())));
            root.add("allowed", flags);
            page.placeholders().forEach((k, v) -> root.addProperty(k, resolve(player, v)));
            return root;
        }
        void update() {
            if (!allowed(player, page.permission())) { session.close(); return; }
            try {
                JsonObject latest = snapshot();
                if (!latest.equals(data) && session.update(latest)) data = latest;
            } catch (IllegalArgumentException tooLarge) { session.close(); }
        }
        void click(String name, Template.Button button) {
            if (!session.active() || !player.isOnline() || !allowed(player, page.permission()) || !allowed(player, button.permission())) return;
            if (ticks < cooldowns.getOrDefault(name, 0L)) return;
            cooldowns.put(name, ticks + button.cooldown());
            switch (button.kind()) {
                case "tw-close" -> session.close();
                case "tw-refresh" -> update();
                case "tw-open" -> open(player, button.value());
                case "tw-command" -> { session.close(); player.performCommand(button.value()); }
                case "tw-message" -> player.sendMessage(button.value());
                case "tw-action" -> {
                    var handler = handlers.get(button.value());
                    if (handler != null && handler.owner().isEnabled()) handler.fn().accept(player, session);
                    else player.sendMessage("该功能暂不可用。");
                }
            }
        }
    }
}
