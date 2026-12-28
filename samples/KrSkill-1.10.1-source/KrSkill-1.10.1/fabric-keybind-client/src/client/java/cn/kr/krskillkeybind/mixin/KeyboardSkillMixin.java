package cn.kr.krskillkeybind.mixin;
import cn.kr.krskillkeybind.KrSkillKeybindClient;
import net.minecraft.client.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(Keyboard.class)
public abstract class KeyboardSkillMixin {
    @Inject(method = "onKey", at = @At("HEAD"))
    private void krskill$key(long window, int key, int scanCode, int action, int modifiers, CallbackInfo ci) {
        if (window == net.minecraft.client.MinecraftClient.getInstance().getWindow().getHandle())
            KrSkillKeybindClient.keyPressed(key, scanCode, action);
    }
}
