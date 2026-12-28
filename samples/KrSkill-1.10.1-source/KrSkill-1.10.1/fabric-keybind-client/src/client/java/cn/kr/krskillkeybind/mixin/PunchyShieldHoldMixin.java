package cn.kr.krskillkeybind.mixin;

import cn.kr.krskillkeybind.CombatClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Punchy 3.2b keeps the last shield pose while right-click remains held. */
@Pseudo
@Mixin(targets = "punchy.client.state.ShieldStateMachine", remap = false)
public abstract class PunchyShieldHoldMixin {
    // Optional integration: clients without Punchy keep vanilla behavior.
    // Denying only the visual hold lets Punchy stop and blend out its own clip.
    @Inject(method = "shouldKeepShieldVisualHold", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void krskill$releaseBlockedShieldPose(CallbackInfoReturnable<Boolean> cir) {
        if (CombatClient.blocked()) cir.setReturnValue(false);
    }
}
