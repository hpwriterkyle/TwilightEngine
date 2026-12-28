package cn.kr.krskillkeybind.mixin;

import cn.kr.krskillkeybind.JobClient;
import cn.kr.krskillkeybind.KrSkillKeybindClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Only claim Q/F while the server and player have enabled the extension. */
@Mixin(MinecraftClient.class)
public abstract class SkillInputMixin {
    @Redirect(method = "handleInputEvents", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/option/KeyBinding;wasPressed()Z"))
    private boolean krskill$input(KeyBinding binding) {
        var client = (MinecraftClient) (Object) this;
        boolean reserved = binding == client.options.dropKey || binding == client.options.swapHandsKey;
        if (!JobClient.active() && (reserved || binding == client.options.chatKey)) {
            return KrSkillKeybindClient.vanillaPress(binding);
        }
        if (reserved) {
            while (binding.wasPressed()) { }
            return binding == client.options.swapHandsKey && KrSkillKeybindClient.takeMenuSwap();
        }
        return binding.wasPressed();
    }
}
