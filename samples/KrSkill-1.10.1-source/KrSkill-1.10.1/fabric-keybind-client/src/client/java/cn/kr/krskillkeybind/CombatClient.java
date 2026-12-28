package cn.kr.krskillkeybind;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ShieldItem;
import net.minecraft.util.Hand;
import org.lwjgl.glfw.GLFW;

public final class CombatClient {
    private static boolean enabled, allowed = true, keyShield;
    private static long lastUpdate;
    private static KeyBinding shield, roll;
    private static boolean warned;
    public static void initialize() {
        shield = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.krskillkeybind.shield", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_B, "key.categories.krskillkeybind"));
        roll = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.krskillkeybind.roll", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, "key.categories.krskillkeybind"));
        ClientTickEvents.START_CLIENT_TICK.register(CombatClient::releaseBlockedShield);
        ClientTickEvents.END_CLIENT_TICK.register(CombatClient::tick);
    }
    public static boolean blocked() { return enabled && System.currentTimeMillis() - lastUpdate < 5000 && !allowed; }
    static void reset() { enabled = false; allowed = true; keyShield = false; lastUpdate = 0; }
    static void update(com.google.gson.JsonObject state) {
        enabled = state.get("enabled").getAsBoolean();
        allowed = state.get("allowed").getAsBoolean();
        String animation = state.get("animation").getAsString();
        lastUpdate = System.currentTimeMillis();
        releaseBlockedShield(MinecraftClient.getInstance());
        if (!animation.isBlank() && !animation.equals("krskill_roll")) play(animation);
    }
    private static void releaseBlockedShield(MinecraftClient client) {
        if (!blocked() || client.player == null || client.interactionManager == null) return;
        if (client.player.isUsingItem() && client.player.getActiveItem().getItem() instanceof ShieldItem) {
            // Also sends RELEASE_USE_ITEM to the server, ending the real block.
            client.interactionManager.stopUsingItem(client.player);
        }
    }
    private static void tick(MinecraftClient client) {
        if (client.player == null || client.interactionManager == null || client.getNetworkHandler() == null) return;
        if (!JobClient.active()) { while (roll.wasPressed()) {} return; }
        boolean shieldUse = client.player.isUsingItem() && client.player.getActiveItem().getItem() instanceof ShieldItem;
        if ((blocked() || client.currentScreen != null || (keyShield && !shield.isPressed())) && shieldUse) client.interactionManager.stopUsingItem(client.player);
        if (client.currentScreen != null) { keyShield = false; while (roll.wasPressed()) {} return; }
        while (roll.wasPressed()) {
            if (shieldUse) client.interactionManager.stopUsingItem(client.player);
            boolean forward = client.options.forwardKey.isPressed(), back = client.options.backKey.isPressed();
            boolean left = client.options.leftKey.isPressed(), right = client.options.rightKey.isPressed();
            // A/D outrank W/S; opposing keys cancel within their own axis.
            String direction = left != right ? (left ? "left" : "right")
                    : forward != back ? (forward ? "forward" : "back") : "forward";
            JobClient.roll(direction);
        }
        keyShield = shield.isPressed();
        if (keyShield && !blocked() && !client.player.isUsingItem()) {
            for (Hand hand : Hand.values()) {
                if (client.player.getStackInHand(hand).getItem() instanceof ShieldItem && !client.player.getItemCooldownManager().isCoolingDown(client.player.getStackInHand(hand).getItem())) {
                    client.interactionManager.interactItem(client.player, hand); break;
                }
            }
        }
    }
    /** Public Punchy API only; Punchy remains optional. */
    private static void play(String animation) {
        try {
            Class<?> api = Class.forName("punchy.api.PunchyApi");
            if (!Boolean.TRUE.equals(api.getMethod("clipExists", String.class).invoke(null, animation))) {
                if (!warned) { warned = true; System.err.println("[KrSkill] Missing Punchy clip: " + animation); }
                return;
            }
            Class<?> request = Class.forName("punchy.api.PunchyApi$ClipRequest");
            Object clip = request.getMethod("named", String.class).invoke(null, animation);
            clip = request.getMethod("bothArms").invoke(clip);
            clip = request.getMethod("priority", int.class).invoke(clip, 100);
            clip = request.getMethod("kick", boolean.class).invoke(clip, true);
            api.getMethod("playClip", String.class, request).invoke(null, "krskill_combat", clip);
        } catch (ClassNotFoundException ignored) {
            // Combat and server movement work without the optional animation mod.
        } catch (ReflectiveOperationException ex) {
            if (!warned) { warned = true; System.err.println("[KrSkill] Punchy API: " + ex); }
        }
    }
}
