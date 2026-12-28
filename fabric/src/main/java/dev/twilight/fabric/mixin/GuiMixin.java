package dev.twilight.fabric.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.twilight.fabric.PlayerHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

import static dev.twilight.fabric.HudLayout.Part.*;

@Mixin(Gui.class)
abstract class GuiMixin {
    @Shadow protected abstract LivingEntity getPlayerVehicleWithHealth();
    @Shadow protected abstract int getVehicleMaxHearts(LivingEntity vehicle);

    @Inject(method = "renderHotbarAndDecorations", at = @At("HEAD"))
    private void twilight$drawHud(GuiGraphics g, DeltaTracker tick, CallbackInfo ci) {
        var hud = PlayerHud.INSTANCE;
        if (hud.enabled()) hud.render(g, getVehicleMaxHearts(getPlayerVehicleWithHealth()) > 0);
    }

    @Inject(method = "renderExperienceBar", at = @At("HEAD"), cancellable = true)
    private void twilight$replaceXp(CallbackInfo ci) {
        if (PlayerHud.INSTANCE.layout().replaces(XP)) ci.cancel();
    }

    @Inject(method = "renderHearts", at = @At("HEAD"), cancellable = true)
    private void twilight$replaceHearts(CallbackInfo ci) {
        if (PlayerHud.INSTANCE.layout().replaces(HEALTH)) ci.cancel();
    }

    @Inject(method = "renderArmor", at = @At("HEAD"), cancellable = true)
    private static void twilight$replaceArmor(CallbackInfo ci) {
        if (PlayerHud.INSTANCE.layout().replaces(ARMOR)) ci.cancel();
    }

    @Inject(method = "renderFood", at = @At("HEAD"), cancellable = true)
    private void twilight$replaceFood(CallbackInfo ci) {
        if (PlayerHud.INSTANCE.layout().replaces(FOOD)) ci.cancel();
    }

    // Only the nine-slot background and selection. Offhand and attack indicator stay vanilla.
    @WrapWithCondition(method = "renderItemHotbar", require = 2, at = {
        @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V", ordinal = 0),
        @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V", ordinal = 1)
    })
    private boolean twilight$drawFrame(GuiGraphics g, ResourceLocation sprite, int x, int y, int w, int h) {
        return !PlayerHud.INSTANCE.layout().replaces(HOTBAR);
    }

    // The first call site is the nine-slot loop. In 1.21.1 its render seed runs from 1 to 9.
    @ModifyArgs(method = "renderItemHotbar", at = @At(value = "INVOKE", ordinal = 0,
        target = "Lnet/minecraft/client/gui/Gui;renderSlot(Lnet/minecraft/client/gui/GuiGraphics;IILnet/minecraft/client/DeltaTracker;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;I)V"))
    private void twilight$placeSlot(Args args) {
        var layout = PlayerHud.INSTANCE.layout();
        if (!layout.replaces(HOTBAR)) return;
        int seed = args.get(6);
        if (seed < 1 || seed > 9) return;
        args.set(1, layout.x(seed - 1));
        args.set(2, layout.y(seed - 1));
    }
}
