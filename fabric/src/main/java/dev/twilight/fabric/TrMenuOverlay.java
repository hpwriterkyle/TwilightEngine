package dev.twilight.fabric;

import com.google.gson.JsonObject;
import dev.twilight.fabric.api.ClientModules;
import dev.twilight.fabric.api.HtmlSurface;
import dev.vellum.mod.VellumConfig;
import net.fabricmc.fabric.api.client.screen.v1.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.world.inventory.ClickType;
import java.util.Map;

/** Decorate the existing chest, never open a second screen and never replay a TrMenu command. */
public final class TrMenuOverlay {
    private static ClientModules.Endpoint channel;
    private static ContainerScreen current;
    private static int window, nonce;
    private static long revision;
    private static HtmlSurface panel;
    private static JsonObject model, bindings;
    private static boolean visible;
    private record Press(String key, int slot, int button, boolean shift, long time, int nonce) {}
    private static Press pending;

    private TrMenuOverlay() {}
    static void init() {
        channel = ClientModules.register("twilight.trmenu", 1, Map.of("show", TrMenuOverlay::show,
                "hide", data -> { if (matches(data)) hide(); }, "allow", TrMenuOverlay::allow), TrMenuOverlay::reset);
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen.getClass() != ContainerScreen.class) return;
            ScreenMouseEvents.allowMouseClick(screen).register((s,x,y,button) -> {
                if (!capturing(s)) return true;
                if (owns(s)) press(x, y, button);
                return false;
            });
            ScreenMouseEvents.allowMouseRelease(screen).register((s,x,y,b) -> !capturing(s));
            ScreenMouseEvents.allowMouseScroll(screen).register((s,x,y,h,v) -> {
                if (!capturing(s)) return true;
                if (owns(s)) panel.mouseScrolled(x,y,h,v);
                return false;
            });
            ScreenKeyboardEvents.allowKeyPress(screen).register((s,key,scan,mods) -> !capturing(s) || key == 256 || client.options.keyInventory.matches(key,scan));
            ScreenEvents.remove(screen).register(s -> { if (current == s) leave(); });
        });
    }
    static void tick(Minecraft client) {
        if (!channel.active() || !ModuleClient.htmlAllowed() || VellumConfig.CLIENT_SERVER_PAGES.get() == VellumConfig.ServerPages.BLOCK
                || !(client.screen instanceof ContainerScreen chest) || chest.getClass() != ContainerScreen.class || client.player == null
                || client.player.containerMenu != chest.getMenu()) { leave(); return; }
        if (current == chest) return;
        leave();
        current = chest;
        window = window % 999999999 + 1;
        var request = new JsonObject();
        request.addProperty("window", window);
        request.addProperty("rows", chest.getMenu().getRowCount());
        channel.action("watch", request);
    }
    private static void leave() {
        if (current != null && channel.active()) channel.action("leave", new JsonObject());
        reset();
    }
    private static void reset() { hide(); current = null; }
    private static void hide() {
        visible = false; pending = null; bindings = model = null; revision = 0;
        if (panel != null) panel.close();
        panel = null;
    }
    private static boolean matches(JsonObject packet) {
        return current != null && current == Minecraft.getInstance().screen && packet.get("window").getAsInt() == window;
    }
    // Suppress native input between a model update and the next successful frame.
    private static boolean capturing(Screen screen) { return current == screen && panel != null; }
    private static boolean owns(Screen screen) { return capturing(screen) && visible && panel.ready(); }
    private static void show(JsonObject packet) {
        if (!matches(packet)) return;
        try {
            visible = false; pending = null;
            revision = packet.get("revision").getAsLong();
            if (packet.has("html")) {
                if (panel != null) panel.close();
                panel = HtmlSurface.inline(packet.get("html").getAsString(), "trmenu");
            }
            var menu = packet.getAsJsonObject("trmenu");
            bindings = menu.getAsJsonObject("bindings");
            if (bindings == null || bindings.size() == 0 || bindings.size() > 128) { hide(); return; }
            model = new JsonObject(); model.add("trmenu", menu);
        } catch (RuntimeException malformed) { hide(); }
    }
    public static boolean render(ContainerScreen screen, GuiGraphics g, int x, int y) {
        if (current != screen || panel == null) return false;
        visible = panel.render(g, screen.width, screen.height, x, y, model, null);
        if (!visible) hide();
        return visible;
    }
    private static void press(double x, double y, int button) {
        if (button < 0 || button > 1 || pending != null && System.nanoTime() - pending.time < 1_000_000_000L) return;
        var hit = panel.hit(x, y);
        if (!hit.action().equals("trmenu") || !bindings.has(hit.id())) return;
        var value = bindings.get(hit.id());
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber() || !value.getAsString().matches("[0-9]{1,2}")) return;
        int slot = value.getAsInt();
        if (slot >= current.getMenu().getRowCount() * 9 || !current.getMenu().getSlot(slot).hasItem()) return;
        nonce = nonce % 999999999 + 1;
        pending = new Press(hit.id(), slot, button, Screen.hasShiftDown(), System.nanoTime(), nonce);
        var request = new JsonObject();
        request.addProperty("window", window); request.addProperty("nonce", nonce);
        request.addProperty("revision", revision); request.addProperty("key", hit.id());
        if (!channel.action("press", request)) pending = null;
    }
    private static void allow(JsonObject packet) {
        var click = pending;
        if (click == null || !matches(packet) || !owns(current) || packet.get("revision").getAsLong() != revision
                || packet.get("nonce").getAsInt() != click.nonce || !packet.get("key").getAsString().equals(click.key)) return;
        pending = null;
        var client = Minecraft.getInstance();
        var menu = current.getMenu();
        if (client.player == null || client.gameMode == null || client.player.containerMenu != menu
                || System.nanoTime() - click.time > 1_000_000_000L || !menu.getSlot(click.slot).hasItem()) return;
        client.gameMode.handleInventoryMouseClick(menu.containerId, click.slot, click.button,
                click.shift ? ClickType.QUICK_MOVE : ClickType.PICKUP, client.player);
    }
}
