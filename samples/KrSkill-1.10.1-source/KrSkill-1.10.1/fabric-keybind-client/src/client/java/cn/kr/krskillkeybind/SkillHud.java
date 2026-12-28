package cn.kr.krskillkeybind;

import com.google.gson.*;
import dev.twilight.fabric.api.HtmlSurface;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import java.util.*;

final class SkillHud {
    private static final HtmlSurface bar = new HtmlSurface("krskill:twilight/skills.html", "skills");
    private static JsonObject model;
    private static JsonObject state = new JsonObject();
    private SkillHud() { }
    static void initialize() {
        HudRenderCallback.EVENT.register((ctx, tickDelta) -> render(ctx));
    }
    static void update(JsonObject next) { state = next; model = null; }
    static void reset() { state = new JsonObject(); model = null; bar.close(); }
    private static JsonObject view() {
        var result = new JsonObject();
        var cells = new JsonArray();
        double mana = state.has("mana") ? state.get("mana").getAsDouble() : 0;
        for (var value : state.getAsJsonArray("slots")) {
            var slot = value.getAsJsonObject();
            String trigger = str(slot, "trigger");
            if (trigger.equals("LEFT") || trigger.equals("RIGHT")) continue;
            JsonObject cell = SkillView.icon(slot);
            cell.addProperty("key", KrSkillKeybindClient.bindingLabel(trigger));
            long ms = slot.has("cooldownMs") ? slot.get("cooldownMs").getAsLong() : 0;
            cell.addProperty("timer", ms > 0 ? format(ms / 1000.0) : "");
            cell.addProperty("low", slot.has("manaCost") && slot.get("manaCost").getAsInt() > mana);
            cells.add(cell);
        }
        result.add("cells", cells);
        return result;
    }
    private static void render(DrawContext ctx) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options.hudHidden || client.currentScreen != null || !state.has("slots")) return;
        if (model == null) model = view();
        bar.renderHud(ctx, model);
    }
    private static String str(JsonObject value, String key) { return value.has(key) ? value.get(key).getAsString() : ""; }
    private static String format(double seconds) { return seconds >= 10 ? String.format(Locale.ROOT, "%.0f", seconds) : String.format(Locale.ROOT, "%.1f", seconds); }
}



