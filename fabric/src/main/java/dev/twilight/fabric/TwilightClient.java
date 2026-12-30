package dev.twilight.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.twilight.protocol.Frame;
import dev.twilight.protocol.Frame.Type;
import dev.vellum.mod.VellumConfig;
import dev.vellum.mod.client.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.C2SPlayChannelEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.*;
import java.util.concurrent.*;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

public final class TwilightClient implements ClientModInitializer {
    private static final Logger LOG = LoggerFactory.getLogger("TwilightEngine");
    private static final ResourceLocation HUD = ResourceLocation.parse("twilight:remote");
    private static final Executor CACHE_IO = new ThreadPoolExecutor(0, 1, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(8), Thread.ofPlatform().daemon().name("Twilight HTML cache").factory());
    private record View(long id, String url, DocumentDriver driver, VellumScreen screen) {}
    private final Map<Type, View> views = new EnumMap<>(Type.class);
    private final UiConsent consent = new UiConsent();
    private ConfirmScreen prompt;
    private HtmlSync html;

    @Override public void onInitializeClient() {
        TrMenuOverlay.init();
        PayloadTypeRegistry.playC2S().register(UiPayload.ID, UiPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(UiPayload.ID, UiPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(UiPayload.ID, (payload, ctx) -> {
            if (ctx.client().player != ctx.player()) return;
            try { receive(Frame.decode(payload.bytes())); }
            catch (IllegalArgumentException ignored) { /* Unknown version / malformed frame. */ }
        });
        C2SPlayChannelEvents.UNREGISTER.register((handler, sender, client, channels) -> {
            if (channels.contains(UiPayload.ID.id())) client.execute(() -> {
                if (client.getConnection() == handler) clear();
            });
        });
        // Fabric may fire this from Netty. Vellum documents and native menus belong to the render thread.
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            if (client.getConnection() != null && client.getConnection() != handler) return;
            consent.disconnect();
            clear();
            PlayerHud.INSTANCE.reset();
        }));
        // Never shadow the Bukkit command on multiplayer servers. Only the integrated server uses a local command.
        ClientCommandRegistrationCallback.EVENT.register((commands, access) -> {
            if (Minecraft.getInstance().hasSingleplayerServer()) {
                commands.register(literal("twui").requires(source -> source.getPlayer().hasPermissions(2))
                        .then(literal("xp").executes(ctx -> PlayerHud.INSTANCE.toggleXp(ctx.getSource())))
                        .then(PlayerHud.INSTANCE.commands()));
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ModuleClient.tick();
            TrMenuOverlay.tick(client);
            if (prompt != null && client.screen == null && client.getOverlay() == null && client.player != null)
                client.setScreen(prompt);
            if (html != null) html.tick(System.nanoTime());
        });
        ClientTickEvents.END_CLIENT_TICK.register(PlayerHud.INSTANCE::tick);
    }

    private static void tell(String text) {
        var player = Minecraft.getInstance().player;
        if (player != null) player.displayClientMessage(Component.literal("[Twilight] " + text), false);
    }

    private void connect() {
        var client = Minecraft.getInstance();
        var server = client.getCurrentServer();
        var policy = consent.hello(VellumConfig.CLIENT_SERVER_PAGES.get());
        send(Frame.control(Type.READY, 0));
        if (server != null && policy == VellumConfig.ServerPages.ASK) {
            // Wait for the world to load. Do not interrupt a screen or a resource pack prompt.
            prompt = new ConfirmScreen(allow -> {
                if (prompt == null || client.screen != prompt || client.getCurrentServer() != server) return;
                consent.answer(allow);
                prompt = null;
                client.setScreen(null);
                negotiateModules(client, allow ? server.ip : null);
            }, Component.literal("允许此服务器提供 HTML 界面？"),
                    Component.literal("允许后会缓存此服务器的 HTML 并运行页面脚本。仅对本次连接有效。"));
            return;
        }
        negotiateModules(client, server != null && policy == VellumConfig.ServerPages.ALLOW ? server.ip : null);
    }

    // The server accepts one module list per handshake. Wait for ASK before advertising HTML modules.
    private void negotiateModules(Minecraft client, String address) {
        if (address != null) {
            var cache = new HtmlCache(client.gameDirectory.toPath().resolve("twilight-html-cache"), address);
            html = new HtmlSync(cache, VellumConfig.CLIENT_MAX_INLINE_HTML.get(), CACHE_IO, client, reply -> {
                if (reply.type() == Type.HTML_FAILED) tell("HTML 同步失败，未应用本次更新。");
                send(reply);
            }, page -> show(page.layer(), page.session(), "", page.html(), page.data()));
            send(Frame.control(Type.HTML_CAPABLE, 0));
        }
        ModuleClient.connect(TwilightClient::send, html == null ? 0 : VellumConfig.CLIENT_MAX_INLINE_HTML.get());
    }

