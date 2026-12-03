package com.dh.heavymetal.client.greatsword;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

public final class GreatswordClientExtensions implements IClientItemExtensions {
    @Override
    public boolean applyForgeHandTransform(PoseStack poseStack, LocalPlayer player, HumanoidArm arm, ItemStack itemInHand, float partialTick, float equipProcess, float swingProcess) {
        float side = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        poseStack.translate(side * 0.56F, -equipProcess * 0.6F, -0.72F);
        //poseStack.mulPose(Axis.XP.rotationDegrees(-10.0F));
        //poseStack.mulPose(Axis.YP.rotationDegrees(side * 15.0F));
        //poseStack.mulPose(Axis.ZP.rotationDegrees(side * -5.0F));
        return false;
    }

    private static float getSwingAngle(float progress) {
        if (progress < 0.35f)
            return interpolate(0.0f, 55.0f, progress / 0.35f);

        if (progress < 0.65f)
            return interpolate(55.0f, -85.0f, (progress - 0.35f) / 0.30f);

        return interpolate(-85.0f, 0.0f, (progress - 0.65f) / 0.35f);
    }

    private static float interpolate(float start, float end, float progress) {
        float t = Mth.clamp(progress, 0.0F, 1.0F);
        float eased = t * t * (3.0f - 2.0f * t);
        return Mth.lerp(eased, start, end);
    }
}
