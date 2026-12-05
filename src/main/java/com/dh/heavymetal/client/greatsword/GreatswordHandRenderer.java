package com.dh.heavymetal.client.greatsword;

import com.dh.heavymetal.client.animation.GuardImpact;
import com.dh.heavymetal.client.animation.ViewmodelAnimation;
import com.dh.heavymetal.client.animation.ViewmodelArmRenderer;
import com.dh.heavymetal.client.animation.WeaponTrail;
import com.dh.heavymetal.client.render.HeavyMetalRenderTypes;
import com.dh.heavymetal.client.render.HeavyMetalShaders;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class GreatswordHandRenderer {
    public static void render(RenderHandEvent event, LocalPlayer player, ViewmodelAnimation.Pose pose, float roll, float pitch, float verticalOffset, WeaponTrail trail, double nowTick, GuardImpact.Offset impact) {
        Vector3f position = pose.position();
        event.setCanceled(true);

        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();

        try {
            poseStack.translate(0.0F, verticalOffset, 0.0F);
            applyInertia(poseStack, pose, roll, pitch);
            poseStack.pushPose();
            try {
                poseStack.translate(impact.x(), impact.y(), impact.z());
                applyInertia(poseStack, pose, impact.roll(), impact.pitch());
                poseStack.pushPose();
                try {
                    poseStack.translate(position.x, position.y, position.z);
                    poseStack.mulPose(pose.rotation());
                    poseStack.scale(2.0F, 2.0F, 1.0F);
                    Minecraft.getInstance().getItemRenderer().renderStatic(player, player.getMainHandItem(), ItemDisplayContext.NONE, false, poseStack, event.getMultiBufferSource(), player.level(), event.getPackedLight(), OverlayTexture.NO_OVERLAY, player.getId());
                } finally {
                    poseStack.popPose();
                }

                ViewmodelArmRenderer.render(poseStack, event.getMultiBufferSource(), player, HumanoidArm.RIGHT, pose.rightArm(), event.getPackedLight());
                ViewmodelArmRenderer.render(poseStack, event.getMultiBufferSource(), player, HumanoidArm.LEFT, pose.leftArm(), event.getPackedLight());
            } finally {
                poseStack.popPose();
            }

            GreatswordTrailRenderer.render(poseStack, event.getMultiBufferSource(), trail, pose, nowTick);
        } finally {
            poseStack.popPose();
        }
    }

    private static void applyInertia(PoseStack poseStack, ViewmodelAnimation.Pose pose, float roll, float pitch) {
        if (pose.rightArm() == null)
            return;

        if (Math.abs(roll) < 0.001F && Math.abs(pitch) < 0.001F)
            return;

        ViewmodelAnimation.ArmPose arm = pose.rightArm();

        Vector3f pivot = new Vector3f(0.0F, 4.0F / 16.0F, 0.0F)
                .rotate(arm.rotation())
                .add(arm.position());

        poseStack.translate(pivot.x, pivot.y, pivot.z);

        poseStack.mulPose(Axis.ZP.rotationDegrees(roll));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));

        poseStack.translate(-pivot.x, -pivot.y, -pivot.z);
    }
}