    private void receive(Frame frame) {
        if (frame.type() == Type.HELLO) {
            // A plugin reload may offer a fresh connection without a Minecraft disconnect.
            if (consent.enabled()) clear();
            connect();
            return;
        }
        if (frame.type() == Type.DISABLE) { clear(); return; }
        if (frame.type() == Type.HUD_CONTROL) {
            tell(PlayerHud.INSTANCE.control(frame.key(), frame.data().get("mode").getAsString()));
            return;
        }
        if (!consent.enabled()) return;
        if (frame.type() == Type.HTML_SCREEN || frame.type() == Type.HTML_HUD) {
            if (html == null) return;
            Type layer = frame.type() == Type.HTML_HUD ? Type.HUD : Type.SCREEN;
            View old = views.get(layer);
            // Only an update of the same session keeps its current document and actions live.
            if (old != null && old.id != frame.session()) remove(layer);
            html.offer(layer, frame);
            return;
        }
        if (html != null && (frame.type() == Type.HTML_PART || frame.type() == Type.HTML_SHOW || frame.type() == Type.CLOSE)) {
            html.receive(frame);
            if (frame.type() != Type.CLOSE) return;
        }
        if (frame.type() == Type.ATTACH || frame.type() == Type.DETACH || frame.type() == Type.STATE || frame.type() == Type.PART) {
            ModuleClient.receive(frame);
            return;
        }
        if (frame.type() == Type.SCREEN || frame.type() == Type.HUD) {
            open(frame);
            return;
        }
        for (var entry : views.entrySet()) {
            View view = entry.getValue();
            if (view.id != frame.session()) continue;
            if (frame.type() == Type.CLOSE) remove(entry.getKey());
            else if (frame.type() == Type.UPDATE && view.url.equals(view.driver.url())) {
                if (entry.getKey() == Type.HUD) VellumHud.push(HUD, frame.data());
                else view.driver.push(frame.data());
            }
            return;
        }
    }

    private void open(Frame frame) {
        var client = Minecraft.getInstance();
        String[] parts = frame.key().split(":", 2);
        var page = ResourceLocation.fromNamespaceAndPath(parts[0], "twilight/" + parts[1] + ".html");
        if (client.getResourceManager().getResource(page).isEmpty()) {
            remove(frame.type());
            send(Frame.control(Type.CLOSE, frame.session()));
            tell("无法打开 " + frame.key() + "，请检查资源包。");
            return;
        }
        show(frame.type(), frame.session(), page.toString(), null, frame.data());
    }

    private void show(Type layer, long session, String url, String source, JsonObject data) {
        remove(layer);
        // Check again at commit: inventory, chat or a confirmation may have opened during the transfer.
        if (layer == Type.SCREEN && Minecraft.getInstance().screen != null) {
            send(Frame.control(Type.CLOSE, session));
            tell("无法打开页面，请先关闭其他界面。");
            return;
        }
        try {
            VellumScreen screen = null;
            DocumentDriver driver;
            if (layer == Type.SCREEN) {
                screen = source == null ? VellumScreens.open(url, data) : VellumScreens.openRemote(source, data);
                driver = screen.driver();
            } else {
                VellumHud.register(HUD, url, VellumHud.Input.WHEN_CHAT_OPEN);
                VellumHud.push(HUD, data);
                driver = VellumHud.show(HUD);
                if (source != null) driver.remoteHtml(source);
            }
            View view = new View(session, url, driver, screen);
            views.put(layer, view);
            driver.onMessage("action", message -> action(layer, view, message));
            driver.onClose(() -> {
                if (views.remove(layer, view)) {
                    if (html != null) html.cancel(layer);
                    // A self-close can run inside Vellum's overlay iteration. Only clear data here.
                    if (layer == Type.HUD) VellumHud.push(HUD, new JsonObject());
                    if (consent.enabled()) send(Frame.control(Type.CLOSE, view.id));
                }
            });
        } catch (RuntimeException ex) {
            LOG.warn("Failed to open {}", url, ex);
            remove(layer);
            if (layer == Type.HUD) VellumHud.unregister(HUD);
            send(Frame.control(Type.CLOSE, session));
        }
    }

    private void action(Type layer, View view, JsonElement value) {
        if (!consent.enabled() || views.get(layer) != view || !view.url.equals(view.driver.url()) || !value.isJsonObject()) return;
        try { send(Frame.action(view.id, value)); }
        catch (IllegalArgumentException badAction) { tell("页面动作格式无效或数据过大。"); }
    }

    private static void send(Frame frame) {
        if (Minecraft.getInstance().getConnection() != null) ClientPlayNetworking.send(new UiPayload(frame.encode()));
    }

    private void remove(Type layer) {
        if (html != null) html.cancel(layer);
        View view = views.remove(layer);
        if (view == null) return;
        if (layer == Type.HUD) {
            VellumHud.unregister(HUD);
        } else if (Minecraft.getInstance().screen == view.screen) {
            Minecraft.getInstance().setScreen(null);
        }
    }
    private void clear() {
        consent.disable();
        var client = Minecraft.getInstance();
        if (prompt != null && client.screen == prompt) client.setScreen(null);
        prompt = null;
        ModuleClient.disconnect();
        remove(Type.SCREEN);
        remove(Type.HUD);
        html = null;
    }
}
