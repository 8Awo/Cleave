package com.dh.heavymetal.client.greatsword;

import com.dh.heavymetal.client.animation.ViewmodelAnimation;
import com.dh.heavymetal.client.animation.ViewmodelArmRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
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
    public static void render(RenderHandEvent event, LocalPlayer player, ViewmodelAnimation.Pose pose) {
        Vector3f position = pose.position();
        event.setCanceled(true);

        PoseStack poseStack = event.getPoseStack();
        poseStack.pushPose();
        try {
            poseStack.translate(position.x, position.y, position.z);
            poseStack.mulPose(pose.rotation());
            poseStack.scale(2.0f, 2.0f, 1.0f);
            Minecraft.getInstance().getItemRenderer().renderStatic(player, player.getMainHandItem(), ItemDisplayContext.NONE, false, poseStack, event.getMultiBufferSource(), player.level(), event.getPackedLight(), OverlayTexture.NO_OVERLAY, player.getId());
        } finally {
            poseStack.popPose();
        }

        ViewmodelArmRenderer.render(poseStack, event.getMultiBufferSource(), player, HumanoidArm.RIGHT, pose.rightArm(), event.getPackedLight());
        ViewmodelArmRenderer.render(poseStack, event.getMultiBufferSource(), player, HumanoidArm.LEFT, pose.leftArm(), event.getPackedLight());
    }
}
