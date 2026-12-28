package cn.kr.krskillkeybind.mixin;

import cn.kr.krskillkeybind.CombatClient;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ShieldItem;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientPlayerInteractionManager.class)
public abstract class ShieldUseMixin {
    @Inject(method = "interactItem", at = @At("HEAD"), cancellable = true)
    private void krskill$blockExhaustedShield(PlayerEntity player, Hand hand, CallbackInfoReturnable<ActionResult> cir) {
        if (CombatClient.blocked() && player.getStackInHand(hand).getItem() instanceof ShieldItem) cir.setReturnValue(ActionResult.FAIL);
    }
}
