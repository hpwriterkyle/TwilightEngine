package cn.kr.krskillkeybind;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

import java.util.List;

public final class KrSkillKeybindClient implements ClientModInitializer {
    private static final String CATEGORY = "key.categories.krskillkeybind";
    private static final SkillInputThrottle SKILL_THROTTLE = new SkillInputThrottle();
    private static boolean pendingSwap;
    private static long lastSwapMenu = Long.MIN_VALUE;

    private static final List<KeySpec> KEYS = List.of(
            new KeySpec("key.krskillkeybind.r", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_R, "R"),
            new KeySpec("key.krskillkeybind.t", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_T, "T"),
            new KeySpec("key.krskillkeybind.g", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, "G"),
            new KeySpec("key.krskillkeybind.h", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_H, "H"),
            new KeySpec("key.krskillkeybind.v", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V, "V"),
            new KeySpec("key.krskillkeybind.q", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_Q, "Q"),
            new KeySpec("key.krskillkeybind.f", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F, "F")
    );

    @Override
    public void onInitializeClient() {
        CombatClient.initialize();
        TargetHud.initialize();
        JobClient.initialize();
        for (KeySpec spec : KEYS) {
            spec.binding = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                    spec.translationKey,
                    spec.type,
                    spec.defaultKey,
                    CATEGORY
            ));
        }

        ClientTickEvents.END_CLIENT_TICK.register(this::onEndTick);
    }

    private void onEndTick(MinecraftClient client) {
        // Consume vanilla queues; actual dispatch uses input events so duplicate vanilla bindings cannot swallow Q/F.
        for (KeySpec spec : KEYS) while (spec.binding != null && spec.binding.wasPressed()) { }
    }

    public static void resetInputLimits() {
        SKILL_THROTTLE.reset();
        pendingSwap = false;
        lastSwapMenu = Long.MIN_VALUE;
    }

    // 1.21.1 stores just one binding per physical key. If a skill binding won that
    // slot while opted out, hand its queued press back to the matching vanilla key.
    public static boolean vanillaPress(KeyBinding vanilla) {
        if (vanilla.wasPressed()) return true;
        for (var spec : KEYS) {
            if (spec.binding != null && spec.binding.equals(vanilla) && spec.binding.wasPressed()) return true;
        }
        return false;
    }

    public static boolean takeMenuSwap() {
        boolean requested = pendingSwap;
        pendingSwap = false;
        return requested;
    }

    public static void keyPressed(int key, int scanCode, int action) {
        if (action != GLFW.GLFW_PRESS) return;
        dispatch(binding -> binding.matchesKey(key, scanCode));
    }
    public static void mousePressed(int button, int action) {
        if (action != GLFW.GLFW_PRESS) return;
        dispatch(binding -> binding.matchesMouse(button));
    }
    private static void dispatch(java.util.function.Predicate<KeyBinding> matches) {
        var client = MinecraftClient.getInstance();
        if (!JobClient.active() || client.player == null || client.currentScreen != null) return;
        if (matches.test(client.options.swapHandsKey)
                && (Screen.hasShiftDown() || client.options.sneakKey.isPressed() || client.player.isSneaking())) {
            // Let Minecraft process one normal swap so TrMenu sees the original Bukkit event.
            long now = System.currentTimeMillis();
            if (lastSwapMenu == Long.MIN_VALUE || now >= lastSwapMenu + 250L) {
                pendingSwap = true;
                lastSwapMenu = now;
            }
            return;
        }
        long now = System.currentTimeMillis();
        for (KeySpec spec : KEYS) {
            if (spec.binding != null && matches.test(spec.binding)
                    && SKILL_THROTTLE.allow(spec.commandKey, now)) {
                JobClient.press(spec.commandKey);
            }
        }
    }

    public static String bindingLabel(String trigger) {
        return KEYS.stream().filter(key -> key.commandKey.equalsIgnoreCase(trigger)).findFirst()
                .filter(key -> key.binding != null).map(key -> key.binding.getBoundKeyLocalizedText().getString()).orElse(trigger);
    }
    private static final class KeySpec {
        private final String translationKey;
        private final InputUtil.Type type;
        private final int defaultKey;
        private final String commandKey;
        private KeyBinding binding;

        private KeySpec(String translationKey, InputUtil.Type type, int defaultKey, String commandKey) {
            this.translationKey = translationKey;
            this.type = type;
            this.defaultKey = defaultKey;
            this.commandKey = commandKey;
        }
    }
}
