package cn.kr.krskillkeybind.mixin;
import cn.kr.krskillkeybind.KrSkillKeybindClient;
import net.minecraft.client.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(Mouse.class)
public abstract class MouseSkillMixin {
    @Inject(method = "onMouseButton", at = @At("HEAD"))
    private void krskill$mouse(long window, int button, int action, int mods, CallbackInfo ci) {
        if (window == net.minecraft.client.MinecraftClient.getInstance().getWindow().getHandle())
            KrSkillKeybindClient.mousePressed(button, action);
    }
}
