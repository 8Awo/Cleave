package com.dh.heavymetal.feature.greatsword;

import com.dh.heavymetal.HeavyMetal;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

public final class GreatswordMovement {
    public static final ResourceLocation MODIFIER_ID = ResourceLocation.fromNamespaceAndPath(HeavyMetal.MOD_ID, "greatsword_movement");

    public static void apply(ServerPlayer player, double multiplier) {
        applyMultiplier(player.getAttribute(Attributes.MOVEMENT_SPEED), MODIFIER_ID, multiplier);
    }

    public static void clear(ServerPlayer player) {
        apply(player, 1.0);
    }

    public static void applyMultiplier(AttributeInstance attribute, ResourceLocation id, double multiplier) {
        if (attribute == null)
            return;

        AttributeModifier existing = attribute.getModifier(id);
        if (multiplier >= 1.0) {
            if (existing != null)
                attribute.removeModifier(id);

            return;
        }

        double amount = multiplier - 1.0;
        if (existing != null && existing.amount() == amount)
            return;

        attribute.addOrUpdateTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
}