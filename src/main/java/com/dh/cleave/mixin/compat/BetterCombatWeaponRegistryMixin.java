package com.dh.cleave.mixin.compat;

import com.dh.cleave.feature.greatsword.GreatswordTwoHanded;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.bettercombat.logic.WeaponRegistry", remap = false)
public abstract class BetterCombatWeaponRegistryMixin {
    @Inject(method = "getAttributes(Lnet/minecraft/world/item/ItemStack;)Lnet/bettercombat/api/WeaponAttributes;", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void cleave$excludeGreatsword(ItemStack stack, CallbackInfoReturnable<?> cir) {
        if (stack != null && !stack.isEmpty() && GreatswordTwoHanded.isGreatsword(stack))
            cir.setReturnValue(null);
    }
}
