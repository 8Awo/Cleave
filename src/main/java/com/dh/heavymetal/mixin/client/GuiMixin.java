package com.dh.heavymetal.mixin.client;

import com.dh.heavymetal.client.gui.GreatswordCombatHud;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class GuiMixin {
    @Redirect(
            method = "renderCrosshair",
            slice = @Slice(from = @At(value = "INVOKE", target = "Lnet/minecraft/client/Options;attackIndicator()Lnet/minecraft/client/OptionInstance;")),
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/OptionInstance;get()Ljava/lang/Object;", ordinal = 0)
    )
    private Object heavyMetal$hideAttackIndicator(OptionInstance<?> option) {
        if (GreatswordCombatHud.shouldRender())
            return AttackIndicatorStatus.OFF;

        return option.get();
    }

    @Inject(method = "renderCrosshair", at = @At("TAIL"))
    private void heavyMetal$renderCombatHud(GuiGraphics graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        GreatswordCombatHud.render(graphics, deltaTracker.getGameTimeDeltaPartialTick(true));
    }
}