package dev.twilight.fabric.mixin;

import dev.twilight.fabric.TrMenuOverlay;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ContainerScreen.class)
abstract class TrMenuScreenMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void twilight$trmenu(GuiGraphics gui, int x, int y, float partialTick, CallbackInfo ci) {
        if (TrMenuOverlay.render((ContainerScreen)(Object)this, gui, x, y)) ci.cancel();
    }
}
