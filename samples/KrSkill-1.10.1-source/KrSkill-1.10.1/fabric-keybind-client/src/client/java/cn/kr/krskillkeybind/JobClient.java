package cn.kr.krskillkeybind;

import com.google.gson.JsonObject;
import dev.twilight.fabric.api.ClientModules;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public final class JobClient {
    private static KeyBinding openKey;
    private static ClientModules.Endpoint skills;
    public static boolean active() { return skills != null && skills.active(); }
    public static void initialize() {
        SkillHud.initialize();
        openKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.krskillkeybind.jobs", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.krskillkeybind"));
        skills = ClientModules.registerHtml("krskill", 2, Map.of(
                "jobs", JobClient::display,
                "auto", AutoAttackScreen::display,
                "skills", SkillHud::update,
                "targets", TargetHud::update,
                "combat", CombatClient::update), JobClient::reset,
                java.util.Set.of("auto", "cursor", "jobs", "skills", "targets"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openKey.wasPressed()) {
                if (active() && client.player != null && client.currentScreen == null) {
                    var request = new JsonObject();
                    request.addProperty("action", "open");
                    act(request);
                }
            }
        });
    }
    static boolean act(JsonObject request) { return skills.action("job", request); }
    static void press(String trigger) {
        var input = new JsonObject();
        input.addProperty("trigger", trigger);
        skills.action("press", input);
    }
    static void roll(String direction) {
        var input = new JsonObject();
        input.addProperty("direction", direction);
        skills.action("roll", input);
    }
    private static void reset() {
        KrSkillKeybindClient.resetInputLimits();
        CombatClient.reset();
        TargetHud.reset();
        SkillHud.reset();
        var client = MinecraftClient.getInstance();
        if (client.currentScreen instanceof AutoAttackScreen && client.player != null) client.player.closeHandledScreen();
        if (client.currentScreen instanceof GemScreen
                || client.currentScreen instanceof AttackScreen) client.setScreen(null);
    }
    private static void display(JsonObject state) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (state.has("closed")) {
            if (client.currentScreen instanceof GemScreen screen && screen.session().equals(state.get("session").getAsString())) { screen.serverClosed(); client.setScreen(null); }
            else if (client.currentScreen instanceof AttackScreen screen && screen.session().equals(state.get("session").getAsString())) { screen.serverClosed(); client.setScreen(null); }
            return;
        }
        if (client.currentScreen instanceof AttackScreen screen && screen.session().equals(state.get("session").getAsString())) screen.update(state);
        else if (client.currentScreen instanceof GemScreen screen && screen.session().equals(state.get("session").getAsString())) screen.update(state);
        else if (state.has("open") && state.get("open").getAsBoolean()) client.setScreen(state.has("view") && state.get("view").getAsString().equals("attacks") ? new AttackScreen(state) : new GemScreen(state));
    }
}
