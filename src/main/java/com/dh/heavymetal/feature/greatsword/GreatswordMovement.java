package com.dh.heavymetal.feature.greatsword;

import com.dh.heavymetal.HeavyMetal;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

public final class GreatswordMovement {
    private static final ResourceLocation MODIFIER_ID = ResourceLocation.fromNamespaceAndPath(HeavyMetal.MOD_ID, "greatsword_movement");

    public static void apply(ServerPlayer player, double multiplier) {
        AttributeInstance attribute = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attribute == null)
            return;

        AttributeModifier existing = attribute.getModifier(MODIFIER_ID);
        if (multiplier >= 1.0) {
            if (existing != null)
                attribute.removeModifier(MODIFIER_ID);

            return;
        }

        double amount = multiplier - 1.0;
        if (existing != null && existing.amount() == amount)
            return;

        attribute.addOrUpdateTransientModifier(new AttributeModifier(MODIFIER_ID, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    public static void clear(ServerPlayer player) {
        apply(player, 1.0);
    }
}