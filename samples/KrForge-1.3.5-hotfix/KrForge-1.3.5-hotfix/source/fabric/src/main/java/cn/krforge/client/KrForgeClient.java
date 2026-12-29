package cn.krforge.client;

import com.google.gson.JsonObject;
import dev.twilight.fabric.api.ClientModules;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import java.util.Map;

public final class KrForgeClient implements ClientModInitializer {
    static JsonObject state = new JsonObject();
    private static ClientModules.Endpoint workshop;

    @Override public void onInitializeClient() {
        workshop = ClientModules.registerHtml("krforge", 2, Map.of("workshop", KrForgeClient::display), KrForgeClient::reset, java.util.Set.of("workshop"));
    }

    // The server publishes after opening the real inventory. A matching title alone is not an invitation.
    private static void display(JsonObject next) {
        var client = MinecraftClient.getInstance();
        if (client.player == null || !(client.currentScreen instanceof GenericContainerScreen screen)
                || !screen.getTitle().getString().equals("KrForge · 装备工坊")) return;
        if (next.get("session").equals(state.get("session"))
                && state.get("version").getAsLong() > next.get("version").getAsLong()) return;
        state = next;
        if (!(screen instanceof ForgeScreen)) {
            client.setScreen(new ForgeScreen(screen.getScreenHandler(), client.player.getInventory(), screen.getTitle()));
        }
    }

    static void action(String action, String affix) {
        if (!state.has("session")) return;
        var request = new JsonObject();
        request.add("session", state.get("session"));
        request.add("version", state.get("version"));
        request.addProperty("action", action);
        request.addProperty("affix", affix);
        workshop.action("operate", request);
    }

    private static void reset() {
        state = new JsonObject();
        var client = MinecraftClient.getInstance();
        if (client.currentScreen instanceof ForgeScreen && client.player != null) client.player.closeHandledScreen();
    }
}
