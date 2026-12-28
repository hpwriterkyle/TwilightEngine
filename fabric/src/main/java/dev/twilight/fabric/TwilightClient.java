package dev.twilight.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.twilight.protocol.Frame;
import dev.twilight.protocol.Frame.Type;
import dev.vellum.mod.client.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.C2SPlayChannelEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.*;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

public final class TwilightClient implements ClientModInitializer {
    private static final Logger LOG = LoggerFactory.getLogger("TwilightEngine");
    private static final ResourceLocation HUD = ResourceLocation.parse("twilight:remote");
    private record View(long id, String url, DocumentDriver driver, VellumScreen screen) {}
    private final Map<Type, View> views = new EnumMap<>(Type.class);
    private boolean offered, enabled;

    @Override public void onInitializeClient() {
        PayloadTypeRegistry.playC2S().register(UiPayload.ID, UiPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(UiPayload.ID, UiPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(UiPayload.ID, (payload, ctx) -> {
            if (ctx.client().player != ctx.player()) return;
            try { receive(Frame.decode(payload.bytes())); }
            catch (IllegalArgumentException ignored) { /* Unknown version / malformed frame. */ }
        });
        C2SPlayChannelEvents.UNREGISTER.register((handler, sender, client, channels) -> {
            if (channels.contains(UiPayload.ID.id())) client.execute(() -> {
                if (client.getConnection() == handler) { offered = enabled = false; clear(); }
            });
        });
        // Fabric may fire this from Netty. Vellum documents and native menus belong to the render thread.
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            if (client.getConnection() != null && client.getConnection() != handler) return;
            offered = enabled = false;
            clear();
            PlayerHud.INSTANCE.reset();
        }));
        ClientCommandRegistrationCallback.EVENT.register((commands, access) -> commands.register(literal("twui")
            .then(literal("on").executes(ctx -> consent(true)))
            .then(literal("off").executes(ctx -> consent(false)))
            .then(literal("xp").executes(ctx -> PlayerHud.INSTANCE.toggleXp(ctx.getSource())))
            .then(PlayerHud.INSTANCE.commands())));
        ClientTickEvents.END_CLIENT_TICK.register(client -> ModuleClient.tick());
        ClientTickEvents.END_CLIENT_TICK.register(PlayerHud.INSTANCE::tick);
    }

    private static void tell(String text) {
        var player = Minecraft.getInstance().player;
        if (player != null) player.displayClientMessage(Component.literal("[Twilight] " + text), false);
    }

    private int consent(boolean allow) {
        if (!offered) { tell("当前服务器未提供 Twilight 界面。"); return 0; }
        if (enabled == allow) return 1;
        enabled = allow;
        if (!allow) clear();
        send(Frame.control(allow ? Type.READY : Type.DISABLE, 0));
        if (allow) ModuleClient.connect(TwilightClient::send);
        tell(allow ? "已允许本次连接的自定义界面。使用 /twui off 随时退出。" : "已关闭服务器自定义界面。");
        return 1;
    }

    private void receive(Frame frame) {
        if (frame.type() == Type.HELLO) {
            if (!offered) tell("本服提供自定义界面。信任该服务器时，输入 /twui on 启用本次连接。");
            offered = true;
            if (enabled) { clear(); send(Frame.control(Type.READY, 0)); ModuleClient.connect(TwilightClient::send); }
            return;
        }
        if (!enabled) return;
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
        Type layer = frame.type();
        remove(layer);
        String[] parts = frame.key().split(":", 2);
        var page = ResourceLocation.fromNamespaceAndPath(parts[0], "twilight/" + parts[1] + ".html");
        // Never replace inventory, confirmation dialogs, chat, or other mods' screens.
        if ((layer == Type.SCREEN && client.screen != null) || client.getResourceManager().getResource(page).isEmpty()) {
            send(Frame.control(Type.CLOSE, frame.session()));
            tell("无法打开 " + frame.key() + "，请关闭其他界面并检查资源包。");
            return;
        }
        String url = page.toString();
        try {
            VellumScreen screen = null;
            DocumentDriver driver;
            if (layer == Type.SCREEN) {
                screen = VellumScreens.open(url, frame.data());
                driver = screen.driver();
            } else {
                VellumHud.register(HUD, url, VellumHud.Input.WHEN_CHAT_OPEN);
                VellumHud.push(HUD, frame.data());
                driver = VellumHud.show(HUD);
            }
            View view = new View(frame.session(), url, driver, screen);
            views.put(layer, view);
            driver.onMessage("action", message -> action(layer, view, message));
            driver.onClose(() -> {
                if (views.remove(layer, view)) {
                    // A self-close can run inside Vellum's overlay iteration. Only clear data here.
                    if (layer == Type.HUD) VellumHud.push(HUD, new JsonObject());
                    if (enabled) send(Frame.control(Type.CLOSE, view.id));
                }
            });
        } catch (RuntimeException ex) {
            LOG.warn("Failed to open {}", url, ex);
            remove(layer);
            send(Frame.control(Type.CLOSE, frame.session()));
        }
    }

    private void action(Type layer, View view, JsonElement value) {
        if (!enabled || views.get(layer) != view || !view.url.equals(view.driver.url()) || !value.isJsonObject()) return;
        try { send(Frame.action(view.id, value)); }
        catch (IllegalArgumentException badAction) { tell("页面动作格式无效或数据过大。"); }
    }

    private static void send(Frame frame) {
        if (Minecraft.getInstance().getConnection() != null) ClientPlayNetworking.send(new UiPayload(frame.encode()));
    }

    private void remove(Type layer) {
        View view = views.remove(layer);
        if (view == null) return;
        if (layer == Type.HUD) {
            VellumHud.unregister(HUD);
        } else if (Minecraft.getInstance().screen == view.screen) {
            Minecraft.getInstance().setScreen(null);
        }
    }
    private void clear() { ModuleClient.disconnect(); remove(Type.SCREEN); remove(Type.HUD); }
}
